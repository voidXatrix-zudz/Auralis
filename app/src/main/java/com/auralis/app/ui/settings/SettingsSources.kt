package com.auralis.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralis.app.data.metadata.MetadataProviderCatalog
import com.auralis.app.domain.model.AppSettings
import com.auralis.app.ui.motion.pressClickable
import com.auralis.app.ui.theme.auralisSwitchColors

/**
 * Settings > Sources. Three ordered lists, each asked from the top down:
 * audio sources (which service plays a song), download sources, and metadata providers.
 * Audio order is the existing JioSaavn-first switch; metadata order is [AppSettings.metadataProviderOrder].
 */
@Composable
internal fun SourcesSettingsPage(settings: AppSettings, actions: SettingsActions, onBack: () -> Unit) {
    val jioOn = settings.jioSaavnEnabled
    val jioFirst = settings.jioSaavnFirst
    val swapAudioOrder = { actions.onUpdate { it.copy(jioSaavnFirst = !it.jioSaavnFirst) } }

    val metadataOrder = settings.metadataProviderOrder
    fun moveMetadata(id: String, delta: Int) {
        val list = metadataOrder.toMutableList()
        val from = list.indexOf(id)
        val to = from + delta
        if (from < 0 || to !in list.indices) return
        list.removeAt(from)
        list.add(to, id)
        actions.onUpdate { it.copy(metadataProviderOrder = list) }
    }
    var lastFmKeyOpen by remember { mutableStateOf(false) }

    SettingsPage("Sources", onBack, largeTitle = true) {
        item { SettingsSectionLabel("Audio sources") }
        item {
            SettingsGroupCard {
                val order = if (jioFirst) listOf(AudioChoice.JIO, AudioChoice.YOUTUBE) else listOf(AudioChoice.YOUTUBE, AudioChoice.JIO)
                order.forEachIndexed { index, source ->
                    if (index > 0) SettingsDivider()
                    val enabledAbove = order.take(index).any { it == AudioChoice.YOUTUBE || jioOn }
                    val isJio = source == AudioChoice.JIO
                    val status = when {
                        isJio && !jioOn -> "Off: never asked"
                        !enabledAbove -> "Asked first"
                        isJio -> "Asked when YouTube Music has no match"
                        else -> "Asked when JioSaavn has no match"
                    }
                    SourceRow(
                        rank = index + 1,
                        title = if (isJio) "JioSaavn" else "YouTube Music",
                        status = status,
                        accentStatus = !(isJio && !jioOn) && !enabledAbove,
                        icon = if (isJio) Icons.Rounded.MusicNote else Icons.Rounded.PlayCircle,
                        checked = if (isJio) jioOn else null,
                        onCheckedChange = { on -> actions.onUpdate { it.copy(jioSaavnEnabled = on) } },
                        canMoveUp = index > 0,
                        canMoveDown = index < order.lastIndex,
                        onMoveUp = swapAudioOrder,
                        onMoveDown = swapAudioOrder,
                    )
                }
            }
        }
        item { SettingsHelperText("Asked from top to bottom for each song: the first one that has it plays it. Use the arrows to change the order.") }

        item { SettingsSectionLabel("Download sources") }
        item {
            SettingsGroupCard {
                SourceRow(
                    rank = 1,
                    title = "YouTube Music",
                    status = "Ready \u00B7 highest available quality",
                    accentStatus = true,
                    icon = Icons.Rounded.PlayCircle,
                    checked = null,
                    onCheckedChange = {},
                    canMoveUp = false,
                    canMoveDown = false,
                    onMoveUp = {},
                    onMoveDown = {},
                )
            }
        }
        item { SettingsHelperText("Asked from top to bottom: the first one that has the song gives the file. JioSaavn downloads are not supported yet.") }

        item { SettingsSectionLabel("Metadata") }
        item {
            SettingsGroupCard {
                metadataOrder.forEachIndexed { index, id ->
                    val info = MetadataProviderCatalog.ALL.firstOrNull { it.id == id } ?: return@forEachIndexed
                    if (index > 0) SettingsDivider()
                    val enabled = id in settings.metadataProvidersEnabled
                    val needsKey = id == "LastFm" && settings.lastFmApiKey.isBlank()
                    SourceRow(
                        rank = index + 1,
                        title = info.label,
                        status = when {
                            needsKey -> "Needs your API key \u00B7 tap to set"
                            !enabled -> "Off: never asked"
                            else -> "Asked"
                        },
                        accentStatus = enabled && !needsKey,
                        icon = null,
                        checked = enabled,
                        onCheckedChange = { on ->
                            val next = if (on) settings.metadataProvidersEnabled + id else settings.metadataProvidersEnabled - id
                            actions.onUpdate { it.copy(metadataProvidersEnabled = next) }
                        },
                        canMoveUp = index > 0,
                        canMoveDown = index < metadataOrder.lastIndex,
                        onMoveUp = { moveMetadata(id, -1) },
                        onMoveDown = { moveMetadata(id, 1) },
                        onClick = if (id == "LastFm") ({ lastFmKeyOpen = true }) else null,
                    )
                }
            }
        }
        item { SettingsHelperText("Searches, albums and artists come from these services, asked from top to bottom. The same song found twice shows once. A service turned off is never asked.") }
    }

    if (lastFmKeyOpen) {
        LastFmKeyDialog(
            current = settings.lastFmApiKey,
            onSave = { key ->
                actions.onUpdate { it.copy(lastFmApiKey = key) }
                actions.onLyricsSettingsChanged()
            },
            onDismiss = { lastFmKeyOpen = false },
        )
    }
}

private enum class AudioChoice { JIO, YOUTUBE }

/** Rank, optional tile, name + status, optional switch, then the up / down arrows. */
@Composable
private fun SourceRow(
    rank: Int,
    title: String,
    status: String,
    accentStatus: Boolean,
    icon: ImageVector?,
    checked: Boolean?,
    onCheckedChange: (Boolean) -> Unit,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pressClickable(onClick = onClick) else Modifier)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "$rank",
            modifier = Modifier.width(18.dp),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (icon != null) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
        } else {
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = if (accentStatus) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (checked != null) {
            Switch(checked = checked, onCheckedChange = onCheckedChange, colors = auralisSwitchColors())
        }
        ArrowButton(Icons.Rounded.KeyboardArrowUp, "Move $title up", canMoveUp, onMoveUp)
        ArrowButton(Icons.Rounded.KeyboardArrowDown, "Move $title down", canMoveDown, onMoveDown)
    }
}

@Composable
private fun ArrowButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(40.dp).alpha(if (enabled) 1f else 0.3f)) {
        Icon(icon, description, tint = MaterialTheme.colorScheme.onSurface)
    }
}
