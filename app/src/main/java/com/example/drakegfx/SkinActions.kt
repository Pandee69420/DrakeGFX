package com.example.drakegfx

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.drakegfx.storage.LocalSkin
import com.example.drakegfx.storage.canModify
import com.example.drakegfx.storage.localMode
import com.example.drakegfx.ui.theme.*

internal fun LocalSkin.deletionNotice(title: String) = buildString {
    append("Remove $title from this device?")
    if (pairings.size > 1) append("\nThis removes the download for all ${pairings.size} entries sharing this ZIP.")
    if (pairings.any { ":custom:" in it }) append("\nAny custom favorites using this ZIP will also be removed.")
}

internal fun Hero.custom(skin: LocalSkin) =
    Selection(Pairing(slug, "custom", skin.id), "$name · ${skin.name}")

@Composable
internal fun ImportZipButton(model: LibraryModel, hero: Hero, pair: Pairing? = null) {
    val ui by model.ui.collectAsState()
    val picker = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) model.importZip(hero, uri, pair)
    }
    Button({ picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
        modifier = if (pair == null) Modifier else Modifier.fillMaxWidth(), enabled = !ui.busy) {
        Text(if (pair == null) "+ Import custom ZIP" else "Import ZIP from device")
    }
}

@Composable
internal fun CustomSkins(hero: Hero, model: LibraryModel) {
    val ui by model.ui.collectAsState()
    Text("Custom ZIPs are saved under ${hero.name}. No starting skin is required.", color = Muted)
    ImportZipButton(model, hero)
    DestinationStatus(model)
    ui.skins.forEach { skin ->
        val item = hero.custom(skin)
        if (item.pair.key in skin.pairings) {
            HorizontalDivider(color = Panel)
            Text(skin.name, fontWeight = FontWeight.Bold)
            SkinActions(model, item, skin)
            FavoriteAction(model, hero, item.pair)
        }
    }
    val unassigned = ui.skins.filter { it.pairings.isEmpty() }
    if (unassigned.isNotEmpty()) {
        Text("Previously imported", color = MaterialTheme.colorScheme.secondary)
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
    Text("Destination  ·  ${ui.target?.label ?: localMode?.label ?: "None selected"}", color = MaterialTheme.colorScheme.secondary)
    when {
        ui.recovery -> Text("Open Library to recover the interrupted operation.", color = MaterialTheme.colorScheme.error)
        ui.target == null -> Text(when {
            localMode != null -> "${localMode.label} leaves your game unchanged."
            status.games.isEmpty() -> "Install MLBB to inject skins. You can still save downloads."
            else -> "Select your game edition in Settings to inject skins."
        }, color = Muted)
        ui.target !in status.games || !status.granted ->
            Text("Check the installation and Shizuku access in Settings.", color = Muted)
        showGameReminder -> Text("Close the game first. Inject only permitted changes.", color = Muted)
    }
}

@Composable
internal fun GameAction(
    model: LibraryModel, label: String, modifier: Modifier = Modifier,
    enabled: Boolean = true, restore: Boolean = false, recovery: Boolean = false,
    title: String = label, explanation: String? = null, action: () -> Unit
) {
    val ui by model.ui.collectAsState()
    val status by model.connection.status.collectAsState()
    val target = ui.target
    val ready = enabled && !ui.busy && ui.recovery == recovery &&
        canModify(target, status.games.keys, status.granted)
    var confirming by remember(target, title, explanation) { mutableStateOf(false) }
    val click = { if (target == null) action() else confirming = true }
    val scheme = MaterialTheme.colorScheme
    Button(
        click, modifier, enabled = ready,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        colors = if (restore) ButtonDefaults.buttonColors(
            containerColor = Graphite,
            contentColor = OnGraphite,
            disabledContainerColor = scheme.onSurface.copy(alpha = .065f),
            disabledContentColor = scheme.onSurface.copy(alpha = .42f)
        ) else ButtonDefaults.buttonColors(
            disabledContainerColor = scheme.primary.copy(alpha = .16f),
            disabledContentColor = scheme.primary.copy(alpha = .72f)
        )
    ) {
        Text(label, textAlign = TextAlign.Center)
    }
    if (confirming && target != null) {
        AlertDialog(onDismissRequest = { confirming = false }, title = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Text("${target.label} • ${status.games[target] ?: "Unavailable"}\n\nClose the game first. " +
                    (explanation ?: "Continue only with authorized cosmetic changes. Restore before updating the game or uninstalling DrakeGFX."))
            },
            dismissButton = { TextButton({ confirming = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton({ confirming = false; action() }, enabled = ready,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = if (restore) scheme.secondary else scheme.primary
                    )) { Text("Confirm") }
            })
    }
}

@Composable
internal fun FavoriteAction(model: LibraryModel, hero: Hero, pair: Pairing, onRemove: (() -> Unit)? = null) {
    val ui by model.ui.collectAsState()
    val favorites by model.choices.favorites.collectAsState()
    val current = favorites[hero.slug]
    val applied = pair.appliedFavoriteToReplace(current, ui.skins)
    val modifier = if (onRemove == null) Modifier else Modifier.fillMaxWidth().padding(top = 8.dp)
    if (applied != null) {
        val shared = if (applied.pairings.size > 1) " This also restores all entries sharing the ZIP." else ""
        GameAction(model, "☆ Restore & replace favorite", modifier, title = "Replace favorite for ${hero.name}?",
            explanation = "DrakeGFX will restore ${applied.name} before replacing your favorite. The ZIP stays in your Library.$shared") {
            model.toggleFavorite(pair, applied.id)
        }
        return
    }
    val label = when (current) {
        pair -> "★ Remove favorite"
        null -> "☆ Favorite"
        else -> "☆ Replace favorite for ${hero.name}"
    }
    val click = {
        model.toggleFavorite(pair)
        if (current == pair) onRemove?.invoke()
    }
    if (onRemove == null) TextButton(click, enabled = !ui.busy) { Text(label) }
    else Button(click, modifier, enabled = !ui.busy) { Text(label) }
}

@Composable
internal fun FavoriteActions(model: LibraryModel, items: List<Selection>) {
    val ui by model.ui.collectAsState()
    val batch = items.downloaded(ui.skins)
    val applied = items.appliedIds(ui.skins)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GameAction(model, "Inject all (${batch.size})", Modifier.weight(1f),
            enabled = batch.isNotEmpty(), title = "Inject favorites?") { model.inject(batch) }
        GameAction(model, "Restore all (${applied.size})", Modifier.weight(1f),
            enabled = applied.isNotEmpty(), restore = true, title = "Restore applied favorites (${applied.size})?") {
            model.restore(applied)
        }
    }
}

@Composable
internal fun SkinActions(model: LibraryModel, item: Selection, saved: LocalSkin, allowDelete: Boolean = true) {
    val label = if (saved.applied) "Restore" else "Inject"
    GameAction(model, label, Modifier.fillMaxWidth(), restore = saved.applied, title = "$label ${item.label}?") {
        if (saved.applied) model.restore(setOf(saved.id))
        else model.inject(listOf(item))
    }
    if (allowDelete) {
        DownloadControls(model, saved, item.label)
    }
}

@Composable
internal fun DownloadControls(model: LibraryModel, saved: LocalSkin, title: String) {
    val ui by model.ui.collectAsState()
    var deleting by rememberSaveable(saved.id) { mutableStateOf(false) }
    if (saved.applied) Text("Restore before deleting.", color = Muted)
    else TextButton({ deleting = true }, enabled = !ui.busy) {
        Text("Delete download", color = MaterialTheme.colorScheme.error)
    }
    if (deleting) AlertDialog(onDismissRequest = { deleting = false },
        title = { Text("Delete download?") },
        text = { Text(saved.deletionNotice(title)) },
        dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } },
        confirmButton = { TextButton({ deleting = false; model.remove(saved.id) }) { Text("Delete") } })
}
