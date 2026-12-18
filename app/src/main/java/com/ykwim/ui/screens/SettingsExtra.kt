package com.ykwim.ui.screens

import androidx.compose.runtime.Composable

/**
 * Settings cards added by features, per Settings category. Keep each feature's card in the
 * feature's own file and add ONE line here (inside its category), e.g.
 * `"audio" -> { DspSettingsCard() }` becomes `"audio" -> { DspSettingsCard(); QualitySettingsCard() }`.
 */
@Composable
fun ExtraSettings(cat: String) {
    when (cat) {
        "look" -> {}
        "player" -> { PlaybackSettingsCards() }
        "lyrics" -> {}
        "audio" -> {}
        "storage" -> { DataSettingsCard() }
        "account" -> {}
        "dev" -> {}
    }
}
