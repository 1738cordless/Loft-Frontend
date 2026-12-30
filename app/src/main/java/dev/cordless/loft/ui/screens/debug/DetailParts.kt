package dev.cordless.loft.ui.screens.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.glassPanel
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Space

/** The same panel a scrolling detail sits in, for the ones that always fit. */
@Composable
fun DetailPanel(modifier: Modifier = Modifier, content: @Composable BoxWithConstraintsScope.() -> Unit) = BoxWithConstraints(
    modifier.fillMaxSize().padding(Space.x2).glassPanel(Radius.md).padding(horizontal = Space.x4, vertical = Space.x3),
    content = content,
)

/** A named value: names line up on the left, values in one column beside them. */
@Composable
fun FactRow(fact: Fact) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x2)) {
        LoftText(stringResource(fact.label), Loft.type.label, Modifier.weight(0.4f), Loft.colors.textMuted)
        LoftText(fact.value.get(), Loft.type.label, Modifier.weight(0.6f), maxLines = 6)
    }
}

/** One large number with its name above and a smaller note below. */
@Composable
fun Figure(label: String, value: String, modifier: Modifier = Modifier, note: String? = null) {
    Column(modifier) {
        LoftText(label, Loft.type.label, color = Loft.colors.textSecondary)
        LoftText(value, Loft.type.title)
        note?.let { LoftText(it, Loft.type.label, color = Loft.colors.textMuted) }
    }
}
