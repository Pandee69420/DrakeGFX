package com.example.drakegfx

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.drakegfx.ui.theme.*
import kotlinx.coroutines.delay

private val roles = listOf("All", "Assassin", "Fighter", "Mage", "Marksman", "Tank", "Support")
private val fade = Brush.verticalGradient(listOf(Color.Transparent, Ink.copy(alpha = .35f), Ink))
private val round = RoundedCornerShape(18.dp)

@Composable
internal fun DrakeApp(model: LibraryModel, help: HelpState = model.help) {
    val roster by model.heroes.collectAsState()
    var opening by rememberSaveable { mutableStateOf(true) }
    if (opening) LaunchedEffect(Unit) {
        delay(900)
        opening = false
    }
    val heroes = roster
    if (opening || heroes == null) {
        OpeningScreen()
        return
    }
    var tab by rememberSaveable { mutableStateOf("Heroes") }
    val favorites by model.choices.favorites.collectAsState()
    val links by model.book.links.collectAsState()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var role by rememberSaveable { mutableStateOf("All") }
    val ui by model.ui.collectAsState()
    val grid = rememberLazyGridState()
    var showHelp by rememberSaveable { mutableStateOf(false) }
    if (help.needsWelcome || showHelp) {
        HelpScreen(welcome = help.needsWelcome) {
            if (help.needsWelcome) help.finishWelcome()
            showHelp = false
        }
        return
    }
    val hero = heroes.find { it.slug == selected }
    BackHandler(tab != "Heroes" || hero != null) {
        if (tab != "Heroes") tab = "Heroes" else selected = null
    }
    Surface(Modifier.fillMaxSize(), color = Ink) {
        Column {
            Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))) {
                when {
                    tab == "Library" -> LibraryScreen(model, heroes)
                    tab == "Settings" -> SettingsScreen(model, onHelp = { showHelp = true })
                    tab == "Favorites" -> FavoritesPage(heroes, favorites, model)
                    hero != null -> key(hero.slug) {
                        HeroPage(hero, model, links, favorites[hero.slug]) { selected = null }
                    }
                    else -> {
                        val list = remember(heroes, query, role) {
                            heroes.filter {
                                (role == "All" || role in it.roles) &&
                                    it.name.contains(query.trim(), ignoreCase = true)
                            }
                        }
                        LaunchedEffect(query, role) { if (grid.firstVisibleItemIndex >= list.size) grid.scrollToItem(0) }
                        LazyVerticalGrid(
                            GridCells.Adaptive(108.dp), state = grid,
                            modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                            contentPadding = PaddingValues(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item(span = { GridItemSpan(maxLineSpan) }) { Brand(ui.target) }
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Heroes", style = MaterialTheme.typography.headlineLarge,
                                            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                        Text(if (list.size == 1) "1 hero" else "${list.size} heroes", color = Lime)
                                    }
                                    OutlinedTextField(query, { query = it; grid.requestScrollToItem(0) },
                                        Modifier.fillMaxWidth(), singleLine = true, shape = round,
                                        placeholder = { Text("Search heroes") },
                                        trailingIcon = { if (query.isNotEmpty()) TextButton({ query = "" }) { Text("Clear") } })
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        roles.forEach { label ->
                                            Choice(label, role == label) { role = label; grid.requestScrollToItem(0) }
                                        }
                                    }
                                }
                            }
                            if (list.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                                Text("No matching heroes. Try another name or role.", color = Muted)
                            }
                            items(list, key = { it.slug }) { h ->
                                GalleryTile(h.skins.first().image, h.name, h.roles.joinToString(" / "),
                                    favorite = h.slug in favorites) { selected = h.slug }
                            }
                            item(span = { GridItemSpan(maxLineSpan) }) { Credits() }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().background(Panel).navigationBarsPadding().padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Heroes", "Favorites", "Library", "Settings").forEach { label ->
                    val active = tab == label
                    TextButton({
                        tab = label
                        if (active && label == "Heroes") selected = null
                    }, Modifier.weight(1f), shape = round, contentPadding = PaddingValues(2.dp),
                        colors = ButtonDefaults.textButtonColors(
                        containerColor = if (active) Lime.copy(alpha = .12f) else Color.Transparent,
                        contentColor = if (active) Lime else Muted
                    )) { Text(label, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium) }
                }
            }
        }
    }
    if (ui.feedback) OperationFeedback(ui, model)
}

