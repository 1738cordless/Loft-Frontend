package dev.cordless.loft.core.play

import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import dev.cordless.loft.data.emulators.ExtraValue
import dev.cordless.loft.data.emulators.IntentPlan
import dev.cordless.loft.data.emulators.LaunchFlag

enum class StartOutcome { Started, Missing, Refused }

fun interface PlanStarter {
    /** Null leaves the display to Android. */
    fun start(plan: IntentPlan, displayId: Int?): StartOutcome
}

/**
 * Opens the emulator, only on the display it was given. When that one refuses, the caller decides what is
 * next. [from] is the Loft activity in front, or the app itself.
 */
class IntentPlanStarter(private val from: () -> Context) : PlanStarter {
    override fun start(plan: IntentPlan, displayId: Int?): StartOutcome = try {
        val options = ActivityOptions.makeBasic()
        displayId?.let(options::setLaunchDisplayId)
        from().startActivity(plan.toIntent(), options.toBundle())
        StartOutcome.Started
    } catch (_: ActivityNotFoundException) {
        StartOutcome.Missing
    } catch (_: SecurityException) {
        StartOutcome.Refused
    } catch (_: IllegalArgumentException) {
        StartOutcome.Refused
    }
}

/** Always names the exact activity, so Android can never hand the game to another app. */
fun IntentPlan.toIntent(): Intent {
    val plan = this
    return Intent(plan.action).apply {
        component = ComponentName(plan.packageName, plan.activity)
        flags = intentFlags(plan)
        val address = plan.data?.let(Uri::parse)
        // Setting one of these alone clears the other.
        when {
            address != null && plan.mimeType != null -> setDataAndType(address, plan.mimeType)
            address != null -> data = address
            plan.mimeType != null -> type = plan.mimeType
        }
        plan.categories.forEach(::addCategory)
        plan.extras.forEach { (key, extra) -> put(key, extra) }
        clipData = clipOf(plan.readableUris)
    }
}

/** Reading is the only permission Loft ever passes on, and only while the emulator is open. */
internal fun intentFlags(plan: IntentPlan): Int {
    // Loft may start an emulator without an activity of its own in front, which needs a new task.
    val flags = plan.flags.fold(Intent.FLAG_ACTIVITY_NEW_TASK) { all, flag -> all or flag.value }
    return if (plan.readableUris.isEmpty()) flags else flags or Intent.FLAG_GRANT_READ_URI_PERMISSION
}

private val LaunchFlag.value: Int
    get() = when (this) {
        LaunchFlag.NewTask -> Intent.FLAG_ACTIVITY_NEW_TASK
        LaunchFlag.ClearTask -> Intent.FLAG_ACTIVITY_CLEAR_TASK
        LaunchFlag.ClearTop -> Intent.FLAG_ACTIVITY_CLEAR_TOP
        LaunchFlag.SingleTop -> Intent.FLAG_ACTIVITY_SINGLE_TOP
    }

private fun Intent.put(key: String, extra: ExtraValue) {
    when (extra) {
        is ExtraValue.Text -> putExtra(key, extra.value)
        is ExtraValue.Texts -> putExtra(key, extra.values.toTypedArray())
        is ExtraValue.YesNo -> putExtra(key, extra.value)
        is ExtraValue.Whole -> putExtra(key, extra.value)
        is ExtraValue.BigWhole -> putExtra(key, extra.value)
        is ExtraValue.Address -> putExtra(key, extra.uri.toUri())
    }
}

/** Permission goes to the data address and to everything in here, but not to an address inside an extra. */
private fun clipOf(uris: List<String>): ClipData? {
    val first = uris.firstOrNull() ?: return null
    return ClipData.newRawUri(null, first.toUri()).apply {
        uris.drop(1).forEach { addItem(ClipData.Item(it.toUri())) }
    }
}
