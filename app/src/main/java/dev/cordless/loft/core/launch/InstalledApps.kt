package dev.cordless.loft.core.launch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import dev.cordless.loft.core.device.DebugLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator

/**
 * [kind] is Android's own word for the app's category ("Game", "Video"), when it has one. [installer] is the store
 * that put it here, when Android knows.
 */
data class InstalledApp(val ref: AppRef, val kind: String?, val isGame: Boolean = false, val installer: String? = null) {
    val key get() = "${ref.packageName}/${ref.activity}"
}

/** The apps on this device that can be opened, with their icons. Package manager work stays off the main thread. */
class InstalledApps(private val context: Context, private val main: CoroutineScope) {
    private val packages = context.packageManager
    private val iconWork = Dispatchers.IO.limitedParallelism(ICON_WORKERS)
    private val icons = object : LruCache<String, ImageBitmap>(ICON_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.asAndroidBitmap().allocationByteCount
    }
    private val tints = mutableStateMapOf<String, Color?>()
    private var loading: Job? = null

    /** Null until the first look has finished. */
    var all by mutableStateOf<List<InstalledApp>?>(null)
        private set

    private val found = MutableStateFlow<List<InstalledApp>?>(null)

    /** The same as [all], for work that is not drawing. */
    val listed: StateFlow<List<InstalledApp>?> = found.asStateFlow()

    /** Rises whenever an app is added, updated or removed, so icons on screen are read again. */
    var changes by mutableIntStateOf(0)
        private set

    init {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                icons.evictAll()
                changes++
                refresh()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        refresh()
    }

    /** Null while the list is still being read. */
    fun isInstalled(ref: AppRef): Boolean? = all?.any { it.ref.isSameApp(ref) }

    fun find(ref: AppRef): InstalledApp? = all?.firstOrNull { it.ref.isSameApp(ref) }

    fun tintOf(ref: AppRef): Color? = tints[ref.packageName]

    fun refresh() {
        loading?.cancel()
        loading = main.launch {
            val now = withContext(Dispatchers.IO) { read() }
            all = now
            found.value = now
        }
    }

    fun cachedIcon(ref: AppRef, px: Int): ImageBitmap? = icons.get(iconKey(ref, px))

    /** The icon drawn at exactly [px], or null when the app is gone. */
    suspend fun icon(ref: AppRef, px: Int): ImageBitmap? {
        cachedIcon(ref, px)?.let { return it }
        val (icon, tint) = withContext(iconWork) {
            val drawable = try {
                packages.getActivityIcon(ref.component)
            } catch (_: PackageManager.NameNotFoundException) {
                return@withContext null
            }
            val bitmap = draw(drawable, px)
            bitmap.asImageBitmap() to mutedTint(sample(bitmap))?.let(::Color)
        } ?: return null
        icons.put(iconKey(ref, px), icon)
        tints[ref.packageName] = tint
        return icon
    }

    private fun iconKey(ref: AppRef, px: Int) = "${ref.packageName}/${ref.activity}@$px"

    private fun read(): List<InstalledApp> {
        val launchers = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val byName = Collator.getInstance()
        val installers = mutableMapOf<String, String?>()
        val found = packages.queryIntentActivities(launchers, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .map { info ->
                val activity = info.activityInfo
                InstalledApp(
                    AppRef(activity.packageName, activity.name, info.loadLabel(packages).toString().trim()),
                    ApplicationInfo.getCategoryTitle(context, activity.applicationInfo.category)?.toString(),
                    isGame = isGame(activity.applicationInfo),
                    installer = installers.getOrPut(activity.packageName) { installerOf(activity.packageName) },
                )
            }
            .distinctBy { it.key }
            .sortedWith { a, b -> byName.compare(a.ref.label, b.ref.label) }
        DebugLog.add("Apps", "${found.size} apps can be opened")
        return found
    }

    // Older games only carry the flag that came before categories.
    @Suppress("DEPRECATION")
    private fun isGame(info: ApplicationInfo) =
        info.category == ApplicationInfo.CATEGORY_GAME || info.flags and ApplicationInfo.FLAG_IS_GAME != 0

    private fun installerOf(packageName: String): String? = try {
        packages.getInstallSourceInfo(packageName).installingPackageName
    } catch (_: PackageManager.NameNotFoundException) {
        // Removed while the list was being read.
        null
    }

    /**
     * Adaptive icons are drawn without the device's own mask, edge to edge, so every icon in Loft gets
     * the same corners. The layers are half as large again as the visible part.
     */
    private fun draw(drawable: Drawable, px: Int): Bitmap {
        val bitmap = createBitmap(px, px)
        val canvas = Canvas(bitmap)
        if (drawable is AdaptiveIconDrawable) {
            val overhang = px / 4
            listOfNotNull(drawable.background, drawable.foreground).forEach {
                it.setBounds(-overhang, -overhang, px + overhang, px + overhang)
                it.draw(canvas)
            }
        } else {
            drawable.setBounds(0, 0, px, px)
            drawable.draw(canvas)
        }
        return bitmap
    }

    private fun sample(bitmap: Bitmap): IntArray {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pixels.filterIndexed { index, _ -> index % SAMPLE_EVERY == 0 }.toIntArray()
    }

    private companion object {
        const val ICON_WORKERS = 4
        const val ICON_CACHE_BYTES = 12 * 1024 * 1024
        const val SAMPLE_EVERY = 7
    }
}
