package com.example.drakegfx

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.drakegfx.storage.LocalSkin
import com.example.drakegfx.ui.theme.*

internal fun LocalSkin.deletionNotice(title: String) = buildString {
    append("Remove $title from this device?")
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
    DestinationStatus(model)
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
internal fun DestinationStatus(model: LibraryModel, showGameReminder: Boolean = true) {
    val ui by model.ui.collectAsState()
    val status by model.connection.status.collectAsState()
    Text("Destination  ·  ${ui.target?.label ?: "Sandbox"}", color = Iris)
    when {
        ui.recovery -> Text("Open Library to recover the interrupted operation.", color = MaterialTheme.colorScheme.error)
        ui.target == null -> Text("Sandbox leaves your game unchanged.", color = Muted)
        ui.target !in status.games || !status.granted ->
            Text("Check the installation and Shizuku access in Settings.", color = Muted)
        showGameReminder -> Text("Close the game first. Inject only permitted changes.", color = Muted)
    }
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
    val batch = if (model.settings.autoDownload) items else items.filter { it.saved(ui.skins) != null }
    Button({ model.inject(batch) }, Modifier.fillMaxWidth(), enabled = ready(model) && batch.isNotEmpty()) {
        Text("Inject all (${items.downloadedCount(ui.skins)})  •  ${ui.target?.label ?: "Sandbox"}")
    }
    if (!model.settings.autoDownload) Text("Downloaded favorites only", color = Muted)
}

@Composable
internal fun SkinActions(model: LibraryModel, item: Selection, saved: LocalSkin?, allowDelete: Boolean = true) {
    val ui by model.ui.collectAsState()
    var deleting by rememberSaveable(item.pair.key) { mutableStateOf(false) }
    val applied = saved?.applied == true
    val available = saved != null || item.options.any { it.direct }
    if (available) {
        Button({
            if (saved != null && applied) model.restore(saved.id)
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
            Text("Downloaded. Delete to switch sources.", color = Muted)
        }
        if (applied) Text("Restore before deleting.", color = Muted)
        else TextButton({ deleting = true }, enabled = !ui.busy) { Text("Delete download", color = MaterialTheme.colorScheme.error) }
        if (deleting) AlertDialog(onDismissRequest = { deleting = false },
            title = { Text("Delete download?") },
            text = { Text(saved.deletionNotice(item.label)) },
            dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } },
            confirmButton = { TextButton({ deleting = false; model.remove(saved.id) }) { Text("Delete") } })
    }
}
