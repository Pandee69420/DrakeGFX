package com.example.drakegfx

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.drakegfx.ui.theme.*

@Composable
internal fun FavoritesPage(
    heroes: List<Hero>, favorites: Map<String, Pairing>, model: LibraryModel
) {
    var preview by rememberSaveable { mutableStateOf<String?>(null) }
    val links by model.book.links.collectAsState()
    val ui by model.ui.collectAsState()
    val saved = heroes.mapNotNull { hero ->
        val pair = favorites[hero.slug] ?: return@mapNotNull null
        if (pair.from == "custom") {
            val skin = ui.skins.find { pair.key in it.pairings } ?: return@mapNotNull null
            return@mapNotNull Triple(hero, hero.custom(skin), Look(skin.id, skin.name, "Custom", hero.skins.first().image))
        }
        val source = hero.skins.find { it.id == pair.from } ?: return@mapNotNull null
        val target = hero.skins.find { it.id == pair.to } ?: return@mapNotNull null
        Triple(hero, model.selection(hero, source, target), target)
    }
    LazyVerticalGrid(GridCells.Adaptive(154.dp), Modifier.fillMaxSize().safeDrawingPadding(),
        contentPadding = PaddingValues(18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Favorites", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                DestinationPicker(model, showGameReminder = false)
                InjectAll(model, saved.map { it.second })
                Text(if (saved.isEmpty()) "Open a skin under Heroes and tap ☆ Favorite. You can save one choice per hero, even without a download."
                     else "One choice per hero. Tap a favorite to view its sources or remove it.", color = Muted)
            }
        }
        items(saved, key = { it.first.slug }) { (hero, item, target) ->
            val key = item.pair.key
            val source = hero.skins.find { it.id == item.pair.from }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GalleryTile(target.image, target.name, hero.name, true, links[key].orEmpty().size) {
                    preview = hero.slug
                }
                Text(source?.let { "From ${it.startingName}" } ?: "Custom", color = Muted, style = MaterialTheme.typography.bodySmall)
                SkinActions(model, item, item.saved(ui.skins), allowDelete = false)
            }
        }
    }
    saved.find { it.first.slug == preview }?.let { (hero, item, target) ->
        val source = hero.skins.find { it.id == item.pair.from }
        if (source != null) SkinPreview(hero, source, target, model) { preview = null }
        else AlertDialog(onDismissRequest = { preview = null }, title = { Text(hero.name) },
            text = { Text(target.name) },
            confirmButton = { TextButton({ model.choices.toggle(item.pair); preview = null }) { Text("Remove favorite") } },
            dismissButton = { TextButton({ preview = null }) { Text("Close") } })
    }
}

@Composable
internal fun SkinPreview(
    hero: Hero, from: Look, to: Look, model: LibraryModel,
    dismiss: () -> Unit
) {
    val pair = Pairing(hero.slug, from.id, to.id)
    val choices by model.choices.favorites.collectAsState()
    val current = choices[hero.slug]
    val selected = current == pair
    val links by model.book.links.collectAsState()
    val options = links[pair.key].orEmpty()
    val state by model.ui.collectAsState()
    val item = model.selection(hero, from, to)
    val saved = item.saved(state.skins)
    var browser by remember { mutableStateOf<Source?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    Dialog(dismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(14.dp).widthIn(max = 620.dp).fillMaxWidth().fillMaxHeight(.94f),
            shape = RoundedCornerShape(24.dp), color = Panel) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${hero.name}  /  ${to.label}", Modifier.weight(1f), color = Iris,
                        style = MaterialTheme.typography.titleSmall)
                    TextButton(dismiss) { Text("Close") }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(to.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("${from.startingName}  →  ${to.name}", color = Muted)
                    Artwork(to.image, Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(16.dp))
                        .background(Ink), ContentScale.Fit)
                    DestinationPicker(model)
                    SkinActions(model, item, saved)
                    Text("Download sources (${options.size})", fontWeight = FontWeight.Bold)
                    if (options.isNotEmpty()) Text("DrakeGFX checks ZIPs before saving. Use only trusted, authorized sources.",
                        color = Muted, style = MaterialTheme.typography.bodySmall)
                    options.forEach { option ->
                        Column(Modifier.fillMaxWidth().background(Ink, RoundedCornerShape(16.dp)).padding(14.dp)) {
                            Text(option.name, fontWeight = FontWeight.SemiBold)
                            Text(option.host, color = Muted, style = MaterialTheme.typography.bodySmall)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton({
                                    if (option.direct) model.download(item, option) else browser = option
                                }, enabled = !state.busy && saved == null) {
                                    Text(when {
                                        saved != null -> "Already downloaded"
                                        option.direct -> "Download ZIP"
                                        else -> "Open download page"
                                    })
                                }
                                if (option.custom) TextButton({ model.book.update(pair, option, true) }) {
                                    Text("Remove", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                    OutlinedButton({ adding = true }, Modifier.fillMaxWidth()) { Text("+ Add source") }
                    Spacer(Modifier.height(6.dp))
                }
                Button({
                    model.choices.toggle(pair)
                    if (selected) dismiss()
                }, Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text(when {
                        selected -> "★ Remove favorite"
                        current == null -> "☆ Favorite"
                        else -> "☆ Replace favorite for ${hero.name}"
                    })
                }
            }
        }
    }
    browser?.let { source ->
        DownloadBrowser(source, item.label, close = { browser = null }) { request ->
            browser = null
            model.download(item, source, request)
        }
    }
    if (adding) AddSource(model.book, pair) { adding = false }
}

@Composable
private fun AddSource(book: SourceBook, pair: Pairing, dismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var direct by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Add source") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Save a public HTTPS link for this pairing on this device. Only add files you have permission to use.")
            OutlinedTextField(name, { name = it.take(80) }, label = { Text("Source name") }, singleLine = true)
            OutlinedTextField(url, { url = it.trim() }, label = { Text("HTTPS link") }, singleLine = true)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(direct, { direct = it })
                Text("Direct ZIP download")
            }
            Text("Leave unchecked for a file sharing page.", color = Muted)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = {
        Button({
            try {
                book.update(pair, Source(name.trim(), url, direct = direct, custom = true), false)
                dismiss()
            } catch (e: Exception) {
                error = if (e.message == "Already listed") "Already listed" else "Enter a valid public HTTPS address."
            }
        }, enabled = name.isNotBlank() && url.isNotBlank()) { Text("Save") }
    }, dismissButton = { TextButton(dismiss) { Text("Cancel") } })
}
