package dev.cordless.loft.ui.screens.debug

import dev.cordless.loft.ui.components.UiText

/** A titled part of the report: groups of facts, then plain lines. */
data class ReportSection(
    val title: UiText,
    val groups: List<ReportGroup> = emptyList(),
    val lines: List<String> = emptyList(),
    /** Said when the section has nothing to list. */
    val empty: UiText? = null,
)

data class ReportGroup(val name: String?, val facts: List<Fact>)

/** One plain text that reads well in a chat message. [say] turns each text into words. */
fun formatReport(title: UiText, sections: List<ReportSection>, say: (UiText) -> String): String = buildString {
    appendLine(say(title))
    sections.forEach { section ->
        appendLine()
        appendLine("== ${say(section.title)} ==")
        val hasFacts = section.groups.any { it.facts.isNotEmpty() || it.name != null }
        if (!hasFacts && section.lines.isEmpty()) section.empty?.let { appendLine(say(it)) }
        section.groups.forEach { group ->
            group.name?.let { appendLine("[$it]") }
            group.facts.forEach { appendLine("${say(UiText.Res(it.label))}: ${say(it.value)}") }
        }
        section.lines.forEach(::appendLine)
    }
}.trimEnd() + "\n"

fun pressLine(press: PressRecord): String = buildString {
    append(press.time).append("  ").append(press.action.name)
    if (press.isRepeat) append(" (held)")
    press.sinceLast?.let { append("  +").append(it).append(" ms") }
}

fun sampleLine(sample: LatencySample): String =
    listOf(sample.pressToLoft, sample.loftToSound, sample.pressToFrame).joinToString(" / ") { it?.let(::one) ?: "-" } + " ms"
