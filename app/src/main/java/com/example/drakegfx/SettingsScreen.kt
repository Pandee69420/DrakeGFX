package com.example.drakegfx

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.example.drakegfx.storage.Game
import com.example.drakegfx.storage.localMode
import com.example.drakegfx.ui.theme.*

internal class AppSettings(private val prefs: SharedPreferences) {
    var showCounts by mutableStateOf(prefs.getBoolean("showCounts", true))
        private set

    var autoSkip by mutableStateOf(prefs.getBoolean("autoSkip", true))
        private set

    fun skipConflicts(enabled: Boolean) {
        prefs.edit { putBoolean("autoSkip", enabled) }
        autoSkip = enabled
    }

    fun showSourceCounts(enabled: Boolean) {
        prefs.edit { putBoolean("showCounts", enabled) }
        showCounts = enabled
    }
}

@Composable
internal fun SettingsScreen(model: LibraryModel, onHelp: () -> Unit) {
    val ui by model.ui.collectAsState()
    val status by model.connection.status.collectAsState()
    LaunchedEffect(model) { model.connection.refresh() }
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        LazyVerticalGrid(GridCells.Adaptive(340.dp), Modifier.widthIn(max = 1040.dp).fillMaxSize(),
            contentPadding = PaddingValues(18.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Settings", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = onHelp) { Text("Help") }
                }
            }
            item { DestinationCard(ui, status, model::select) }
            item { ServiceCard(status, model.connection) }
            item(span = { GridItemSpan(maxLineSpan) }) { PreferencesCard(model.settings) }
            if (!ui.busy && ui.report.isNotEmpty() && ui.operation != "Delete") {
                item(span = { GridItemSpan(maxLineSpan) }) { LastActivity(ui) }
            }
        }
    }
}

@Composable
private fun LastActivity(ui: LibraryState) {
    var open by remember { mutableStateOf(false) }
    TextButton({ open = true }) { Text("View last action details", color = Muted) }
    if (open) AlertDialog(onDismissRequest = { open = false },
        title = { Text("${ui.operation} details") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(ui.report) { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton({ open = false }) { Text("Done") } })
}

@Composable
internal fun PreferencesCard(settings: AppSettings) {
    PanelCard {
        Text("Preferences", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        SettingSwitch("Show source counts", "Display the number of download sources on skin cards.",
            settings.showCounts, settings::showSourceCounts)
        HorizontalDivider(color = Muted.copy(alpha = .18f))
        SettingSwitch("Always skip files with conflicts",
            "Keep files from the first skin. Turn off to review all overlaps before injecting.",
            settings.autoSkip, settings::skipConflicts)
    }
}

@Composable
private fun SettingSwitch(title: String, details: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(value, role = Role.Switch, onValueChange = change)
        .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(details, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Switch(checked = value, onCheckedChange = null)
    }
}

@Composable
internal fun DestinationCard(ui: LibraryState, status: Connection, select: (Game?) -> Unit) {
    PanelCard {
        Text("Destination", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            localMode?.let { mode ->
                FilterChip(ui.target == null, { select(null) }, { Text(mode.label) }, enabled = !ui.busy)
            }
            Game.entries.forEach { game ->
                FilterChip(ui.target == game, { select(game) }, { Text(game.label) },
                    enabled = !ui.busy && game in status.games)
            }
        }
        if (localMode == null && ui.target == null) {
            Text(if (status.games.isEmpty()) "Install MLBB, then tap Refresh."
                else "Select the edition you play.", color = Muted)
        }
        Game.entries.forEach { game ->
            Text("${game.label}  •  ${status.games[game] ?: "Not detected"}", color = Muted,
                style = MaterialTheme.typography.bodySmall)
        }
        ui.target?.let { Text(it.destination, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
internal fun ServiceCard(status: Connection, connection: ShizukuConnection) {
    PanelCard {
        Text("Shizuku", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Text(status.service, color = MaterialTheme.colorScheme.secondary)
        Text("Permission • ${status.permission}", color = Muted)
        Text("Shizuku is only needed to change game files.",
            color = Muted, style = MaterialTheme.typography.bodySmall)
        FlowRow {
            if (status.requestable) OutlinedButton(connection::request) { Text("Request access") }
            TextButton(connection::refresh) { Text("Refresh") }
        }
    }
}
