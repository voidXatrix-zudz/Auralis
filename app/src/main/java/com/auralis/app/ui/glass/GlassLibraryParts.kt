package com.auralis.app.ui.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.auralis.app.ui.components.AccountAvatar
import com.auralis.app.ui.components.ArtistAvatar
import com.auralis.app.ui.motion.CreamyAnimatedContent
import com.auralis.app.ui.motion.CreamyAnimatedVisibility
import com.auralis.app.ui.motion.pressClickable
import com.auralis.app.ui.motion.pressScale
import com.auralis.app.ui.screens.LibrarySortOption

/** An artist shown in the Library's "Followed artists" section and under the Artists filter. */
data class LibraryArtist(
    val name: String,
    val browseId: String? = null,
    val imageUrl: String? = null,
)

/** One row of a Library bottom sheet. */
data class LibrarySheetAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

/** Colours of the Library screen, taken from the reference recording. */
internal object LibraryPalette {
    val Canvas = Color(0xFF000000)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFAFAFAF)
    val Accent = Color(0xFFAE78F0)
    val ChipFill = Color(0xFF1B1A1D)
    val LikedStart = Color(0xFF5A2AF0)
    val LikedEnd = Color(0xFF9AA2E0)
    val LocalTile = Color(0xFF2C7B4E)
    val DownloadedTile = Color(0xFF1B6943)
}

/** Square art slot shared by list rows and grid cells. */
private val LibraryArtSize = 64.dp

/** Height of the fixed pill row below the status bar, including its margins. */
val LibraryChromeBodyHeight = 64.dp

/**
 * The Library's fixed top chrome: a glass pill (add, search, profile) pinned top-right, and a glass
 * bar that fades in behind it, carrying the page title, once the large title has scrolled away.
 * The bar never takes touches; only the three pill buttons do.
 */
@Composable
fun LibraryTopChrome(
    collapsed: Boolean,
    statusTop: Dp,
    searchActive: Boolean,
    profileImageUrl: String?,
    onSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlus: () -> Unit,
    plusOpen: Boolean,
    onPlusDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    plusMenuContent: @Composable ColumnScope.() -> Unit,
) {
    val barAlpha by animateFloatAsState(if (collapsed) 1f else 0f, tween(200), label = "libraryBar")
    val barShape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
    Box(modifier.fillMaxWidth().height(statusTop + LibraryChromeBodyHeight)) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = barAlpha }
                .clip(barShape)
                .background(LibraryPalette.Canvas.copy(alpha = 0.78f))
                .glassSurface(GlassKind.Surface, barShape),
        )
        Row(
            Modifier.align(Alignment.TopEnd).padding(top = statusTop + 8.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Your Library",
                Modifier.graphicsLayer { alpha = barAlpha },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = LibraryPalette.TextPrimary,
                maxLines = 1,
            )
            Spacer(Modifier.width(12.dp))
            Row(
                Modifier.height(48.dp).clip(CircleShape).glassSurface(GlassKind.Surface, CircleShape).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    PillButton(Icons.Rounded.Add, "Add", LibraryPalette.TextPrimary, onPlus)
                    GlassMenu(plusOpen, onPlusDismiss, content = plusMenuContent)
                }
                PillButton(
                    Icons.Rounded.Search,
                    "Search library",
                    if (searchActive) LibraryPalette.Accent else LibraryPalette.TextPrimary,
                    onSearch,
                )
                Box(
                    Modifier.size(40.dp).clip(CircleShape).pressClickable(role = Role.Button, onClick = onOpenSettings),
                    contentAlignment = Alignment.Center,
                ) {
                    AccountAvatar(
                        imageUrl = profileImageUrl,
                        contentDescription = "Open settings",
                        modifier = Modifier.size(34.dp).clip(CircleShape),
                    )
                }
            }
        }
    }
}

@Composable
private fun PillButton(icon: ImageVector, description: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).pressClickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(22.dp)) }
}

