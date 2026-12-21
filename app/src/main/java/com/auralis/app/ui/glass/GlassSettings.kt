package com.auralis.app.ui.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Lens
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.auralis.app.BuildConfig
import com.auralis.app.domain.model.AppSettings
import com.auralis.app.domain.model.MusicSource
import com.auralis.app.domain.model.PerformanceMode
import com.auralis.app.domain.model.ReplayGainMode
import com.auralis.app.domain.model.ThemeStyle
import com.auralis.app.glass.backdrop.backdrops.layerBackdrop
import com.auralis.app.glass.backdrop.backdrops.rememberLayerBackdrop
import com.auralis.app.ui.components.AccountAvatar
import com.auralis.app.ui.components.LocalDockBottomInset
import com.auralis.app.ui.components.PlayerBackgroundSelector
import com.auralis.app.ui.performance.LocalPerformanceProfile
import com.auralis.app.ui.performance.LocalPerformanceReason
import com.auralis.app.ui.performance.VisualPerformanceTier
import com.auralis.app.ui.motion.CreamyAnimatedContent
import com.auralis.app.ui.motion.CreamyAnimatedVisibility
import com.auralis.app.ui.motion.creamyItemReveal
import com.auralis.app.ui.motion.pressClickable
import com.auralis.app.ui.theme.GlassTokens
import kotlin.math.roundToInt

/**
 * Glassmorphic Settings: a large title that collapses into a small top bar, a search pill, a
 * profile card and grouped 24dp cards. All controls map to the real AppSettings fields and
 * persist through the same onUpdate callback as the Normal screen.
 */
