package com.auralis.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.auralis.app.domain.audio.EqPresets
import com.auralis.app.domain.model.AppSettings
import com.auralis.app.playback.AudioEffectsEngine
import com.auralis.app.ui.components.ScreenPadding
import com.auralis.app.ui.components.SectionTitle
import com.auralis.app.ui.theme.auralisSliderColors
import com.auralis.app.ui.theme.auralisSwitchColors
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, modifier: Modifier = Modifier) {
    val effects by AudioEffectsEngine.state.collectAsStateWithLifecycle()
    val bands = effects.bands
    val eqAvailable = effects.equalizerAvailable
    val bassAvailable = effects.bassAvailable && effects.bassStrengthSupported
    val virtualizerAvailable = effects.virtualizerAvailable && effects.virtualizerStrengthSupported
    // Local drag values keep the sliders smooth; the engine is updated on every move but only
    // emits its coarse state on structural changes. Keying on the band layout (not the live level
    // list) means preset/level updates do not reset the map mid-interaction.
    val bandLayout = bands.map { it.index to it.centerHz }
    val bandLevels = remember(bandLayout, settings.eqBandCount, settings.eqBandLevels) {
        mutableStateMapOf<Int, Float>().apply {
            bands.forEach { band ->
                val saved = if (settings.eqBandCount == bands.size) {
                    settings.eqBandLevels.getOrNull(band.index)
                } else {
                    null
                }
                put(band.index, (saved ?: band.levelMillibels).toFloat())
            }
        }
    }
    var bassDb by remember(settings.bassDb) { mutableFloatStateOf(settings.bassDb) }
    var virtualizerStrength by remember(settings.virtualizerStrength) { mutableFloatStateOf(settings.virtualizerStrength.toFloat()) }
    var preampDb by remember(settings.preampDb) { mutableFloatStateOf(settings.preampDb) }

    val resetAll: () -> Unit = {
        val levels = AudioEffectsEngine.applyPreset("Flat")
        bands.forEach { band -> bandLevels[band.index] = levels.getOrElse(band.index) { 0 }.toFloat() }
        AudioEffectsEngine.setPreampDb(0f)
        preampDb = 0f
        AudioEffectsEngine.setBassEnabled(false)
        bassDb = 0f
        AudioEffectsEngine.setVirtualizerEnabled(false)
        virtualizerStrength = 0f
        onUpdate {
            it.copy(
                eqPreset = "Flat",
                eqGains = EqPresets.gains("Flat"),
                eqBandLevels = levels,
                eqBandCount = bands.size,
                preampDb = 0f,
                bassBoostEnabled = false,
                bassDb = 0f,
                virtualizerEnabled = false,
                virtualizerStrength = 0,
            )
        }
    }

    LazyColumn(modifier.fillMaxSize(), contentPadding = ScreenPadding) {
        item { Text("Equalizer", style = MaterialTheme.typography.headlineSmall) }

        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Master EQ", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (eqAvailable) "${bands.size}-band device equalizer · session ${effects.sessionId}"
                        else "Start playback to attach the real audio session",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = settings.eqEnabled,
                    onCheckedChange = { enabled ->
                        AudioEffectsEngine.setEnabled(enabled)
                        onUpdate { it.copy(eqEnabled = enabled) }
                    },
                    enabled = eqAvailable,
                    colors = auralisSwitchColors(),
                )
            }
            effects.message?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }

        if (eqAvailable) {
            item { SectionTitle("Presets") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(EqPresets.names) { name ->
                        FilterChip(
                            selected = settings.eqPreset == name,
                            onClick = {
                                val levels = AudioEffectsEngine.applyPreset(name)
                                bands.forEach { band ->
                                    bandLevels[band.index] = levels.getOrElse(band.index) { 0 }.toFloat()
                                }
                                onUpdate {
                                    it.copy(
                                        eqPreset = name,
                                        eqGains = EqPresets.gains(name),
                                        eqBandLevels = levels,
                                        eqBandCount = bands.size,
                                    )
                                }
                            },
                            label = { Text(name) },
                            shape = CircleShape,
                        )
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Bands (dB)", Modifier.weight(1f))
                    TextButton(onClick = resetAll) { Text("Reset") }
                }
            }
            items(bands, key = { it.index }) { band ->
                val level = bandLevels[band.index] ?: band.levelMillibels.toFloat()
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .alpha(if (settings.eqEnabled) 1f else 0.45f),
                ) {
                    Row {
                        Text(formatBandFrequency(band.centerHz), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(formatDb(level / 100f), style = MaterialTheme.typography.bodySmall)
                    }
                    Slider(
                        value = level,
                        onValueChange = { value ->
                            bandLevels[band.index] = value
                            AudioEffectsEngine.setBandLevel(band.index, value.roundToInt())
                        },
                        onValueChangeFinished = {
                            val levels = bands.map { it.index }.map { index ->
                                bandLevels[index]?.roundToInt() ?: 0
                            }
                            onUpdate {
                                it.copy(
                                    eqPreset = EqPresets.CUSTOM,
                                    eqBandLevels = levels,
                                    eqBandCount = bands.size,
                                )
                            }
                        },
                        valueRange = band.minMillibels.toFloat()..band.maxMillibels.toFloat(),
                        enabled = settings.eqEnabled,
                        colors = auralisSliderColors(),
                    )
                }
            }
            item { SectionTitle("Output") }
            item {
                Column(Modifier.alpha(if (settings.eqEnabled) 1f else 0.45f)) {
                    Row {
                        Text("Pre-amp", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(formatDb(preampDb), style = MaterialTheme.typography.bodySmall)
                    }
                    Slider(
                        value = preampDb,
                        onValueChange = { value ->
                            preampDb = value
                            AudioEffectsEngine.setPreampDb(value)
                        },
                        onValueChangeFinished = { onUpdate { it.copy(preampDb = preampDb) } },
                        valueRange = 0f..12f,
                        enabled = settings.eqEnabled,
                        colors = auralisSliderColors(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Limiter (anti-clip)", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = settings.limiterEnabled,
                            onCheckedChange = { enabled ->
                                AudioEffectsEngine.setLimiterEnabled(enabled)
                                onUpdate { it.copy(limiterEnabled = enabled) }
                            },
                            enabled = settings.eqEnabled && effects.limiterAvailable,
                            colors = auralisSwitchColors(),
                        )
                    }
                }
            }
        }

        item { SectionTitle("Bass Boost") }
        item {
            Column(Modifier.alpha(if (settings.bassBoostEnabled && bassAvailable) 1f else 0.55f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Enabled", Modifier.weight(1f))
                    Switch(
                        checked = settings.bassBoostEnabled,
                        onCheckedChange = { enabled ->
                            AudioEffectsEngine.setBassEnabled(enabled)
                            onUpdate { it.copy(bassBoostEnabled = enabled) }
                        },
                        enabled = bassAvailable,
                        colors = auralisSwitchColors(),
                    )
                }
                if (!bassAvailable) {
                    Text(
                        "Not supported by this device's audio hardware",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Slider(
                    value = bassDb,
                    onValueChange = { value ->
                        bassDb = value
                        AudioEffectsEngine.setBassDb(value)
                    },
                    onValueChangeFinished = { onUpdate { it.copy(bassDb = bassDb) } },
                    valueRange = 0f..12f,
                    enabled = bassAvailable && settings.bassBoostEnabled,
                    colors = auralisSliderColors(),
                )
                Text(
                    "Strength ${formatDb(bassDb)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item { SectionTitle("Virtualizer") }
        item {
            Column(Modifier.alpha(if (settings.virtualizerEnabled && virtualizerAvailable) 1f else 0.55f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Enabled", Modifier.weight(1f))
                    Switch(
                        checked = settings.virtualizerEnabled,
                        onCheckedChange = { enabled ->
                            AudioEffectsEngine.setVirtualizerEnabled(enabled)
                            onUpdate { it.copy(virtualizerEnabled = enabled) }
                        },
                        enabled = virtualizerAvailable,
                        colors = auralisSwitchColors(),
                    )
                }
                if (!virtualizerAvailable) {
                    Text(
                        "Not supported by this device's audio hardware",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Slider(
                    value = virtualizerStrength,
                    onValueChange = { value ->
                        virtualizerStrength = value
                        AudioEffectsEngine.setVirtualizerStrength(value.roundToInt())
                    },
                    onValueChangeFinished = { onUpdate { it.copy(virtualizerStrength = virtualizerStrength.roundToInt()) } },
                    valueRange = 0f..1000f,
                    enabled = virtualizerAvailable && settings.virtualizerEnabled,
                    colors = auralisSliderColors(),
                )
                Text(
                    "Strength ${(virtualizerStrength / 10f).roundToInt()}% · works best with headphones",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun formatBandFrequency(hz: Int): String =
    if (hz >= 1_000) "${(hz / 100f).roundToInt() / 10f} kHz" else "$hz Hz"

private fun formatDb(db: Float): String = String.format(java.util.Locale.US, "%+.1f dB", db)
