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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.drakegfx.ui.theme.*

@Composable
internal fun StartingLabel(entry: SkinEntry) {
    Text(entry.startingLabel, color = Muted, style = MaterialTheme.typography.bodySmall,
        minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun FavoritesPage(
    heroes: List<Hero>, favorites: Map<String, Pairing>, model: LibraryModel
) {
    var preview by rememberSaveable { mutableStateOf<String?>(null) }
    val links by model.book.links.collectAsState()
    val ui by model.ui.collectAsState()
    val saved = heroes.mapNotNull { hero ->
        val pair = favorites[hero.slug] ?: return@mapNotNull null
        hero.entry(pair, ui.skins.find { pair.key in it.pairings })
    }
    LazyVerticalGrid(GridCells.Adaptive(154.dp), Modifier.fillMaxSize().safeDrawingPadding(),
        contentPadding = PaddingValues(18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Favorites", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold)
                    Text(if (saved.size == 1) "1 skin" else "${saved.size} skins", color = Lime)
                }
                DestinationStatus(model, showGameReminder = false)
                FavoriteActions(model, saved.map { it.selection() })
                if (saved.isEmpty()) Text("Choose a skin in Heroes and tap Favorite.", color = Muted)
            }
        }
        items(saved, key = { it.hero.slug }) { entry ->
            val item = entry.selection()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GalleryTile(entry.to.image, entry.to.name, entry.hero.name, true,
                    if (model.settings.showCounts) links[item.pair.key].orEmpty().size else 0) {
                    preview = entry.hero.slug
                }
                StartingLabel(entry)
                val skin = item.saved(ui.skins)
                if (skin != null) SkinActions(model, item, skin, allowDelete = false)
                else OutlinedButton({ preview = entry.hero.slug }, Modifier.fillMaxWidth(), enabled = !ui.busy) {
                    Text(if (links[item.pair.key].isNullOrEmpty()) "Add source" else "Download")
                }
            }
        }
    }
    saved.find { it.hero.slug == preview }?.let { entry ->
        SkinPreview(entry, model) { preview = null }
    }
}

@Composable
internal fun SkinPreview(entry: SkinEntry, model: LibraryModel, dismiss: () -> Unit) {
    val (hero, from, to) = entry
    val pair = entry.pair
    val choices by model.choices.favorites.collectAsState()
    val current = choices[hero.slug]
    val selected = current == pair
    val links by model.book.links.collectAsState()
    val options = links[pair.key].orEmpty()
    val state by model.ui.collectAsState()
    val item = entry.selection()
    val saved = item.saved(state.skins)
    var browser by remember { mutableStateOf<Source?>(null) }
    var showSources by rememberSaveable(pair.key) { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    Dialog(dismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(14.dp).widthIn(max = 620.dp).fillMaxWidth().fillMaxHeight(.94f),
            shape = RoundedCornerShape(24.dp), color = Panel) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${hero.name}  /  ${to.label}", Modifier.weight(1f), color = MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.titleSmall)
                    TextButton(dismiss) { Text("Close") }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(to.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    if (from != null) Text("${from.startingName}  →  ${to.name}", color = Muted)
                    Artwork(to.image, Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(16.dp))
                        .background(Ink), ContentScale.Fit)
                    DestinationStatus(model)
                    if (saved != null) {
                        SkinActions(model, item, saved, allowDelete = false)
                        if (from != null && !saved.applied) Text("Saved. Delete to switch sources.", color = Muted)
                        PackageDetails(saved) {
                            if (from != null) TextButton({ showSources = !showSources }) {
                                Text(if (showSources) "Hide sources" else "View sources")
                            }
                            DownloadControls(model, saved, item.label)
                        }
                    } else if (from != null) {
                        ImportZipButton(model, hero, pair)
                        if (options.isNotEmpty()) Text("Download sources", fontWeight = FontWeight.Bold)
                    }
                    if (from != null && (saved == null || showSources)) {
                        options.forEach { option ->
                            Column(Modifier.fillMaxWidth().background(Ink, RoundedCornerShape(16.dp)).padding(14.dp)) {
                                Text(option.name, fontWeight = FontWeight.SemiBold)
                                Text(option.host, color = Muted, style = MaterialTheme.typography.bodySmall)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (saved == null) TextButton({
                                        if (option.direct) model.download(item, option) else browser = option
                                    }, enabled = !state.busy) {
                                        Text(if (option.direct) "Download ZIP" else "Open download page")
                                    }
                                    if (option.custom) TextButton({ model.book.update(pair, option, true) }) {
                                        Text("Remove", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                        OutlinedButton({ adding = true }, Modifier.fillMaxWidth()) { Text("+ Add source") }
                    }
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