@Composable
fun GlassSettingsScreen(
    settings: AppSettings,
    sources: List<MusicSource>,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onAddFolder: () -> Unit,
    onRemoveSource: (MusicSource) -> Unit,
    onOpenAbout: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenWrapped: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenLogs: () -> Unit,
    modifier: Modifier,
    onBack: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    updateChecking: Boolean = false,
    updateStatus: String? = null,
    updateAvailableVersion: String? = null,
    clerkSignedIn: Boolean = false,
    clerkName: String = "",
    clerkEmail: String = "",
    accountImageUrl: String? = null,
    onClerkSignOut: () -> Unit = {},
) {
    var query by remember { mutableStateOf("") }
    var pendingRemoval by remember { mutableStateOf<MusicSource?>(null) }
    val listState = rememberLazyListState()
    val collapsed by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 36
        }
    }
    val collapse by animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 320f),
        label = "settingsHeader",
    )
    val q = query.trim()

    fun matches(vararg keys: String): Boolean =
        q.isBlank() || keys.any { it.contains(q, ignoreCase = true) }

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 24.dp + LocalDockBottomInset.current,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .graphicsLayer { alpha = 1f - collapse },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                    Text(
                        "Settings",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = lerp(40.sp, 22.sp, collapse),
                        ),
                        fontWeight = FontWeight.Bold,
                        color = GlassTokens.Silver,
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .graphicsLayer {
                                val scale = 1f - 0.06f * collapse
                                scaleX = scale
                                scaleY = scale
                            },
                    )
                }
            }
            item {
                GlassSearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Search settings",
                    leading = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                ProfileCard(
                    sourceCount = sources.size,
                    signedIn = clerkSignedIn,
                    name = clerkName,
                    email = clerkEmail,
                    imageUrl = accountImageUrl,
                )
            }

            if (clerkSignedIn && matches("Account", "profile", "sign out", "clerk", "email")) {
                item {
                    Box(Modifier.fillMaxWidth().then(creamyItemReveal())) {
                    SettingsGroup("Account", Icons.Rounded.Person) {
                        InfoNote(
                            clerkName.ifBlank { "Signed in" } +
                                if (clerkEmail.isNotBlank()) " · $clerkEmail" else "",
                        )
                        RowItem(
                            Icons.AutoMirrored.Rounded.Logout,
                            "Sign out",
                            "Return to the AURALIS sign-in screen",
                            onClerkSignOut,
                            showDivider = false,
                        )
                    }
                    }
                }
            }

            if (matches("Appearance", "theme", "glass", "clarity", "accent", "performance", "dock", "blur", "refraction", "rainbow", "frost", "light")) {
                item {
                    Box(Modifier.fillMaxWidth().then(creamyItemReveal())) {
                    SettingsGroup("Appearance", Icons.Rounded.Palette) {
                        AppearanceSection(settings, onUpdate)
                    }
                    }
                }
            }
            if (matches("Playback", "equalizer", "bass", "speed", "balance", "replay", "crossfade", "gesture")) {
                item {
                    Box(Modifier.fillMaxWidth().then(creamyItemReveal())) {
                    SettingsGroup("Playback", Icons.Rounded.Headphones) {
                        PlaybackSection(settings, onUpdate, onOpenEqualizer)
                    }
                    }
                }
            }
            if (matches("Lyrics", "Library", "lyric", "scroll", "size", "folder", "songs")) {
                item {
                    Box(Modifier.fillMaxWidth().then(creamyItemReveal())) {
                    SettingsGroup("Lyrics & Library", Icons.Rounded.Lyrics) {
                        LyricsSection(settings, onUpdate, sources)
                    }
                    }
                }
            }
            if (matches("Storage", "Download", "folder", "library", "source")) {
                item {
                    Box(Modifier.fillMaxWidth().then(creamyItemReveal())) {
                    SettingsGroup("Storage & Download", Icons.Rounded.Storage) {
                        StorageSection(sources, onAddFolder, pendingRemoval = { pendingRemoval = it })
                    }
                    }
                }
            }
            if (matches("Extensions", "equalizer", "wrapped")) {
                item {
                    Box(Modifier.fillMaxWidth().then(creamyItemReveal())) {
                    SettingsGroup("Extensions", Icons.Rounded.Extension) {
                        RowItem(Icons.Rounded.Equalizer, "Equalizer", "Presets, bands, bass boost and virtualizer", onOpenEqualizer)
                        RowItem(Icons.Rounded.Insights, "AURALIS Wrapped", "Your listening recap and top tracks", onOpenWrapped, showDivider = false)
                    }
                    }
                }
            }
            if (matches("Files", "Metadata", "App", "version", "folder", "scan", "update")) {
                item {
                    Box(Modifier.fillMaxWidth().then(creamyItemReveal())) {
                    SettingsGroup("Files, Metadata & App", Icons.Rounded.Folder) {
                        RowItem(Icons.Rounded.FolderOpen, "Music folders", "${sources.size} linked folder${if (sources.size == 1) "" else "s"}", null)
                        RowItem(Icons.Rounded.Tune, "Metadata editor", "Available from Now Playing → Edit tags", null)
                        RowItem(Icons.Rounded.Refresh, "Check for updates", updateSubtitle(updateChecking, updateStatus, updateAvailableVersion), onCheckForUpdates)
                        RowItem(Icons.Rounded.AutoAwesome, "AURALIS version", BuildConfig.VERSION_NAME, null, showDivider = false)
                        InfoNote("Tag edits are written on-device. Nothing is uploaded.")
                    }
                    }
                }
            }
            if (matches("Backup", "restore", "export")) {
                item {
                    Box(Modifier.fillMaxWidth().then(creamyItemReveal())) {
                    SettingsGroup("Backup", Icons.Rounded.Backup) {
                        RowItem(Icons.Rounded.CloudUpload, "Backup & restore", "Versioned JSON export and restore", onOpenBackup, showDivider = false)
                    }
                    }
                }
            }
            if (matches("Logs", "diagnostics", "privacy", "support")) {
                item {
                    Box(Modifier.fillMaxWidth().then(creamyItemReveal())) {
                    SettingsGroup("Logs", Icons.Rounded.BugReport) {
                        RowItem(Icons.Rounded.BugReport, "Logs & diagnostics", "Device checks, app logs and export", onOpenLogs)
                        InfoNote("Diagnostics stay on this device. AURALIS does not upload listening history or crash logs.")
                    }
                    }
                }
            }
            if (matches("About", "privacy", "version", "app")) {
                item {
                    Box(Modifier.fillMaxWidth().then(creamyItemReveal())) {
                    SettingsGroup("About", Icons.Rounded.Info) {
                        RowItem(Icons.Rounded.Info, "About & privacy", "Licences, privacy and project credits", onOpenAbout, showDivider = false)
                    }
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }

        // Compact top bar appears once the large title scrolls away.
        if (collapse > 0.01f) {
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(56.dp)
                    .graphicsLayer { alpha = collapse }
                    .background(GlassTokens.TINT_COLOR_DOCK.copy(alpha = 0.82f))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack, size = 40.dp)
                Text(
                    "Settings",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = GlassTokens.Silver,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
    }

    pendingRemoval?.let { source ->
        GlassDialog(
            title = "Remove folder?",
            message = "“${source.name}” will be removed from your library. Files on your device are not touched.",
            confirmLabel = "Remove",
            onConfirm = {
                onRemoveSource(source)
                pendingRemoval = null
            },
            onDismiss = { pendingRemoval = null },
        )
    }
}

@Composable
private fun ProfileCard(
    sourceCount: Int,
    signedIn: Boolean,
    name: String,
    email: String,
    imageUrl: String?,
) {
    GlassPanel(Modifier.fillMaxWidth(), RoundedCornerShape(GlassTokens.RadiusCard)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            AccountAvatar(
                imageUrl = if (signedIn) imageUrl else null,
                contentDescription = if (signedIn) name.ifBlank { "Account" } else null,
                iconTint = GlassTokens.Silver,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(GlassTokens.Cream20)
                    .border(1.dp, GlassTokens.Cream14, CircleShape),
            )
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                CreamyAnimatedContent(targetState = signedIn, label = "glassProfileCopy") { signed ->
                    Column {
                        if (signed) {
                            Text(name.ifBlank { "Signed in" }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                email.ifBlank { "Signed in to AURALIS" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text("Local listener", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Offline library · $sourceCount folder${if (sourceCount == 1) "" else "s"} linked", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SettingsGroup(title: String, icon: ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Row(Modifier.padding(start = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = GlassTokens.SilverMuted, modifier = Modifier.size(15.dp))
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp),
                fontWeight = FontWeight.SemiBold,
                color = GlassTokens.SilverMuted,
                modifier = Modifier.padding(start = 7.dp),
            )
        }
        GlassPanel(Modifier.fillMaxWidth(), RoundedCornerShape(GlassTokens.RadiusCard)) {
            Column(Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
private fun AppearanceSection(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val dockGlass = LocalDockGlassStyle.current
    val profile = LocalPerformanceProfile.current
    val performanceReason = LocalPerformanceReason.current
    // the persisted GlassConfig is the source of truth; a slider drag writes a transient
    // copy so the preview and the real surfaces move on the same frame.
    val persistedConfig = LocalGlassConfig.current
    val drag = LocalGlassDrag.current
    val liveConfig = drag.value ?: persistedConfig
    var sliderDragging by remember { mutableStateOf(false) }
    DisposableEffect(drag) {
        onDispose { if (sliderDragging) drag.value = null }
    }
    fun percent(value: Float): Int = (value.coerceIn(0f, 1f) * 100f).roundToInt()
    fun preview(transform: (GlassConfig) -> GlassConfig) {
        drag.value = transform(drag.value ?: persistedConfig)
    }
    val clarityPercent = liveConfig.glassClarity.coerceIn(0, 100)
    val dockPercent = liveConfig.dockTransparency.coerceIn(0, 100)

    SegmentedRow(
        icon = Icons.Rounded.Palette,
        title = "Theme style",
        description = "Glassmorphism adds live backdrop blur and refraction",
    ) {
        Segmented(
            options = listOf(ThemeStyle.NORMAL to "Normal", ThemeStyle.GLASSMORPHIC to "Glass"),
            selected = settings.themeStyle,
            onSelect = { style -> onUpdate { it.copy(themeStyle = style) } },
        )
    }
    Divider()
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TintedIcon(Icons.Rounded.Image)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Player background", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text("Full-screen photo behind the player", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        PlayerBackgroundSelector(
            selected = settings.playerBackground,
            onSelect = { option -> onUpdate { it.copy(playerBackground = option) } },
            modifier = Modifier.padding(top = 12.dp),
        )
    }
    Divider()
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TintedIcon(Icons.Rounded.Tune)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Glass clarity", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "Glass clarity: all glass surfaces",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("$clarityPercent%", style = MaterialTheme.typography.labelMedium, color = GlassTokens.SilverMuted)
        }
        Slider(
            value = clarityPercent / 100f,
            onValueChange = { value ->
                sliderDragging = true
                preview { it.copy(glassClarity = percent(value)) }
            },
            onValueChangeFinished = {
                sliderDragging = false
                onUpdate { it.copy(glassClarity = clarityPercent) }
            },
            colors = violetSliderColors(),
            modifier = Modifier.padding(top = 4.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15 to "Frosted", 50 to "Balanced", 85 to "Clear").forEach { (value, label) ->
                GlassChip(
                    label,
                    clarityPercent == value,
                    {
                        sliderDragging = false
                        drag.value = null
                        onUpdate { it.copy(glassClarity = value) }
                    },
                    blur = false,
                )
            }
        }
    }
    Divider()
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TintedIcon(Icons.Rounded.Palette)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Dock transparency", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "Dock transparency: dock only",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("$dockPercent%", style = MaterialTheme.typography.labelMedium, color = GlassTokens.SilverMuted)
        }
        Slider(
            value = dockPercent / 100f,
            onValueChange = { value ->
                sliderDragging = true
                preview { it.copy(dockTransparency = percent(value)) }
            },
            onValueChangeFinished = {
                sliderDragging = false
                onUpdate { it.copy(dockGlassOpacity = dockPercent) }
            },
            colors = violetSliderColors(),
            modifier = Modifier.padding(top = 4.dp),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Clear", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Solid", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Divider()
    val look = liveConfig.look
    fun previewLook(transform: (GlassLook) -> GlassLook) {
        sliderDragging = true
        preview { it.copy(look = transform(it.look)) }
    }
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text("Liquid glass", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "Real glass bends and splits light instead of only blurring it. Every glass surface follows these.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LiquidGlassPreview(Modifier.padding(top = 12.dp))
        CreamyAnimatedVisibility(visible = !liveConfig.hasLens, label = "glassLensNote") {
            InfoNote("Refraction and Rainbow need Android 13+ and Medium or High performance. Blur, Frost and Light still work.")
        }
    }
    Divider()
    LiquidSliderRow(
        icon = Icons.Rounded.BlurOn,
        title = "Blur",
        subtitle = "How soft the backdrop looks (50% = default)",
        valueLabel = "${look.blur}%",
        value = look.blur,
        onPreview = { v -> previewLook { it.copy(blur = v) } },
        onCommit = { v -> sliderDragging = false; onUpdate { it.copy(glassBlur = v) } },
    )
    Divider()
    LiquidSliderRow(
        icon = Icons.Rounded.Lens,
        title = "Refraction",
        subtitle = "Bends light at the glass edge (50% = default)",
        valueLabel = "${look.refraction}%",
        value = look.refraction,
        onPreview = { v -> previewLook { it.copy(refraction = v) } },
        onCommit = { v -> sliderDragging = false; onUpdate { it.copy(glassRefraction = v) } },
    )
    Divider()
    LiquidSliderRow(
        icon = Icons.Rounded.Gradient,
        title = "Rainbow",
        subtitle = "Splits the bent edge into colour",
        valueLabel = "${look.rainbow}%",
        value = look.rainbow,
        onPreview = { v -> previewLook { it.copy(rainbow = v) } },
        onCommit = { v -> sliderDragging = false; onUpdate { it.copy(glassRainbow = v) } },
    )
    Divider()
    LiquidSliderRow(
        icon = Icons.Rounded.AcUnit,
        title = "Frost",
        subtitle = "Turns the glass milky",
        valueLabel = "${look.frost}%",
        value = look.frost,
        onPreview = { v -> previewLook { it.copy(frost = v) } },
        onCommit = { v -> sliderDragging = false; onUpdate { it.copy(glassFrost = v) } },
    )
    Divider()
    LiquidSliderRow(
        icon = Icons.Rounded.LightMode,
        title = "Light",
        subtitle = "Turns the bright rim light around the glass (needs outlines on)",
        valueLabel = "${(look.lightAngleDegrees.roundToInt()) % 360}\u00B0",
        value = look.light,
        onPreview = { v -> previewLook { it.copy(light = v) } },
        onCommit = { v -> sliderDragging = false; onUpdate { it.copy(glassLight = v) } },
    )
    Divider()
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        DockGlassPreview(
            fillAlpha = dockGlass.fillAlpha,
            blurDp = dockGlass.blurDp,
            outlines = dockGlass.outlines,
            modifier = Modifier.fillMaxWidth(),
        )
        val hint = dockGlass.limitedReason
        CreamyAnimatedVisibility(visible = hint != null, label = "dockGlassHint") {
            InfoNote(hint.orEmpty())
        }
    }
    Divider()
    Row(
        Modifier
            .fillMaxWidth()
            .pressClickable(
                role = Role.Button,
                onClick = {
                    drag.value = null
                    onUpdate {
                        it.copy(
                            dockGlassOpacity = GlassConfig.DEFAULT_DOCK_TRANSPARENCY,
                            glassClarity = GlassConfig.DEFAULT_GLASS_CLARITY,
                            glassBlur = GlassLook.DEFAULT_BLUR,
                            glassRefraction = GlassLook.DEFAULT_REFRACTION,
                            glassRainbow = GlassLook.DEFAULT_RAINBOW,
                            glassFrost = GlassLook.DEFAULT_FROST,
                            glassLight = GlassLook.DEFAULT_LIGHT,
                        )
                    }
                },
            )
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintedIcon(Icons.Rounded.Refresh)
        Text(
            "Reset to default",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 12.dp),
        )
        Spacer(Modifier.weight(1f))
        Text(
            "${GlassConfig.DEFAULT_DOCK_TRANSPARENCY}% · ${GlassConfig.DEFAULT_GLASS_CLARITY}%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Divider()
    ToggleRow(
        icon = Icons.Rounded.AutoAwesome,
        title = "Glass outlines",
        description = "1dp specular hairline around glass surfaces",
        checked = liveConfig.outlinesEnabled,
        onCheckedChange = { enabled -> onUpdate { it.copy(glassOutlines = enabled) } },
    )
    Divider()
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TintedIcon(Icons.Rounded.Speed)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Performance", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "Automatic tunes visual effects; audio quality is unchanged",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box(Modifier.padding(top = 10.dp)) {
            Segmented(
                options = PerformanceMode.entries.map { it to it.name.lowercase().replaceFirstChar { c -> c.uppercase() } },
                selected = settings.performanceProfile,
                onSelect = { mode -> onUpdate { it.copy(performanceProfile = mode) } },
            )
        }
        // Live result: proves the resolver actually ran and shows what Automatic picked.
        Text(
            text = if (settings.performanceProfile == PerformanceMode.AUTOMATIC) {
                "Automatic · currently ${profile.tier.displayName()}" + (performanceReason?.let { " ($it)" } ?: "")
            } else {
                "Active profile: ${profile.tier.displayName()}"
            },
            style = MaterialTheme.typography.bodySmall,
            color = GlassTokens.Violet,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun PlaybackSection(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onOpenEqualizer: () -> Unit,
) {
    var replayOpen by remember { mutableStateOf(false) }
    RowItem(Icons.Rounded.Equalizer, "Equalizer", "Open presets and bands", onOpenEqualizer)
    ToggleRow(
        icon = Icons.Rounded.Equalizer,
        title = "Equalizer enabled",
        description = "Apply the selected preset to playback",
        checked = settings.eqEnabled,
        onCheckedChange = { on -> onUpdate { it.copy(eqEnabled = on) } },
    )
    ToggleRow(
        icon = Icons.Rounded.Speed,
        title = "Bass boost",
        description = "Adds low-end weight (${settings.bassDb.roundToInt()} dB)",
        checked = settings.bassBoostEnabled,
        onCheckedChange = { on -> onUpdate { it.copy(bassBoostEnabled = on) } },
    )
    ToggleRow(
        icon = Icons.Rounded.Headphones,
        title = "Virtualizer",
        description = "Widens the stereo image",
        checked = settings.virtualizerEnabled,
        onCheckedChange = { on -> onUpdate { it.copy(virtualizerEnabled = on) } },
    )
    Divider()
    SliderRow(
        icon = Icons.Rounded.Speed,
        title = "Playback speed",
        valueLabel = "${"%.2f".format(settings.speed)}×",
        value = settings.speed,
        range = 0.5f..2f,
        onChange = { value -> onUpdate { it.copy(speed = value) } },
    )
    SliderRow(
        icon = Icons.Rounded.Tune,
        title = "Balance",
        valueLabel = when {
            settings.balance < -0.02f -> "Left ${(-settings.balance * 100).roundToInt()}%"
            settings.balance > 0.02f -> "Right ${(settings.balance * 100).roundToInt()}%"
            else -> "Centre"
        },
        value = settings.balance,
        range = -1f..1f,
        onChange = { value -> onUpdate { it.copy(balance = value) } },
    )
    Divider()
    SettingRow(
        icon = Icons.Rounded.Insights,
        title = "Replay gain",
        description = "Normalise loudness across tracks",
    ) {
        Box {
            GlassChip(
                settings.replayGain.name.lowercase().replaceFirstChar { c -> c.uppercase() },
                selected = false,
                onClick = { replayOpen = true },
                blur = false,
            )
            GlassMenu(replayOpen, { replayOpen = false }) {
                ReplayGainMode.entries.forEach { mode ->
                    DropdownMenuItem(
                        text = { Text(mode.name.lowercase().replaceFirstChar { c -> c.uppercase() }) },
                        onClick = {
                            onUpdate { it.copy(replayGain = mode) }
                            replayOpen = false
                        },
                    )
                }
            }
        }
    }
    SliderRow(
        icon = Icons.Rounded.Speed,
        title = "Crossfade",
        valueLabel = "${settings.crossfadeSeconds}s",
        value = settings.crossfadeSeconds.toFloat(),
        range = 0f..12f,
        steps = 11,
        onChange = { value -> onUpdate { it.copy(crossfadeSeconds = value.roundToInt()) } },
    )
    Divider()
    ToggleRow(
        icon = Icons.Rounded.Headphones,
        title = "Resume on reconnect",
        description = "Continue after headphones or a car kit reconnect",
        checked = settings.resumeOnOutputReconnect,
        onCheckedChange = { on -> onUpdate { it.copy(resumeOnOutputReconnect = on) } },
    )
    ToggleRow(
        icon = Icons.Rounded.Speed,
        title = "Keep screen on in car",
        description = "Prevents the display sleeping while driving",
        checked = settings.carKeepScreenOn,
        onCheckedChange = { on -> onUpdate { it.copy(carKeepScreenOn = on) } },
    )
    ToggleRow(
        icon = Icons.Rounded.Tune,
        title = "Swipe gestures",
        description = "Swipe artwork to change tracks",
        checked = settings.gestureSwipeEnabled,
        onCheckedChange = { on -> onUpdate { it.copy(gestureSwipeEnabled = on) } },
    )
    ToggleRow(
        icon = Icons.Rounded.Tune,
        title = "Seek gestures",
        description = "Horizontal drag to seek",
        checked = settings.gestureSeekEnabled,
        onCheckedChange = { on -> onUpdate { it.copy(gestureSeekEnabled = on) } },
        showDivider = false,
    )
}

@Composable
private fun LyricsSection(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, sources: List<MusicSource>) {
    SliderRow(
        icon = Icons.Rounded.Lyrics,
        title = "Lyric size",
        valueLabel = "${settings.lyricSizeSp}sp",
        value = settings.lyricSizeSp.toFloat(),
        range = 14f..40f,
        steps = 25,
        onChange = { value -> onUpdate { it.copy(lyricSizeSp = value.roundToInt()) } },
    )
    ToggleRow(
        icon = Icons.Rounded.Lyrics,
        title = "Auto-scroll lyrics",
        description = "Follow the current line during playback",
        checked = settings.lyricsAutoScroll,
        onCheckedChange = { on -> onUpdate { it.copy(lyricsAutoScroll = on) } },
    )
    ToggleRow(
        icon = Icons.Rounded.Storage,
        title = "Auto-scan new songs",
        description = "Keep the library in sync with device storage and added folders",
        checked = settings.autoScanEnabled,
        onCheckedChange = { on -> onUpdate { it.copy(autoScanEnabled = on) } },
    )
    ToggleRow(
        icon = Icons.Rounded.FolderOpen,
        title = "Include subfolders",
        description = "Scan nested folders inside each chosen folder",
        checked = settings.includeSubfolders,
        onCheckedChange = { on -> onUpdate { it.copy(includeSubfolders = on) } },
    )
    SliderRow(
        icon = Icons.Rounded.Speed,
        title = "Lyrics offset",
        valueLabel = when {
            settings.lyricsOffsetMs > 0 -> "+${settings.lyricsOffsetMs} ms"
            else -> "${settings.lyricsOffsetMs} ms"
        },
        value = settings.lyricsOffsetMs.toFloat(),
        range = -2_000f..2_000f,
        steps = 79,
        onChange = { value ->
            onUpdate { it.copy(lyricsOffsetMs = (value / 50f).roundToInt() * 50) }
        },
    )
    SliderRow(
        icon = Icons.Rounded.Lyrics,
        title = "Double-tap seek",
        valueLabel = "${settings.doubleTapSeekSeconds}s",
        value = settings.doubleTapSeekSeconds.toFloat(),
        range = 5f..60f,
        steps = 54,
        onChange = { value -> onUpdate { it.copy(doubleTapSeekSeconds = value.roundToInt()) } },
    )
    Divider()
    RowItem(
        Icons.Rounded.FolderOpen,
        "Library folders",
        "${sources.size} linked · ${if (sources.isEmpty()) "add one below" else "ready to scan"}",
        null,
        showDivider = false,
    )
}

@Composable
private fun StorageSection(sources: List<MusicSource>, onAddFolder: () -> Unit, pendingRemoval: (MusicSource) -> Unit) {
    CreamyAnimatedContent(targetState = sources.isEmpty(), label = "glassStorageSources") { empty ->
        if (empty) {
            InfoNote("No music folders yet. Add a folder to build your offline library.")
        } else {
            Column {
                sources.forEach { source ->
                    SettingRow(
                        icon = Icons.Rounded.FolderOpen,
                        title = source.name,
                        description = "Music folder",
                    ) {
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .pressClickable { pendingRemoval(source) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Delete, "Remove ${source.name}", tint = GlassTokens.SilverMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
    Divider()
    RowItem(Icons.Rounded.Add, "Add music folder", "Pick a folder with the system picker", onAddFolder, showDivider = false)
}

@Composable
private fun SegmentedRow(
    icon: ImageVector,
    title: String,
    description: String,
    content: @Composable () -> Unit,
) {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TintedIcon(icon)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Box(Modifier.padding(top = 10.dp)) { content() }
    }
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    showDivider: Boolean = true,
) {
    SettingRow(icon, title, description, showDivider = showDivider) {
        GlassSwitch(checked, onCheckedChange)
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    description: String?,
    showDivider: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.pressClickable(onClick = onClick) else Modifier)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TintedIcon(icon)
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                CreamyAnimatedContent(targetState = description, label = "glassSettingDescription") { text ->
                    if (text != null) {
                        Text(
                            text,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            trailing()
            if (onClick != null) {
                Icon(
                    Icons.Rounded.ChevronRight,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(start = 4.dp).size(18.dp),
                )
            }
        }
        if (showDivider) Divider()
    }
}

@Composable
private fun RowItem(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: (() -> Unit)?,
    showDivider: Boolean = true,
) {
    SettingRow(icon = icon, title = title, description = description, showDivider = showDivider, onClick = onClick)
}

@Composable
private fun TintedIcon(icon: ImageVector) {
    Box(
        Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(GlassTokens.Cream10)
            .border(1.dp, GlassTokens.Cream14, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = GlassTokens.Cream, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun Divider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 58.dp)
            .height(1.dp)
            .background(GlassTokens.Cream10),
    )
}

@Composable
private fun InfoNote(text: String) {
    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Rounded.Info, null, tint = GlassTokens.Violet, modifier = Modifier.size(18.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

@Composable
private fun GlassSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val trackWidth = 46.dp
    val trackHeight = 26.dp
    val thumbSize = 20.dp
    val inset = 3.dp
    val thumbOffset by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (checked) trackWidth - thumbSize - inset else inset,
        animationSpec = spring(dampingRatio = 0.80f),
        label = "glassSwitchThumb",
    )
    Box(
        Modifier
            .size(width = trackWidth, height = trackHeight)
            .clip(CircleShape)
            // ON: cream track, indigo thumb. OFF: cream-14 track, 1.5dp cream-60 border and thumb.
            .background(if (checked) GlassTokens.Cream else GlassTokens.Cream14)
            .border(1.5.dp, if (checked) Color.Transparent else GlassTokens.Cream60, CircleShape)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = thumbOffset)
                .size(thumbSize)
                .clip(CircleShape)
                .background(if (checked) GlassTokens.Indigo else GlassTokens.Cream60),
        )
    }
}

@Composable
private fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(GlassTokens.Cream6)
            .padding(3.dp),
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    // Selected segment inverts to a cream fill with indigo text.
                    .background(if (active) GlassTokens.Cream else Color.Transparent)
                    .pressClickable { onSelect(value) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (active) GlassTokens.Indigo else GlassTokens.Cream65,
                )
            }
        }
    }
}

/** One labelled 0..100 liquid-glass slider: previews live while dragging, saves on release. */
@Composable
private fun LiquidSliderRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    valueLabel: String,
    value: Int,
    onPreview: (Int) -> Unit,
    onCommit: (Int) -> Unit,
) {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TintedIcon(icon)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(valueLabel, style = MaterialTheme.typography.labelMedium, color = GlassTokens.SilverMuted)
        }
        Slider(
            value = value.coerceIn(0, 100) / 100f,
            onValueChange = { onPreview((it.coerceIn(0f, 1f) * 100f).roundToInt()) },
            onValueChangeFinished = { onCommit(value) },
            colors = violetSliderColors(),
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/**
 * A real glass card over a striped backdrop, drawn by the same [auralisGlass] modifier as the rest
 * of the app, so the five sliders can be judged on one surface (like the reference demo).
 */
@Composable
private fun LiquidGlassPreview(modifier: Modifier = Modifier) {
    val backdrop = rememberLayerBackdrop()
    Box(modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(24.dp))) {
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .drawBehind {
                    drawRect(
                        Brush.linearGradient(
                            listOf(Color(0xFF140400), Color(0xFFB83A10), Color(0xFF2A0800)),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height),
                        ),
                    )
                    val step = 46f
                    var x = -size.height
                    while (x < size.width + size.height) {
                        drawLine(
                            Color(0xFFFF7A2F).copy(alpha = 0.55f),
                            Offset(x, size.height),
                            Offset(x + size.height * 0.6f, 0f),
                            strokeWidth = 16f,
                        )
                        x += step
                    }
                },
        )
        CompositionLocalProvider(LocalAppBackdrop provides backdrop) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(width = 220.dp, height = 120.dp)
                    .auralisGlass(RoundedCornerShape(28.dp), GlassRole.Panel),
            ) {
                Text(
                    "Liquid glass",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = GlassTokens.Silver,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
    }
}

@Composable
private fun SliderRow(
    icon: ImageVector,
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    steps: Int = 0,
) {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TintedIcon(icon)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(valueLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(valueLabel, style = MaterialTheme.typography.labelMedium, color = GlassTokens.SilverMuted)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = violetSliderColors(),
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun violetSliderColors() = SliderDefaults.colors(
    thumbColor = GlassTokens.Cream,
    activeTrackColor = GlassTokens.Cream,
    inactiveTrackColor = GlassTokens.Cream20,
)

@Composable
private fun DockGlassPreview(fillAlpha: Float, blurDp: Float, outlines: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(112.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(GlassTokens.Canvas),
    ) {
        // Blurred "artwork" behind the glass: its softness tracks the real effective radius.
        Box(
            Modifier
                .offset(x = 22.dp, y = 16.dp)
                .size(64.dp)
                .blur(blurDp.dp)
                .clip(CircleShape)
                .background(GlassTokens.Cream20),
        )
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .offset(x = (-18).dp, y = (-14).dp)
                .size(44.dp)
                .blur(blurDp.dp)
                .clip(CircleShape)
                .background(GlassTokens.Cream6),
        )
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
                .fillMaxWidth()
                .height(44.dp)
                .shadowSoft()
                .clip(CircleShape)
                .background(GlassTokens.Cream6)
                .then(if (outlines) Modifier.border(1.dp, GlassTokens.Cream14, CircleShape) else Modifier)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = GlassTokens.Cream, modifier = Modifier.size(16.dp))
            Text(
                "Live dock preview",
                style = MaterialTheme.typography.labelMedium,
                color = GlassTokens.Cream,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

private fun VisualPerformanceTier.displayName(): String = when (this) {
    VisualPerformanceTier.HIGH -> "High"
    VisualPerformanceTier.MEDIUM -> "Medium"
    VisualPerformanceTier.LOW -> "Low"
}

private fun Modifier.shadowSoft(): Modifier = this.then(
    Modifier.shadow(
        elevation = 10.dp,
        shape = CircleShape,
        clip = false,
        ambientColor = Color.Black.copy(alpha = 0.40f),
        spotColor = Color.Black.copy(alpha = 0.50f),
    ),
)

private fun updateSubtitle(checking: Boolean, status: String?, version: String?): String = when {
    checking -> "Checking..."
    version != null -> "Version $version is available"
    !status.isNullOrBlank() -> status
    else -> "Check GitHub for a newer release"
}
