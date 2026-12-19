package com.auralis.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.auralis.app.ui.glass.GlassMaterialAlertDialog

@Composable
fun BackupScreen(onExport: (Uri) -> Unit, onRestore: (Uri) -> Unit, modifier: Modifier = Modifier) {
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let(onExport) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { pendingRestore = it } }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Backup & restore", style = MaterialTheme.typography.headlineSmall)
        Text("Versioned JSON backup of settings, playlists, favorites, history, lyrics and listening events. Music files are never copied.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = { create.launch("AURALIS-backup-${System.currentTimeMillis()}.json") }, modifier = Modifier.fillMaxWidth(), shape = CircleShape) { Icon(Icons.Rounded.Save, null); Text("Create backup", Modifier.padding(start = 8.dp)) }
        OutlinedButton(onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth(), shape = CircleShape) { Icon(Icons.Rounded.Restore, null); Text("Restore backup", Modifier.padding(start = 8.dp)) }
        Text("Restore merges data and skips references to tracks that are not on this device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    pendingRestore?.let { uri -> GlassMaterialAlertDialog(
        onDismissRequest = { pendingRestore = null },
        title = { Text("Restore this backup?") },
        text = { Text("Playlists, favorites, history, lyrics and settings will be merged with the current data.") },
        confirmButton = { TextButton(onClick = { onRestore(uri); pendingRestore = null }) { Text("Restore") } },
        dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Cancel") } },
    ) }
}
