package com.example.drakegfx

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.drakegfx.storage.LocalSkin
import com.example.drakegfx.ui.theme.*

internal fun LocalSkin.deletionNotice() = buildString {
    append("Delete the private copy of $name?")
    if (pairings.size > 1) append("\nThis removes the download for all ${pairings.size} entries sharing this ZIP.")
    if (pairings.any { ":custom:" in it }) append("\nAny custom favorites using this ZIP will also be removed.")
}

internal fun Hero.custom(skin: LocalSkin) =
    Selection(Pairing(slug, "custom", skin.id), "$name · ${skin.name}")

@Composable
internal fun CustomSkins(hero: Hero, model: LibraryModel) {
    val ui by model.ui.collectAsState()
    val favorites by model.choices.favorites.collectAsState()
    val picker = rememberLauncherForActivityResult(OpenDocument()) { it?.let { model.importZip(hero, it) } }
    Text("Custom ZIPs are saved under ${hero.name}. No starting skin is required.", color = Muted)
    Button({ picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
        enabled = !ui.busy) { Text("+ Import custom ZIP") }
    DestinationPicker(model)
    ui.skins.forEach { skin ->
        val item = hero.custom(skin)
        if (item.pair.key in skin.pairings) {
            HorizontalDivider(color = Panel)
            Text(skin.name, fontWeight = FontWeight.Bold)
            SkinActions(model, item, skin)
            TextButton({ model.choices.toggle(item.pair) }) {
                Text(when (favorites[hero.slug]) {
                    item.pair -> "★ Remove favorite"
                    null -> "☆ Favorite"
                    else -> "☆ Replace favorite for ${hero.name}"
                })
            }
        }
    }
    val unassigned = ui.skins.filter { it.pairings.isEmpty() }
    if (unassigned.isNotEmpty()) {
        Text("Previously imported", color = Iris)
        unassigned.forEach { skin ->
            Text(skin.name)
            OutlinedButton({ model.assign(hero, skin.id) }, enabled = !ui.busy) {
                Text("Assign to ${hero.name}")
            }
        }
    }
}

@Composable
internal fun DestinationPicker(model: LibraryModel, showGameReminder: Boolean = true) {
    val ui by model.ui.collectAsState()
    val status by model.connection.status.collectAsState()
    var settings by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Destination  •  ${ui.target?.label ?: "Sandbox"}", color = Iris, modifier = Modifier.weight(1f))
        TextButton({ settings = true }, enabled = !ui.busy) { Text("Change") }
    }
    when {
        ui.recovery -> Text("Open Library to recover the interrupted operation.", color = MaterialTheme.colorScheme.error)
        ui.target == null -> Text("Sandbox only. Game files stay unchanged.", color = Muted)
        ui.target !in status.games || !status.granted ->
            Text("Tap Change to check the installation and Shizuku access.", color = Muted)
        showGameReminder -> Text("Close the game first. Inject only permitted changes.", color = Muted)
    }
    if (settings) AlertDialog(onDismissRequest = { settings = false },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { DestinationCard(ui, status, model::select) }
                item { ServiceCard(status, model.connection) }
            }
        }, confirmButton = { TextButton({ settings = false }) { Text("Done") } })
}

@Composable
private fun ready(model: LibraryModel): Boolean {
    val ui by model.ui.collectAsState()
    val status by model.connection.status.collectAsState()
    return !ui.busy && !ui.recovery && (ui.target == null || (ui.target in status.games && status.granted))
}

@Composable
internal fun InjectAll(model: LibraryModel, items: List<Selection>) {
    val ui by model.ui.collectAsState()
    Button({ model.inject(items) }, Modifier.fillMaxWidth(), enabled = ready(model) && items.isNotEmpty()) {
        Text("Inject all (${items.downloadedCount(ui.skins)})  •  ${ui.target?.label ?: "Sandbox"}")
    }
    Text("Uses saved ZIPs first. Missing direct downloads run automatically. Browser-only skins need a download first.",
        style = MaterialTheme.typography.bodySmall, color = Muted)
}

@Composable
internal fun SkinActions(model: LibraryModel, item: Selection, saved: LocalSkin?, allowDelete: Boolean = true) {
    val ui by model.ui.collectAsState()
    var deleting by rememberSaveable(item.pair.key) { mutableStateOf(false) }
    val applied = saved?.applied == true
    val available = saved != null || item.options.any { it.direct }
    if (available) {
        Button({
            if (saved != null && applied) model.restore(saved.id, true)
            else model.inject(listOf(item))
        }, Modifier.fillMaxWidth(), enabled = ready(model)) {
            Text(when {
                applied -> "Restore"
                saved == null -> "Download & inject"
                else -> "Inject"
            })
        }
    } else Text(if (item.options.isEmpty()) "No sources yet" else "Download first", color = Muted)
    if (saved != null && allowDelete) {
        if (item.pair.from != "custom") {
            Text("Already downloaded • ${saved.name}\nDelete the saved ZIP to use another source.", color = Muted)
        }
        if (applied) Text("Restore before deleting.", color = Muted)
        else TextButton({ deleting = true }, enabled = !ui.busy) { Text("Delete ZIP", color = MaterialTheme.colorScheme.error) }
        if (deleting) AlertDialog(onDismissRequest = { deleting = false },
            title = { Text("Delete saved ZIP?") },
            text = { Text(saved.deletionNotice()) },
            dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } },
            confirmButton = { TextButton({ deleting = false; model.remove(saved.id, true) }) { Text("Delete") } })
    }
}

@Composable
internal fun OperationFeedback(ui: LibraryState, model: LibraryModel) {
    val review = ui.review
    val dismiss = model::dismissFeedback
    AlertDialog(onDismissRequest = dismiss,
        title = {
            Text(when {
                ui.busy -> "${ui.operation}…"
                review != null -> "File conflicts"
                ui.failed -> "${ui.operation} stopped"
                else -> "${ui.operation} report"
            })
        },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (ui.busy) {
                    item {
                        val fraction = ui.progress
                        if (fraction != null) LinearProgressIndicator({ fraction }, Modifier.fillMaxWidth())
                        else LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(ui.path)
                    }
                } else if (review != null) {
                    item { Text("Earlier skins keep shared files. Skipping these paths may affect visuals or sounds. No changes have been applied yet.", color = MaterialTheme.colorScheme.error) }
                    review.warnings.forEach { step ->
                        item { Text(step.label, color = Lime) }
                        items(step.conflicts) { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                    items(review.notes) { Text(it) }
                } else {
                    items(ui.report) { Text(it) }
                }
            }
        },
        dismissButton = { if (review != null) TextButton(dismiss) { Text("Cancel") } },
        confirmButton = {
            if (!ui.busy) {
                if (review != null) TextButton(model::acceptReview) { Text("Skip conflicts and inject") }
                else TextButton(dismiss) { Text("Done") }
            }
        })
}
