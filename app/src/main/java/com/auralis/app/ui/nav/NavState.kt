package com.auralis.app.ui.nav

enum class Tab { HOME, EXPLORE, SEARCH, LIBRARY, EQUALIZER, SETTINGS }

/** Screens pushed on top of the tab content. More are added as their stages land. */
sealed interface Destination {
    data object Settings : Destination
    data object SettingsPlayback : Destination
    data object SettingsMetadataLyrics : Destination
    data object SettingsDownloads : Destination
    data object SettingsYouTubeMusic : Destination
    data object SettingsAppearance : Destination
    data object SettingsPerformance : Destination
    data object SettingsStorage : Destination
    data object SettingsSources : Destination
    data object SettingsAbout : Destination
    data object About : Destination
    data object Equalizer : Destination
    data object Wrapped : Destination
    data object Backup : Destination
    data object History : Destination
    data class MetadataEditor(val trackId: String) : Destination
    data class AudioAnalysis(val trackId: String) : Destination
    data class PlaylistDetail(val playlistId: Long) : Destination
    /** A YouTube Music playlist/album detail page (browse id, no local playlist row). */
    data class YouTubePlaylist(
        val id: String,
        val title: String,
        val coverUrl: String? = null,
        val owner: String = "",
    ) : Destination
    data class SpotifyImport(val importId: Long) : Destination
    data object Logs : Destination
    /** Explore mood page: the streaming songs for one mood id. */
    data class ExploreMood(val moodId: String) : Destination
}

/** Tab plus a back stack, same model as the web reference. Pure so it can be unit tested. */
data class NavState(
    val tab: Tab = Tab.HOME,
    val stack: List<Destination> = emptyList(),
) {
    val top: Destination? get() = stack.lastOrNull()

    /** Selecting a tab clears the stack. */
    fun selectTab(tab: Tab): NavState = NavState(tab = tab, stack = emptyList())

    /** Pushing the destination already on top is ignored, so double taps don't stack duplicates. */
    fun push(destination: Destination): NavState =
        if (top == destination) this else copy(stack = stack + destination)

    fun pop(): NavState = if (stack.isEmpty()) this else copy(stack = stack.dropLast(1))
}

/**
 * True for the Settings hub and every Settings sub-page. Each of these draws its own title row with
 * a back chevron (see `SettingsPage` / `SettingsHubScreen`), so the shared app `TopBar` must be
 * suppressed for them — otherwise a second back arrow is stacked above the page.
 */
val Destination.isSettingsDestination: Boolean
    get() = when (this) {
        Destination.Settings,
        Destination.SettingsPlayback,
        Destination.SettingsMetadataLyrics,
        Destination.SettingsDownloads,
        Destination.SettingsYouTubeMusic,
        Destination.SettingsAppearance,
        Destination.SettingsPerformance,
        Destination.SettingsStorage,
        Destination.SettingsSources,
        Destination.SettingsAbout,
        -> true
        else -> false
    }
