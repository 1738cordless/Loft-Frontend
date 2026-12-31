package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.screens.settings.ReadingPane
import dev.cordless.loft.ui.screens.settings.ReadingState
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Space

/** Facts that belong together, as a name and what it is. Ones that are not known are left out. */
internal class FactGroup(val title: String, facts: List<Pair<String, String?>>) {
    val facts = facts.mapNotNull { (name, value) -> value?.takeIf { it.isNotBlank() }?.let { name to it } }
}

/** Two short facts share a line; a long one, such as a file name, has it for itself. */
internal fun factLines(facts: List<Pair<String, String>>): List<List<Pair<String, String>>> {
    val lines = mutableListOf<MutableList<Pair<String, String>>>()
    for (fact in facts) {
        val last = lines.lastOrNull()
        val fits = fact.second.length <= SHORT && last?.size == 1 && last.single().second.length <= SHORT
        if (fits) last!! += fact else lines += mutableListOf(fact)
    }
    return lines
}

private const val SHORT = 20

/** One sheet of paper with everything on it. [large] are the few numbers people look for. */
@Composable
internal fun FactSheet(state: ReadingState, large: List<Pair<String, String>>, groups: List<FactGroup>, modifier: Modifier) {
    val colors = Loft.colors
    val type = Loft.type
    ReadingPane(state, active = true, modifier) {
        if (large.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x3)) {
                large.forEach { (name, value) ->
                    Column(Modifier.weight(1f)) {
                        LoftText(value, if (value.length > LONG) type.headline else type.title, maxLines = 2)
                        LoftText(name, type.label, color = colors.textSecondary)
                    }
                }
            }
        }
        for (group in groups) {
            if (group.facts.isEmpty()) continue
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x2)) {
                if (group.title.isNotEmpty()) LoftText(group.title, type.headline)
                factLines(group.facts).forEach { line ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x3)) {
                        line.forEach { (name, value) ->
                            Column(Modifier.weight(1f)) {
                                if (name.isNotEmpty()) LoftText(name, type.label, color = colors.textSecondary)
                                LoftText(value, type.body, maxLines = Int.MAX_VALUE)
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val LONG = 9
