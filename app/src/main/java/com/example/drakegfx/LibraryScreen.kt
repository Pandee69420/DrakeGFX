package com.example.drakegfx

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.drakegfx.storage.LocalSkin
import com.example.drakegfx.storage.Game
import com.example.drakegfx.storage.localMode
import com.example.drakegfx.ui.theme.*

@Composable
internal fun LibraryScreen(model: LibraryModel, heroes: List<Hero>) {
    val ui by model.ui.collectAsState()
    val favorites by model.choices.favorites.collectAsState()
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var openPair by rememberSaveable { mutableStateOf<String?>(null) }
    val applied = ui.skins.count { it.applied }
    LazyVerticalGrid(GridCells.Adaptive(148.dp), Modifier.fillMaxSize().safeDrawingPadding(),
        contentPadding = PaddingValues(18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) { Brand(ui.target) }
        item(span = { GridItemSpan(maxLineSpan) }) { Summary(ui) }
        if (ui.recovery) item(span = { GridItemSpan(maxLineSpan) }) {
            PanelCard {
                Text("Interrupted operation", color = MaterialTheme.colorScheme.error)
                Text("Reconnect Shizuku in Settings and recover the previous files before continuing.")
                GameAction(model, "Recover", Modifier.fillMaxWidth(), recovery = true, title = "Recover previous files?", action = model::recover)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Saved skins", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (applied > 0) {
                    GameAction(model, "Restore all ($applied)", Modifier.widthIn(min = 132.dp),
                        restore = true, title = "Restore all applied skins?") { model.restore(null) }
                }
            }
        }
        if (ui.skins.isEmpty() && !ui.busy) item(span = { GridItemSpan(maxLineSpan) }) {
            PanelCard { Text("Download from a hero page or open Custom to add a ZIP.", color = Muted) }
        }
        items(ui.skins, key = { it.id }) { skin ->
            val entries = remember(skin, heroes) { skin.entries(heroes) }
            val favorite = entries.find { favorites[it.hero.slug] == it.pair }
            val entry = favorite ?: entries.firstOrNull()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GalleryTile(entry?.to?.image, entry?.to?.name ?: skin.name.removeSuffix(".zip"),
                    entry?.hero?.name ?: "Unassigned", favorite != null) {
                    openPair = null
                    openId = skin.id
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (skin.applied) "Applied" else "Saved",
                        color = if (skin.applied) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium)
                    Text(skin.bytes.mib(), color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                if (entry != null) {
                    StartingLabel(entry)
                    SkinActions(model, entry.selection(), skin, allowDelete = false)
                } else {
                    Text("Assign in Heroes → Custom", color = Muted, style = MaterialTheme.typography.bodySmall,
                        minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (skin.applied) GameAction(model, "Restore", Modifier.fillMaxWidth(), restore = true) {
                        model.restore(setOf(skin.id))
                    }
                }
            }
        }
    }
    ui.skins.find { it.id == openId }?.let { skin ->
        val entries = skin.entries(heroes)
        val entry = entries.singleOrNull() ?: entries.find { it.pair.key == openPair }
        val close = { openId = null }
        when {
            entry != null -> SkinPreview(entry, model, close)
            entries.isEmpty() -> AlertDialog(onDismissRequest = close, title = { Text("Unassigned skin") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text("Open a hero’s Custom section to assign this ZIP before favoriting it.")
                        PackageDetails(skin) { DownloadControls(model, skin, skin.name) }
                    }
                }, confirmButton = { TextButton(close) { Text("Close") } })
            else -> AlertDialog(onDismissRequest = close, title = { Text("Choose a pairing") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        entries.forEach { option ->
                            TextButton({ openPair = option.pair.key }) { Text(option.selection().label) }
                        }
                    }
                }, confirmButton = { TextButton(close) { Text("Close") } })
        }
    }
}

@Composable
internal fun Brand(target: Game?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.drake_mark), contentDescription = null, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(8.dp))
        Text("Drake", fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Text("GFX", color = Lime, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Spacer(Modifier.weight(1f))
        val accent = MaterialTheme.colorScheme.secondary
        val label = target?.label ?: localMode?.label ?: "No edition"
        Text(label.uppercase(), Modifier.background(accent.copy(alpha = .12f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp), color = accent, fontWeight = FontWeight.Bold,
            fontSize = 11.sp, letterSpacing = 1.sp)
    }
}

@Composable
internal fun PanelCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = Panel) {
        Column(Modifier.fillMaxWidth().animateContentSize().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

private fun Long.mib() = "%.1f MiB".format(this / 1048576.0)

@Composable
private fun Summary(ui: LibraryState) {
    BoxWithConstraints(Modifier.fillMaxWidth().background(
        Brush.linearGradient(listOf(MaterialTheme.colorScheme.secondaryContainer, Panel)), RoundedCornerShape(20.dp)
    ).padding(16.dp)) {
        val title = @Composable {
            Column {
                Text("Skin library", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(ui.target?.let { "Managing skins for ${it.label}." }
                    ?: localMode?.let { "${it.label} changes stay inside DrakeGFX." }
                    ?: "Choose a game edition in Settings to manage applied skins.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        val stats = @Composable {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Metric("Saved", ui.skins.size.toString())
                Metric("Applied", ui.skins.count { it.applied }.toString())
                Metric("Storage", ui.skins.sumOf { it.bytes }.mib())
            }
        }
        if (maxWidth >= 620.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { title() }
                Box(Modifier.weight(1f)) { stats() }
            }
        } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { title(); stats() }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Column {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(label, color = Muted, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
internal fun PackageDetails(skin: LocalSkin, actions: @Composable () -> Unit = {}) {
    var expanded by rememberSaveable(skin.id) { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton({ expanded = !expanded }) { Text(if (expanded) "Hide details" else "Details") }
        actions()
    }
    if (expanded) {
        Text(skin.name, style = MaterialTheme.typography.bodySmall)
        Text("${skin.bytes.mib()} · ${skin.count} files · ${skin.id.take(8)}", color = Muted)
        if (skin.skipped > 0) Text("Skipped ${skin.skipped} conflicting files", color = Muted)
        if (skin.pairings.size > 1) Text("Shared by ${skin.pairings.size} entries", color = Muted)
    }
}
