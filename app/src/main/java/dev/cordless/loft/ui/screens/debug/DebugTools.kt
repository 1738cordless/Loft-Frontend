package dev.cordless.loft.ui.screens.debug

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.AppContainer
import dev.cordless.loft.BuildConfig
import dev.cordless.loft.R
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.text

/** The measuring parts behind the Debug screen, and the report made from all of them. */
class DebugTools(private val app: AppContainer) {
    val controllers = Controllers(app.context, app.io)
    val timing = TimingTest(app.main, app.io)
    val frames = FrameTimes()
    var memory by mutableStateOf<MemoryUse?>(null)

    /** The time of day the report was last copied, or null. */
    var copiedAt by mutableStateOf<String?>(null)
        private set

    /** Copies the report, then offers Android's own share sheet. Nothing leaves without the player choosing where. */
    fun copyAndShare(model: DebugModel): PadResult {
        val report = formatReport(text(R.string.debug_report_title), sections(model)) { it.resolve(app.context) }
        app.context.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText(app.context.getString(R.string.debug_report_title), report))
        copiedAt = app.status.time

        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, app.context.getString(R.string.debug_report_title))
            .putExtra(Intent.EXTRA_TEXT, report)
        try {
            app.host?.startActivity(Intent.createChooser(send, app.context.getString(R.string.debug_report_title)))
        } catch (e: ActivityNotFoundException) {
            DebugLog.add("Report", "no app to share with: ${e.message}")
        }
        return PadResult.Opened
    }

    private fun sections(model: DebugModel) = listOf(
        ReportSection(text(R.string.debug_section_device), listOf(ReportGroup(null, deviceFacts()))),
        ReportSection(
            text(R.string.debug_screens),
            app.screens.all.map { ReportGroup("${it.id}  ${it.name}", screenFacts(it, app.roles, model.stageDrawnOn, model.handsDrawnOn)) },
        ),
        ReportSection(
            text(R.string.debug_controllers),
            controllers.all.map { ReportGroup("${it.id}  ${it.name}", controllerFacts(it)) },
            empty = text(R.string.debug_no_controllers),
        ),
        ReportSection(
            text(R.string.debug_presses), lines = model.presses.map(::pressLine), empty = text(R.string.debug_no_presses),
        ),
        ReportSection(
            text(R.string.debug_timing),
            if (timing.samples.isEmpty()) emptyList() else listOf(ReportGroup(null, timingFacts(latencyStats(timing.samples)))),
            lines = timing.samples.map(::sampleLine),
            empty = text(R.string.debug_not_measured),
        ),
        ReportSection(
            text(R.string.debug_frames),
            listOfNotNull(frames.stats?.let { ReportGroup(null, frameFacts(it)) }),
            empty = text(R.string.debug_not_measured),
        ),
        ReportSection(text(R.string.debug_log), lines = DebugLog.lines.map { "${it.time}  ${it.area}  ${it.message}" }),
    )

    private fun deviceFacts(): List<Fact> {
        val saved = app.settings.state.value
        return listOf(
            Fact(R.string.debug_loft_version, text("${BuildConfig.VERSION_NAME} ${BuildConfig.BUILD_TYPE}")),
            Fact(R.string.debug_model, text("${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")),
            Fact(R.string.debug_android, text("${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")),
            Fact(
                R.string.debug_second_screen,
                text("${saved.secondScreen}, ${flag("swapped", saved.screensSwapped)}, ${flag("refused", app.secondScreenRefused)}"),
            ),
            Fact(R.string.debug_sound_setting, text("${flag("on", saved.soundsOn)}, ${saved.soundVolume}/10, ${app.feedback.sounds.loadedCount} loaded")),
            Fact(
                R.string.debug_vibration_setting,
                text("${saved.haptics}, ${flag("motor", app.feedback.haptics.isSupported)}, ${flag("crisp", app.feedback.haptics.isCrisp)}"),
            ),
            Fact(R.string.debug_memory, memory?.let(::memoryText) ?: text(R.string.debug_not_measured)),
        )
    }

    private fun flag(name: String, value: Boolean) = "$name $value"
}

fun memoryText(memory: MemoryUse): UiText = text(R.string.debug_memory_value, memory.total, memory.java, memory.native)
