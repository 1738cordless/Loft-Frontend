package dev.cordless.loft.ui.screens.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Space

class Passage(@param:StringRes val heading: Int, @param:StringRes val body: Int)

/** The longer texts, read on the hands screen. */
enum class ReaderPage(@param:StringRes val title: Int, val passages: List<Passage>) {
    Credits(
        R.string.settings_credits,
        listOf(
            Passage(R.string.credits_fonts, R.string.credits_fonts_body),
            Passage(R.string.credits_icons, R.string.credits_icons_body),
            Passage(R.string.credits_libraries, R.string.credits_libraries_body),
            Passage(R.string.iidb_name, R.string.iidb_credit),
            Passage(R.string.licence_ofl, R.string.licence_ofl_body),
            Passage(R.string.licence_mit, R.string.licence_mit_body),
            Passage(R.string.licence_apache, R.string.licence_apache_body),
        ),
    ),
    Privacy(
        R.string.settings_privacy,
        listOf(
            Passage(R.string.privacy_none, R.string.privacy_none_body),
            Passage(R.string.privacy_network, R.string.privacy_network_body),
            Passage(R.string.art_key, R.string.art_privacy_body),
            Passage(R.string.iidb_name, R.string.iidb_privacy),
            Passage(R.string.privacy_device, R.string.privacy_device_body),
        ),
    ),
}

@Composable
fun ReaderText(page: ReaderPage) {
    page.passages.forEach { passage ->
        Column(verticalArrangement = Arrangement.spacedBy(Space.x1)) {
            LoftText(stringResource(passage.heading), Loft.type.headline, maxLines = 2)
            LoftText(stringResource(passage.body), Loft.type.body, color = Loft.colors.textSecondary, maxLines = Int.MAX_VALUE)
        }
    }
}
