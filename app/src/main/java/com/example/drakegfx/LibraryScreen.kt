package com.example.drakegfx

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.drakegfx.storage.LocalSkin
import com.example.drakegfx.storage.Game
import com.example.drakegfx.ui.theme.*

@Composable
internal fun LibraryScreen(model: LibraryModel, heroes: List<Hero>) {
    val ui by model.ui.collectAsState()
    val status by model.connection.status.collectAsState()
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    val target = ui.target
    val ready = !ui.busy && (target == null || (target in status.games && status.granted))
    fun request(title: String, action: () -> Unit) {
        if (target == null) action() else confirm = title to action
    }
    val recovery = @Composable {
        PanelCard {
            Text("Interrupted operation", color = MaterialTheme.colorScheme.error)
            Text("Reconnect Shizuku in Settings and recover the previous files before continuing.")
            Button({ request("Recover previous files", model::recover) }, enabled = ready) {
                Text("Recover")
            }
        }
    }
    Surface(color = Ink, modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            val wide = maxWidth >= 760.dp
            Row(
                Modifier.widthIn(max = 1200.dp).fillMaxSize().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                if (wide) {
                    LazyColumn(
                        Modifier.weight(0.85f),
                        contentPadding = PaddingValues(vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item { Brand(target) }
                        item { Summary(ui) }
                        if (ui.recovery) item { recovery() }
                    }
                }
                LazyColumn(
                    Modifier.weight(1.15f),
                    contentPadding = PaddingValues(vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!wide) {
                        item { Brand(target) }
                        item { Summary(ui) }
                    }
                    if (!wide && ui.recovery) item { recovery() }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Saved skins", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            if (ui.skins.any { it.applied }) {
                                TextButton({ request("Restore all") { model.restore(null) } },
                                    enabled = ready && !ui.recovery) { Text("Restore all") }
                            }
                        }
                    }
                    if (ui.skins.isEmpty()) {
                        item {
                            PanelCard {
                                Text("Your library is empty", fontWeight = FontWeight.SemiBold)
                                Text("Download from a hero page or open Custom to add a ZIP.", color = Muted)
                            }
                        }
                    }
                    items(ui.skins, key = { it.id }) { skin ->
                        SkinCard(skin, heroes, target, !ui.busy, ready && !ui.recovery,
                            action = { name ->
                                if (skin.applied) request("Restore $name?") { model.restore(skin.id) }
                                else request("Apply $name?") { model.apply(skin.id) }
                            },
                            remove = { removing = skin.id }
                        )
                    }
                }
            }
        }
    }
    ui.conflict?.let { conflict ->
        val remaining = conflict.total - conflict.paths.size
        var details by remember(conflict) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = model::cancelConflict,
            title = { Text("File conflicts", color = MaterialTheme.colorScheme.error) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Text(if (remaining == 0) "All files conflict. Nothing can be applied."
                            else "${conflict.paths.size} of ${conflict.total} files conflict with applied skins. Skipping them keeps the existing files. Some visuals or sounds may be missing or incorrect.")
                    }
                    item { TextButton({ details = !details }) { Text(if (details) "Hide files" else "Show files") } }
                    if (details) items(conflict.paths) { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            },
            dismissButton = { TextButton(model::cancelConflict) { Text("Cancel") } },
            confirmButton = {
                if (remaining > 0) TextButton({ model.apply(conflict.id, conflict.paths) }, enabled = ready) {
                    Text("Skip conflicts and apply $remaining files")
                }
            }
        )
    }
    if (target != null) confirm?.let { (title, action) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Text("${target.label} • ${status.games[target] ?: "Unavailable"}") }
                    item { Text("Close the game first. Continue only with authorized cosmetic changes. Restore before updating the game or uninstalling DrakeGFX.") }
                }
            },
            dismissButton = { TextButton({ confirm = null }) { Text("Cancel") } },
            confirmButton = {
                TextButton({ confirm = null; action() }, enabled = ready) { Text("Confirm") }
            }
        )
    }
    ui.skins.firstOrNull { it.id == removing }?.let { skin ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Delete download?") },
            text = { Text(skin.deletionNotice(skin.look(heroes)?.name ?: skin.name.removeSuffix(".zip"))) },
            dismissButton = { TextButton({ removing = null }) { Text("Cancel") } },
            confirmButton = { TextButton({ removing = null; model.remove(skin.id) }) { Text("Delete") } }
        )
    }

}

