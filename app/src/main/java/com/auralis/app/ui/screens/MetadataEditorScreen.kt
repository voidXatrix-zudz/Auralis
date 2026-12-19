package com.auralis.app.ui.screens

import android.app.Activity
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.auralis.app.data.metadata.TagData
import com.auralis.app.domain.model.Track
import kotlinx.coroutines.launch

@Composable
fun MetadataEditorScreen(
    track: Track,
    readTags: suspend (Track) -> Result<TagData>,
    writeTags: suspend (Track, TagData) -> Result<Unit>,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    remote: Boolean = false,
    metadataCandidates: List<com.auralis.app.data.metadata.MetadataCandidate> = emptyList(),
    metadataLoading: Boolean = false,
    onFetchMetadata: (Track) -> Unit = {},
    onClearCandidates: () -> Unit = {},
    onSaveRemoteMetadata: (Track, com.auralis.app.data.metadata.MetadataCandidate) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tag by remember(track.id) { mutableStateOf<TagData?>(null) }
    var loading by remember(track.id) { mutableStateOf(true) }
    var error by remember(track.id) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var album by remember { mutableStateOf("") }
    var albumArtist by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var trackNo by remember { mutableStateOf("") }
    var discNo by remember { mutableStateOf("") }
    var composer by remember { mutableStateOf("") }
    var artwork by remember { mutableStateOf<ByteArray?>(null) }
    var removeArtwork by remember { mutableStateOf(false) }
    var pendingWrite by remember { mutableStateOf<TagData?>(null) }

    fun applyLoaded(loaded: TagData) {
        title = loaded.title; artist = loaded.artist; album = loaded.album; albumArtist = loaded.albumArtist
        genre = loaded.genre; year = loaded.year?.toString().orEmpty(); trackNo = loaded.trackNumber?.toString().orEmpty()
        discNo = loaded.discNumber?.toString().orEmpty(); composer = loaded.composer; artwork = loaded.artwork; removeArtwork = false
    }
    suspend fun doSave(value: TagData) {
        saving = true; error = null
        writeTags(track, value).onSuccess { onSaved() }.onFailure { error = it.localizedMessage ?: "Could not save tags"; saving = false }
    }

    val artworkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
                .onSuccess { bytes -> if (bytes != null && bytes.size <= 12 * 1024 * 1024) { artwork = bytes; removeArtwork = false } else error = "Artwork must be smaller than 12 MB" }
                .onFailure { error = it.localizedMessage }
        }
    }
    val writeRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val pending = pendingWrite; pendingWrite = null
        if (result.resultCode == Activity.RESULT_OK && pending != null) scope.launch { doSave(pending) }
        else { saving = false; error = "Write permission was not granted" }
    }
    fun save() {
        val base = tag ?: return
        val value = base.copy(title = title, artist = artist, album = album, albumArtist = albumArtist, genre = genre,
            year = year.toIntOrNull(), trackNumber = trackNo.toIntOrNull(), discNumber = discNo.toIntOrNull(),
            composer = composer, artwork = artwork, removeArtwork = removeArtwork)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && track.uri.startsWith("content://media/")) {
            runCatching { MediaStore.createWriteRequest(context.contentResolver, listOf(Uri.parse(track.uri))) }
                .onSuccess { sender -> pendingWrite = value; saving = true; writeRequest.launch(IntentSenderRequest.Builder(sender.intentSender).build()) }
                .onFailure { error = it.localizedMessage }
        } else scope.launch { doSave(value) }
    }

    LaunchedEffect(track.id) {
        loading = true
        if (remote) {
            tag = TagData()
            loading = false
        } else {
            readTags(track).onSuccess { applyLoaded(it); tag = it; loading = false }
                .onFailure { error = it.localizedMessage ?: "Could not read tags"; loading = false }
        }
    }

    fun applyCandidate(candidate: com.auralis.app.data.metadata.MetadataCandidate) {
        if (candidate.title.isNotBlank()) title = candidate.title
        if (candidate.artists.isNotBlank()) artist = candidate.artists
        if (candidate.album.isNotBlank()) album = candidate.album
        if (candidate.albumArtist.isNotBlank()) albumArtist = candidate.albumArtist
        if (candidate.genre.isNotBlank()) genre = candidate.genre
        candidate.year?.let { year = it.toString() }
        candidate.trackNumber?.let { trackNo = it.toString() }
        // Download the cover into the editor so Save embeds it (local) — off the main thread.
        val cover = candidate.coverUrl
        if (!cover.isNullOrBlank()) scope.launch {
            val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { java.net.URL(cover).openStream().use { it.readBytes() } }.getOrNull()
            }
            if (bytes != null && bytes.size <= 12 * 1024 * 1024) { artwork = bytes; removeArtwork = false }
        }
    }

    if (loading) Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    else if (tag == null) Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(error ?: "Tags are unavailable for this file.", color = MaterialTheme.colorScheme.error) }
    else Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Edit tags", style = MaterialTheme.typography.headlineSmall)
        Text(track.displayName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        // "Fetch metadata": candidates from MusicBrainz/Deezer/iTunes (Last.fm adds genre).
        OutlinedButton(onClick = { onFetchMetadata(track) }, enabled = !metadataLoading, modifier = Modifier.fillMaxWidth()) {
            if (metadataLoading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Icon(Icons.Rounded.CloudDownload, null)
            Text(if (metadataCandidates.isEmpty()) "Fetch metadata" else "Search again", Modifier.padding(start = 8.dp))
        }
        if (metadataCandidates.isNotEmpty()) {
            Text("Tap a match to fill the fields" + if (remote) ", then Save." else ".", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            metadataCandidates.forEach { candidate ->
                MetadataCandidateRow(candidate) {
                    if (remote) { onSaveRemoteMetadata(track, candidate); onSaved() }
                    else applyCandidate(candidate)
                }
            }
            TextButton(onClick = onClearCandidates) { Text("Hide matches") }
        }

        if (remote) {
            Text(
                "YouTube songs keep an in-app metadata override (used in the player and notification); the stream is never modified.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (metadataCandidates.isEmpty()) {
                Text("Fetch metadata to pick a match, or close this screen.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(24.dp))
            return@Column
        }

        val preview = remember(artwork) { artwork?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() } }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(88.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                if (preview != null) Image(preview.asImageBitmap(), contentDescription = "Embedded artwork", modifier = Modifier.fillMaxSize())
                else Icon(Icons.Rounded.Album, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { artworkPicker.launch(arrayOf("image/*")) }) { Text(if (preview == null) "Add artwork" else "Replace artwork") }
                if (preview != null) TextButton(onClick = { artwork = null; removeArtwork = true }) { Text("Remove artwork") }
            }
        }
        OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(artist, { artist = it }, label = { Text("Artist") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(album, { album = it }, label = { Text("Album") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(albumArtist, { albumArtist = it }, label = { Text("Album artist") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(genre, { genre = it }, label = { Text("Genre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(year, { year = it.filter(Char::isDigit).take(4) }, label = { Text("Year") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(trackNo, { trackNo = it.filter(Char::isDigit).take(4) }, label = { Text("Track") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(discNo, { discNo = it.filter(Char::isDigit).take(2) }, label = { Text("Disc") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(composer, { composer = it }, label = { Text("Composer") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Button(onClick = ::save, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
            if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Save tags")
        }
        Text("The original file is backed up in app cache and restored if the write fails. Rescan afterwards to refresh the library.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MetadataCandidateRow(
    candidate: com.auralis.app.data.metadata.MetadataCandidate,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                if (!candidate.coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = candidate.coverUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    )
                } else {
                    Icon(Icons.Rounded.Album, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(candidate.title.ifBlank { "Unknown title" }, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val subtitle = listOfNotNull(
                    candidate.artists.takeIf { it.isNotBlank() },
                    candidate.album.takeIf { it.isNotBlank() },
                    candidate.year?.toString(),
                ).joinToString(" · ")
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(candidate.source + if (candidate.genre.isNotBlank()) " · ${candidate.genre}" else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
