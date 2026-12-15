package com.example.drakegfx

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
internal fun LibraryScreen(model: LibraryModel) {
    val ui by model.ui.collectAsState()
    val status by model.connection.status.collectAsState()
    val picker = rememberLauncherForActivityResult(OpenDocument()) { it?.let(model::importZip) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    var seeding by rememberSaveable { mutableStateOf<String?>(null) }
    var report by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    val target = ui.target
    val ready = !ui.busy && (target == null || (target in status.games && status.granted))
    fun request(title: String, action: () -> Unit) {
        if (target == null) action() else confirm = title to action
    }
    val destination = @Composable {
        DestinationCard(ui, status, model::select)
        if (ui.recovery) {
            PanelCard {
                Text("Interrupted operation", color = MaterialTheme.colorScheme.error)
                Text("Reconnect Shizuku and recover the previous files before continuing.")
                Button({ request("Recover previous files", model::recover) }, enabled = ready) {
                    Text("Recover")
                }
            }
        }
    }
    val scroll = rememberLazyListState()
    LaunchedEffect(ui.busy) {
        if (ui.busy || ui.report.isNotEmpty()) scroll.scrollToItem(0)
    }

    val importZip = {
        picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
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
                        item { Summary(ui, importZip) }
                        item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { destination() } }
                        item { ServiceCard(status, model.connection) }
                    }
                }
                LazyColumn(
                    Modifier.weight(1.15f), state = scroll,
                    contentPadding = PaddingValues(vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!wide) {
                        item { Brand(target) }
                        item { Summary(ui, importZip) }
                    }
                    if (ui.busy || ui.report.isNotEmpty()) {
                        item { OperationCard(ui) { report = true } }
                    }
                    if (!wide) item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { destination() } }
                    if (!wide && target != null) item { ServiceCard(status, model.connection) }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Saved packages", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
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
                                Text("Import a skin ZIP to verify its files and keep a copy for offline use.", color = Muted)
                            }
                        }
                    }
                    items(ui.skins, key = { it.id }) { skin ->
                        SkinCard(skin, target, !ui.busy, ready && !ui.recovery,
                            action = {
                                if (skin.applied) request("Restore ${skin.name}") { model.restore(skin.id) }
                                else request("Apply ${skin.name}") { model.apply(skin.id) }
                            },
                            seed = { seeding = skin.id },
                            remove = { removing = skin.id }
                        )
                    }
                    if (!wide && target == null) item { ServiceCard(status, model.connection) }
                }
            }
        }
    }
    ui.conflict?.let { conflict ->
        val remaining = conflict.total - conflict.paths.size
        val name = ui.skins.find { it.id == conflict.id }?.name ?: "This skin"
        AlertDialog(
            onDismissRequest = model::cancelConflict,
            title = { Text("File conflicts", color = MaterialTheme.colorScheme.error) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Text("$name • ${target?.label ?: "Sandbox"}", fontWeight = FontWeight.Bold) }
                    item {
                        Text(if (remaining == 0) "All files conflict. Nothing can be applied."
                            else "${conflict.paths.size} of ${conflict.total} files conflict with applied skins. Skipping them keeps the existing files. Some visuals or sounds may be missing or incorrect.")
                    }
                    items(conflict.paths) { Text(it, style = MaterialTheme.typography.bodySmall) }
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
                    item { Text(target.destination) }
                    item { Text("Close the game first. Continue only with authorized cosmetic changes. Restore before updating the game or uninstalling DrakeGFX.") }
                }
            },
            dismissButton = { TextButton({ confirm = null }) { Text("Cancel") } },
            confirmButton = {
                TextButton({ confirm = null; action() }, enabled = ready) { Text("Confirm") }
            }
        )
    }
    seeding?.let { id ->
        AlertDialog(
            onDismissRequest = { seeding = null },
            title = { Text("Create a test original?") },
            text = {
                Text("Create a small file at the first asset path in the sandbox. Existing files are protected. Then use Test apply and Restore to check the backup in each report.")
            },
            dismissButton = { TextButton({ seeding = null }) { Text("Cancel") } },
            confirmButton = { TextButton({ seeding = null; model.seed(id) }) { Text("Create") } }
        )
    }
    ui.skins.firstOrNull { it.id == removing }?.let { skin ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove saved ZIP?") },
            text = { Text("Only the private copy of ${skin.name} will be deleted.") },
            dismissButton = { TextButton({ removing = null }) { Text("Cancel") } },
            confirmButton = { TextButton({ removing = null; model.remove(skin.id) }) { Text("Delete") } }
        )
    }
    if (report && ui.report.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { report = false },
            title = { Text("${ui.operation} report") },
            text = {
                LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(ui.report) { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = { TextButton({ report = false }) { Text("Done") } }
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
private fun PanelCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = Panel) {
        Column(Modifier.fillMaxWidth().animateContentSize().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

private fun Long.mib() = "%.1f MiB".format(this / 1048576.0)

@Composable
private fun Summary(ui: LibraryState, onImport: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(
            Brush.linearGradient(listOf(Color(0xFF302F4C), Color(0xFF1C2332))), RoundedCornerShape(24.dp)
        ).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Skin library", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(if (ui.target == null) "Changes stay in a private test folder. Your game files are untouched."
            else "Apply and restore affect the ${ui.target.label} installation. Imported ZIPs are shared.",
            color = Color(0xFFD2D5E5))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Metric("Saved", ui.skins.size.toString())
            Metric("Applied", ui.skins.count { it.applied }.toString())
            Metric("ZIP storage", ui.skins.sumOf { it.bytes }.mib())
        }
        Button(onImport, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !ui.busy,
            shape = RoundedCornerShape(14.dp)) {
            Text("+   Import ZIP", fontWeight = FontWeight.Bold)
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

@Composable
private fun SkinCard(
    skin: LocalSkin, target: Game?, enabled: Boolean, canApply: Boolean,
    action: () -> Unit, seed: () -> Unit, remove: () -> Unit
) {
    PanelCard {
        Text(if (skin.applied) "APPLIED • ${target?.label?.uppercase() ?: "SANDBOX"}" else "SAVED", color = if (skin.applied) Lime else Iris,
            style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp)
        Text(skin.name, fontWeight = FontWeight.SemiBold)
        if (skin.skipped > 0) {
            Text("${skin.count - skin.skipped} applied • ${skin.skipped} conflicts skipped",
                color = MaterialTheme.colorScheme.error)
        }
        Text("${skin.count} files   •   ${skin.bytes.mib()}   •   ${skin.id.take(8)}",
            style = MaterialTheme.typography.bodySmall, color = Muted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(action, enabled = canApply, colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = Iris.copy(alpha = .16f), contentColor = Iris
            )) {
                Text(if (skin.applied) "Restore" else if (target == null) "Test apply" else "Apply")
            }
            Spacer(Modifier.weight(1f))
            if (!skin.applied) TextButton(remove, enabled = enabled) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        }
        if (!skin.applied && target == null) TextButton(seed, enabled = enabled) { Text("Set up backup test") }
    }
}

@Composable
private fun OperationCard(ui: LibraryState, details: () -> Unit) {
    PanelCard {
        if (ui.busy) {
            Text("${ui.operation}…")
            val fraction = ui.progress
            if (fraction == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
            if (ui.path.isNotEmpty()) Text(ui.path, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Muted)
        } else {
            val skipped = ui.report.count { it.startsWith("Skipped conflict  ") }
            val result = when {
                ui.failed -> "stopped"
                skipped > 0 -> "complete • ${ui.report.size - skipped} applied, $skipped skipped"
                else -> "complete"
            }
            Text("${ui.operation} $result", fontWeight = FontWeight.SemiBold,
                color = if (ui.failed) MaterialTheme.colorScheme.error else Lime)
            if (ui.failed || ui.report.size == 1) Text(ui.report.first(), color = Muted)
            if (ui.report.size > 1) TextButton(details) { Text("View report (${ui.report.size})") }
        }
    }
}

@Composable
internal fun DestinationCard(ui: LibraryState, status: Connection, select: (Game?) -> Unit) {
    PanelCard {
        Text("Destination", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(ui.target == null, { select(null) }, { Text("Sandbox") }, enabled = !ui.busy)
            Game.entries.forEach { game ->
                FilterChip(ui.target == game, { select(game) }, { Text(game.label) },
                    enabled = !ui.busy && game in status.games)
            }
        }
        Game.entries.forEach { game ->
            Text("${game.label}  •  ${status.games[game] ?: "Not detected"}", color = Muted,
                style = MaterialTheme.typography.bodySmall)
        }
        ui.target?.let { Text(it.destination, color = Iris, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun ServiceCard(status: Connection, connection: ShizukuConnection) {
    PanelCard {
        Text("Shizuku", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Text(status.service, color = Iris)
        Text("Permission • ${status.permission}", color = Muted)
        Text("Required for game folders. Sandbox tests work offline without access.",
            color = Muted, style = MaterialTheme.typography.bodySmall)
        Row {
            if (status.requestable) OutlinedButton(connection::request) { Text("Request access") }
            TextButton(connection::refresh) { Text("Refresh") }
        }
    }
}