@Composable
internal fun Brand(target: Game?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(32.dp)) {
            val w = size.width
            drawPath(Path().apply {
                moveTo(0.12f*w, 0.09f*w)
                lineTo(0.77f*w, 0.09f*w)
                lineTo(w, 0.44f*w)
                lineTo(0.57f*w, 0.91f*w)
                lineTo(0f, 0.91f*w)
                lineTo(0.22f*w, 0.43f*w)
                lineTo(0.49f*w, 0.43f*w)
                lineTo(0.38f*w, 0.68f*w)
                lineTo(0.49f*w, 0.68f*w)
                lineTo(0.72f*w, 0.43f*w)
                lineTo(0.64f*w, 0.31f*w)
                lineTo(0.26f*w, 0.31f*w)
                close()
            }, Lime)
        }
        Spacer(Modifier.width(8.dp))
        Text("Drake", fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Text("GFX", color = Lime, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Spacer(Modifier.weight(1f))
        Text(target?.label?.uppercase() ?: "SANDBOX", Modifier.background(Iris.copy(alpha = .12f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp), color = Iris, fontWeight = FontWeight.Bold,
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
    Column(
        Modifier.fillMaxWidth().background(
            Brush.linearGradient(listOf(Color(0xFF302F4C), Color(0xFF1C2332))), RoundedCornerShape(24.dp)
        ).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Skin library", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(if (ui.target == null) "Sandbox is on. Changes stay inside DrakeGFX."
            else "Managing skins for ${ui.target.label}.",
            color = Color(0xFFD2D5E5))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Metric("Saved", ui.skins.size.toString())
            Metric("Applied", ui.skins.count { it.applied }.toString())
            Metric("Storage", ui.skins.sumOf { it.bytes }.mib())
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Column {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(label, color = Muted, style = MaterialTheme.typography.labelMedium)
    }
}

private fun LocalSkin.look(heroes: List<Hero>): Look? {
    val keys = pairings.firstOrNull()?.split(':') ?: return null
    return heroes.find { it.slug == keys.first() }?.skins?.find { it.id == keys.getOrNull(2) }
}

@Composable
private fun SkinCard(
    skin: LocalSkin, heroes: List<Hero>, target: Game?, enabled: Boolean, canApply: Boolean,
    action: (String) -> Unit, remove: () -> Unit
) {
    val pairing = skin.pairings.firstOrNull()?.split(':')
    val hero = heroes.find { it.slug == pairing?.firstOrNull() }
    val look = skin.look(heroes)
    val name = look?.name ?: skin.name.removeSuffix(".zip")
    val from = hero?.skins?.find { it.id == pairing?.getOrNull(1) }
    var expanded by rememberSaveable(skin.id) { mutableStateOf(false) }
    PanelCard {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            val image = look?.image ?: hero?.skins?.firstOrNull()?.image
            if (image != null) {
                Surface(Modifier.size(68.dp, 90.dp), shape = RoundedCornerShape(12.dp)) {
                    Artwork(image, Modifier.fillMaxSize())
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(if (skin.applied) "Applied · ${target?.label ?: "Sandbox"}" else "Saved",
                    color = if (skin.applied) Lime else Iris, style = MaterialTheme.typography.labelMedium)
                Text(name, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (hero != null) Text("${hero.name} · ${from?.let { "From ${it.startingName}" } ?: "Custom"}",
                    style = MaterialTheme.typography.bodySmall, color = Muted)
                Text(skin.bytes.mib(), color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (skin.pairings.isEmpty()) Text("Choose a hero and open Custom to assign this skin.", color = Muted)
        if (skin.skipped > 0) Text("Skipped ${skin.skipped} shared files", color = Iris)
        if (expanded) {
            Text(skin.name, style = MaterialTheme.typography.bodySmall)
            Text("${skin.count} files · ${skin.id.take(8)}", color = Muted)
            if (skin.pairings.size > 1) Text("Shared by ${skin.pairings.size} entries", color = Muted)
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (skin.applied || skin.pairings.isNotEmpty()) {
                FilledTonalButton({ action(name) }, enabled = canApply, colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = Iris.copy(alpha = .16f), contentColor = Iris
                )) { Text(if (skin.applied) "Restore" else "Inject") }
            }
            TextButton({ expanded = !expanded }) { Text(if (expanded) "Less" else "Details") }
            if (!skin.applied) TextButton(remove, enabled = enabled) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