/**
 * Flat list row: art, two text lines and an optional trailing action, with no card behind it.
 * [onClick] may be null for rows that do nothing yet (no ripple is drawn then).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryFlatRow(
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    subtitleTrailing: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    art: @Composable () -> Unit,
) {
    val pressSource = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .pressScale(pressSource)
                        .combinedClickable(
                            interactionSource = pressSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = onClick,
                            onLongClick = onLongClick,
                        )
                } else Modifier,
            )
            .padding(start = 16.dp, end = if (trailing != null) 0.dp else 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(LibraryArtSize)) { art() }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = LibraryPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                CreamyAnimatedContent(targetState = subtitle, label = "libraryRowSubtitle") { text ->
                    Text(
                        text,
                        style = MaterialTheme.typography.bodySmall,
                        color = LibraryPalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (subtitleTrailing != null) {
                    Spacer(Modifier.width(6.dp))
                    subtitleTrailing()
                }
            }
        }
        trailing?.invoke()
    }
}

/** Grid cell: square art with the title and subtitle underneath. Long-press opens the item sheet. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryGridCell(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    subtitleTrailing: (@Composable () -> Unit)? = null,
    art: @Composable () -> Unit,
) {
    val pressSource = remember { MutableInteractionSource() }
    Column(
        modifier
            .pressScale(pressSource)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                interactionSource = pressSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(4.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) { art() }
        Text(
            title,
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.titleSmall,
            color = LibraryPalette.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            CreamyAnimatedContent(targetState = subtitle, label = "libraryCellSubtitle") { text ->
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    color = LibraryPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (subtitleTrailing != null) {
                Spacer(Modifier.width(6.dp))
                subtitleTrailing()
            }
        }
    }
}

/** Filter chip: dark fill with white text; the selected chip inverts to white with black text. */
@Composable
fun LibraryChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .background(if (selected) LibraryPalette.TextPrimary else LibraryPalette.ChipFill)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) LibraryPalette.Canvas else LibraryPalette.TextPrimary,
            maxLines = 1,
        )
    }
}

/** Section heading inside the Library list, e.g. "Followed artists". */
@Composable
fun LibrarySectionHeading(text: String) {
    Text(
        text,
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = LibraryPalette.TextPrimary,
    )
}

/** Round artist photo row used by the Artists filter and the Followed artists section. */
@Composable
fun LibraryArtistRow(artist: LibraryArtist) {
    LibraryFlatRow(title = artist.name, subtitle = "Artist", onClick = null) {
        ArtistAvatar(name = artist.name, browseId = artist.browseId, imageUrl = artist.imageUrl, size = LibraryArtSize)
    }
}

/** "Sort by" bottom sheet: the selected option carries a check, plus a way back to the default order. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibrarySortSheet(
    selected: LibrarySortOption,
    onSelect: (LibrarySortOption) -> Unit,
    onDefaultOrder: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    GlassLiquidSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Text(
            "Sort by",
            Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = LibraryPalette.TextPrimary,
        )
        LibrarySortOption.entries.forEach { option ->
            SheetRow(
                label = option.label,
                active = option == selected,
                onClick = { onSelect(option) },
            )
        }
        SheetRow(label = "Back to the default order", active = false, onClick = onDefaultOrder)
        Spacer(Modifier.navigationBarsPadding().height(12.dp))
    }
}

/** Bottom sheet for one playlist: its name as the title and one row per action. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryItemSheet(
    title: String,
    actions: List<LibrarySheetAction>,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    GlassLiquidSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Text(
            title,
            Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = LibraryPalette.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions.forEach { action ->
            Row(
                Modifier.fillMaxWidth().pressClickable(role = Role.Button, onClick = action.onClick).padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(action.icon, null, tint = LibraryPalette.TextSecondary, modifier = Modifier.size(22.dp))
                Text(action.label, style = MaterialTheme.typography.bodyLarge, color = LibraryPalette.TextPrimary)
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(12.dp))
    }
}

@Composable
private fun SheetRow(label: String, active: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressClickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active) LibraryPalette.Accent else LibraryPalette.TextPrimary,
        )
        CreamyAnimatedVisibility(visible = active, label = "sheetCheck") {
            Icon(Icons.Rounded.Check, null, tint = LibraryPalette.Accent, modifier = Modifier.size(20.dp))
        }
    }
}