@Composable
internal fun OpeningScreen() {
    Surface(Modifier.fillMaxSize(), color = Ink) {
        Column(Modifier.safeDrawingPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Image(painterResource(R.drawable.drake_mark), contentDescription = null, modifier = Modifier.size(88.dp))
            Spacer(Modifier.height(16.dp))
            Text(buildAnnotatedString {
                append("Drake")
                withStyle(SpanStyle(color = Lime)) { append("GFX") }
            }, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("Skin Manager for MLBB", color = Muted, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, action: () -> Unit) {
    FilterChip(selected, action, { Text(label) }, shape = round,
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Lime, selectedLabelColor = Ink))
}

@Composable
internal fun GalleryTile(file: String?, name: String, tag: String, favorite: Boolean = false,
                         count: Int = 0, click: () -> Unit) {
    Box(Modifier.fillMaxWidth().aspectRatio(.68f).clip(round).background(Panel).clickable(onClick = click)) {
        if (file != null) Artwork(file, Modifier.matchParentSize())
        else Text("ZIP", Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
        if (favorite || count > 0) {
            Text(listOfNotNull(if (favorite) "★" else null, if (count > 0) "↓ $count" else null).joinToString("  "),
                Modifier.align(Alignment.TopEnd).padding(7.dp).background(Ink.copy(alpha = .87f), round)
                    .padding(horizontal = 10.dp, vertical = 4.dp), color = Lime,
                style = MaterialTheme.typography.labelMedium)
        }
        Column(Modifier.fillMaxWidth().align(Alignment.BottomStart).background(fade)
            .padding(start = 9.dp, end = 7.dp, top = 34.dp, bottom = 10.dp)) {
            Text(name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(tag, color = Lime, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun HeroPage(hero: Hero, model: LibraryModel, links: Sources, favorite: Pairing?,
                     back: () -> Unit) {
    var custom by rememberSaveable { mutableStateOf(false) }
    var sourceId by rememberSaveable { mutableStateOf(hero.skins.first().id) }
    val source = hero.skins.first { it.id == sourceId }
    var picking by rememberSaveable { mutableStateOf(false) }
    var preview by rememberSaveable { mutableStateOf<String?>(null) }
    val target = hero.skins.find { it.id == preview }
    val base = hero.skins.first()
    val grid = rememberLazyGridState()
    BackHandler(picking) { picking = false }
    LazyVerticalGrid(GridCells.Adaptive(134.dp), state = grid,
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(16.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.fillMaxWidth().heightIn(min = 230.dp).clip(round).background(Panel)) {
                Artwork(hero.banner, Modifier.matchParentSize())
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                    listOf(Ink.copy(alpha = .95f), Ink.copy(alpha = .25f)))))
                Column(Modifier.padding(16.dp)) {
                    FilledTonalButton(back) { Text("‹  Heroes") }
                    Spacer(Modifier.height(48.dp))
                    Text(hero.roles.joinToString("   /   ").uppercase(), color = Lime, fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge)
                    Text(hero.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineLarge)
                    Text(hero.title, color = Color.White)
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(hero.lanes, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
                Text(hero.profile, color = Muted)
                HorizontalDivider(color = Panel, modifier = Modifier.padding(vertical = 6.dp))
                Text("Skins", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice("Default to skin", !custom && !picking && source == base) { custom = false; sourceId = base.id; picking = false }
                    Choice("Skin to skin", !custom && (picking || source != base)) { custom = false; picking = true }
                    Choice("Custom", custom) { picking = false; custom = true }
                }
                if (custom) CustomSkins(hero, model)
                else if (picking) Text("Choose your starting skin", color = Lime)
                else {
                    Text("Starting skin  •  ${source.startingName}", color = MaterialTheme.colorScheme.secondary)
                    Text("Choose a skin to see sources or save a favorite." +
                        if (model.settings.showCounts) " ↓ shows the source count." else "", color = Muted)
                }
            }
        }
        if (!custom) items(hero.skins.filter { it != base && (picking || it != source) }, key = { it.id }) { skin ->
            val pair = Pairing(hero.slug, source.id, skin.id)
            GalleryTile(skin.image, skin.name, skin.label, !picking && favorite == pair,
                if (picking || !model.settings.showCounts) 0 else links[pair.key].orEmpty().size) {
                if (picking) {
                    sourceId = skin.id
                    picking = false
                    grid.requestScrollToItem(1)
                } else preview = skin.id
            }
        }
        if (!custom && !picking && hero.skins.size == 2 && source != base) {
            item(span = { GridItemSpan(maxLineSpan) }) { Text("No other alternate skins listed.") }
        }
    }
    if (target != null) {
        SkinPreview(SkinEntry(hero, source, target), model) { preview = null }
    }
}

@Composable
private fun Credits() {
    val uri = LocalUriHandler.current
    Column {
        Text("Catalogue adapted from MLBBDex, Mobile Legends Wiki, MLBB announcements and MLBB Pulse. Artwork © Moonton and respective owners. Independent fan project.",
            color = Muted, style = MaterialTheme.typography.bodySmall)
        FlowRow {
            TextButton({ uri.openUri("https://github.com/achedon12/mlbb") }) { Text("MLBBDex") }
            TextButton({ uri.openUri("https://mlbbpulse.ru/en/events") }) { Text("MLBB Pulse") }
            TextButton({ uri.openUri("https://mobilelegends.fandom.com") }) { Text("Wiki") }
            TextButton({ uri.openUri("https://creativecommons.org/licenses/by-sa/3.0/") }) { Text("CC BY-SA") }
        }
    }
}
