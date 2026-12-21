package com.auralis.app.ui.glass

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralis.app.ui.components.AuralisLogo
import com.auralis.app.ui.components.AccountAvatar
import com.auralis.app.ui.motion.pressClickable
import com.auralis.app.ui.nav.Tab
import com.auralis.app.ui.theme.GlassTokens

/** Wordmark on the left (or a back button on pushed screens). The dock owns Settings now. */
@Composable
fun GlassTopBar(
    showBack: Boolean,
    onBack: () -> Unit,
    collapseProgress: Float = 0f,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().height(androidx.compose.ui.unit.lerp(64.dp, 56.dp, collapseProgress)).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBack) {
            GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
        } else {
            AuralisLogo(
                modifier = Modifier
                    .height(androidx.compose.ui.unit.lerp(38.dp, 30.dp, collapseProgress))
                    .graphicsLayer {
                        val scale = 1f - 0.10f * collapseProgress
                        scaleX = scale
                        scaleY = scale
                    },
            )
        }
        Box(Modifier.weight(1f))
        trailing?.invoke()
    }
}

/**
 * Circular glass profile button for the YouTube Home header: 44dp, a thin 2dp dark translucent
 * ring (the Obsidian glass token) and a ripple. Tapping opens Settings.
 */
@Composable
fun GlassAvatarButton(imageUrl: String?, name: String?, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .pressClickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AccountAvatar(
            imageUrl = imageUrl,
            contentDescription = name ?: "Account",
            iconTint = GlassTokens.Silver,
            modifier = Modifier.matchParentSize().background(GlassTokens.Surface2),
        )
        Box(Modifier.matchParentSize().border(2.dp, GlassTokens.Cream14, CircleShape))
    }
}

private data class GlassNavItem(val tab: Tab, val label: String, val icon: ImageVector)

private val GlassNavItems = listOf(
    GlassNavItem(Tab.HOME, "Home", Icons.Rounded.Home),
    GlassNavItem(Tab.SEARCH, "Search", Icons.Rounded.Search),
    GlassNavItem(Tab.LIBRARY, "Library", Icons.Rounded.LibraryMusic),
)

/** Floating glass pill; the active tab inverts to cream fill with an indigo icon and label. */
@Composable
fun GlassNavBar(selected: Tab?, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    GlassPanel(
        modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
        CircleShape,
    ) {
        Row(Modifier.fillMaxWidth().padding(6.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            GlassNavItems.forEach { item ->
                val active = item.tab == selected
                val tint = if (active) GlassTokens.Indigo else GlassTokens.Cream55
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(CircleShape)
                        .background(
                            if (active) {
                                Brush.horizontalGradient(listOf(GlassTokens.Cream, GlassTokens.Cream))
                            } else {
                                Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                            },
                        )
                        .selectable(selected = active, role = Role.Tab, onClick = { onSelect(item.tab) })
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                    Text(
                        item.label,
                        color = if (active) GlassTokens.Indigo else GlassTokens.Cream55,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Medium,
                    )
                }
            }
        }
    }
}
