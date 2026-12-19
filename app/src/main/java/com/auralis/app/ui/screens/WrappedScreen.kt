package com.auralis.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.app.data.db.PlayEventEntity
import com.auralis.app.domain.stats.WrappedStats
import com.auralis.app.ui.components.ArtworkImage
import com.auralis.app.ui.components.ScreenPadding
import com.auralis.app.ui.components.SectionTitle
import java.util.Calendar

@Composable
fun WrappedScreen(events: List<PlayEventEntity>, statsFor: (Int, Int?) -> WrappedStats, modifier: Modifier = Modifier) {
    val calendar = remember { Calendar.getInstance() }
    val years = remember(events) { events.map { e -> calendar.timeInMillis = e.playedAt; calendar.get(Calendar.YEAR) }.distinct().sortedDescending() }
    var year by rememberSaveable { mutableIntStateOf(years.firstOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)) }
    var month by rememberSaveable { mutableStateOf<Int?>(null) }
    if (years.isNotEmpty() && year !in years) year = years.first()
    val stats = remember(year, month, events) { statsFor(year, month) }
    LazyColumn(modifier.fillMaxSize(), contentPadding = ScreenPadding) {
        item {
            Text("AURALIS Wrapped", style = MaterialTheme.typography.headlineSmall)
            LazyRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(years.ifEmpty { listOf(year) }) { y -> FilterChip(selected = year == y, onClick = { year = y; month = null }, label = { Text(y.toString()) }, shape = CircleShape) }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { FilterChip(selected = month == null, onClick = { month = null }, label = { Text("Year") }, shape = CircleShape) }
                items((1..12).toList()) { m -> FilterChip(selected = month == m, onClick = { month = m }, label = { Text(monthName(m)) }, shape = CircleShape) }
            }
        }
        if (events.isEmpty()) {
            item { Text("No listening statistics yet. Play music and your recap will appear here.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp)) }
        } else {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatCard("Plays", stats.totalPlays.toString(), Modifier.weight(1f))
                    StatCard("Time", formatHours(stats.listenedMs), Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatCard("Tracks", stats.uniqueTracks.toString(), Modifier.weight(1f))
                    StatCard("Artists", stats.uniqueArtists.toString(), Modifier.weight(1f))
                }
            }
            item { SectionTitle("Top tracks") }
            items(stats.topTracks) { entry ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    ArtworkImage(entry.track, Modifier.size(46.dp))
                    Column(Modifier.weight(1f).padding(start = 10.dp)) { Text(entry.track.title, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(entry.track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
                    Text("${entry.plays}×", color = MaterialTheme.colorScheme.primary)
                }
            }
            item { SectionTitle("Top artists") }
            items(stats.topArtists) { artist -> Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Text(artist.name, Modifier.weight(1f)); Text("${artist.plays} plays", color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp)).padding(16.dp)) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun monthName(month: Int) = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec").getOrElse(month - 1) { "" }

private fun formatHours(ms: Long): String {
    val minutes = ms / 60_000
    return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
}
