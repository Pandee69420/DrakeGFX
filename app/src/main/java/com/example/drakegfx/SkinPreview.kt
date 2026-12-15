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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.drakegfx.ui.theme.*

@Composable
internal fun FavoritesPage(
    heroes: List<Hero>, favorites: Map<String, Pairing>, model: LibraryModel, library: () -> Unit
) {
    var preview by rememberSaveable { mutableStateOf<String?>(null) }
    val links by model.book.links.collectAsState()
    val saved = heroes.mapNotNull { hero ->
        val pair = favorites[hero.slug] ?: return@mapNotNull null
        val source = hero.skins.find { it.id == pair.from } ?: return@mapNotNull null
        val target = hero.skins.find { it.id == pair.to } ?: return@mapNotNull null
        Triple(hero, source, target)
    }
    LazyVerticalGrid(GridCells.Adaptive(154.dp), Modifier.fillMaxSize().safeDrawingPadding(),
        contentPadding = PaddingValues(18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Favorites", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text(if (saved.isEmpty()) "Open a skin under Heroes and tap ☆ Favorite. You can save one choice per hero, even without a download."
                     else "One choice per hero. Tap a favorite to view its sources or remove it.", color = Muted)
            }
        }
        items(saved, key = { it.first.slug }) { (hero, source, target) ->
            val key = Pairing(hero.slug, source.id, target.id).key
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GalleryTile(target.image, target.name, hero.name, true, links[key].orEmpty().size) {
                    preview = hero.slug
                }
                Text("From ${source.name}", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    saved.find { it.first.slug == preview }?.let { (hero, source, target) ->
        SkinPreview(hero, source, target, model, library) { preview = null }
    }
}

@Composable
internal fun SkinPreview(
    hero: Hero, from: Look, to: Look, model: LibraryModel,
    library: () -> Unit, dismiss: () -> Unit
) {
    val pair = Pairing(hero.slug, from.id, to.id)
    val choices by model.choices.favorites.collectAsState()
    val current = choices[hero.slug]
    val selected = current == pair
    val links by model.book.links.collectAsState()
    val options = links[pair.key].orEmpty()
    val state by model.ui.collectAsState()
    val browser = LocalUriHandler.current
    var adding by rememberSaveable { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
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
                    Text("${from.name}  →  ${to.name}", color = Muted)
                    Artwork(to.image, Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(16.dp))
                        .background(Ink), ContentScale.Fit)
                    Text("Download sources (${options.size})", fontWeight = FontWeight.Bold)
                    if (options.isEmpty()) Text("No sources listed for this pairing yet.", color = Muted)
                    else Text("Community links may be outdated. ZIP downloads are checked before saving. Browser links open an external site.", color = Muted,
                        style = MaterialTheme.typography.bodySmall)
                    message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    options.forEach { option ->
                        val id = remember(option, state.skins) { model.savedId(option) }
                        val stored = id != null && state.skins.any { it.id == id }
                        Column(Modifier.fillMaxWidth().background(Ink, RoundedCornerShape(16.dp)).padding(14.dp)) {
                            Text(option.name, fontWeight = FontWeight.SemiBold)
                            Text(option.host, color = Muted, style = MaterialTheme.typography.bodySmall)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton({
                                    when {
                                        !option.direct -> runCatching { browser.openUri(option.url) }
                                            .onFailure { message = "Unable to open this site." }
                                        else -> {
                                            if (!stored) model.download("${hero.name} · ${from.name} → ${to.name}", option)
                                            dismiss()
                                            library()
                                        }
                                    }
                                }, enabled = !state.busy || !option.direct) {
                                    Text(when {
                                        stored -> "Saved • Library"
                                        option.direct -> "Download ZIP"
                                        else -> "Open in browser ↗"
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
