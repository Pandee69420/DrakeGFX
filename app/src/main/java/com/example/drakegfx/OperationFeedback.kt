package com.example.drakegfx

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.drakegfx.storage.ProgressUpdate
import com.example.drakegfx.storage.Stage
import com.example.drakegfx.ui.theme.Muted
import kotlinx.coroutines.delay
import java.util.Locale

internal fun LibraryState.successMessage(): String = when (operation) {
    "Delete" -> "Download deleted"
    "Restore" -> when {
        report.none { it.startsWith("Restored  ") || it.startsWith("Removed  ") } ->
            "Applied status cleared. No files needed restoring."
        report.any { it.startsWith("Kept external change  ") || it.startsWith("Already missing  ") } ->
            "Skin removed. External changes preserved."
        else -> "Restored successfully"
    }
    "Import" -> "Skin added to Library"
    "Assign" -> "Skin assigned"
    "Replace favorite" -> "Previous skin restored. Favorite replaced."
    "Download" -> "Skin downloaded"
    "Download cancelled" -> "Download cancelled"
    "Recovery" -> "Files recovered"
    "Inject" -> {
        val count = report.takeWhile { it != "File details" }.count { it.startsWith("Injected •") }
        when (count) {
            0 -> if (report.any { it.startsWith("All files conflict •") }) "All files skipped due to conflicts" else "Already applied"
            1 -> "Skin applied"
            else -> "$count skins applied"
        }
    }
    else -> "Done"
}

internal fun LibraryState.attention(): List<String> {
    if (failed && operation != "Inject") return report
    val warnings = report.filter { it.startsWith("Cleanup pending") }
    if (operation != "Inject") return warnings
    return warnings + report.takeWhile { it != "File details" }.filterNot {
        it.startsWith("Injected •") || it.startsWith("Already applied •") || it.startsWith("All files conflict •")
    }
}

@Composable
internal fun ProgressDialog(
    operation: String, update: ProgressUpdate?, cancelling: Boolean, cancelDownload: () -> Unit
) {
    val title = when (update?.stage) {
        Stage.DOWNLOAD -> "Downloading ZIP…"
        Stage.VERIFY -> "Verifying ZIP…"
        Stage.CHECK -> if (operation == "Restore") "Checking files…" else "Checking skins…"
        Stage.BACKUP -> "Backing up files…"
        Stage.INJECT -> "Injecting skins…"
        Stage.RESTORE -> "Restoring files…"
        null -> when (operation) {
            "Download" -> "Downloading ZIP…"
            "Import" -> "Adding skin…"
            "Restore", "Replace favorite" -> "Restoring files…"
            "Recovery" -> "Recovering files…"
            "Inject" -> "Preparing skins…"
            else -> "Updating library…"
        }
    }
    AlertDialog(onDismissRequest = {}, confirmButton = {
        if (update?.stage == Stage.DOWNLOAD) {
            TextButton(cancelDownload, enabled = !cancelling) {
                Text(if (cancelling) "Cancelling…" else "Cancel")
            }
        }
    }, title = { Text(title) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (update != null && update.skin.isNotEmpty()) {
                Text(update.skin, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            val fraction = update?.fraction
            if (fraction == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LinearProgressIndicator({ fraction }, Modifier.fillMaxWidth())
            if (update != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (update.stage == Stage.DOWNLOAD) {
                        Text(update.detail(), Modifier.weight(1f), color = Muted)
                    } else {
                        Text(update.detail(), Modifier.weight(1f), color = Muted,
                            maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                    }
                    update.percent?.let {
                        Text("$it%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    })
}

internal fun ProgressUpdate.detail(): String {
    if (stage != Stage.DOWNLOAD) return path.substringAfterLast('/')
    fun mb(bytes: Int) = String.format(Locale.getDefault(), "%.2f MB", bytes / 1_000_000.0)
    return when {
        total > 0 -> "${mb(done)} / ${mb(total)}"
        done > 0 -> "${mb(done)} downloaded"
        else -> "Connecting…"
    }
}

@Composable
internal fun OperationFeedback(ui: LibraryState, model: LibraryModel) {
    val context = LocalContext.current
    val review = ui.review
    val dismiss = model::dismissFeedback
    if (ui.busy) {
        // A quick local action shouldn't flash a progress dialog.
        var visible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { delay(350); visible = true }
        if (visible) ProgressDialog(ui.operation, ui.progress, ui.cancelling, model::cancelDownload)
        return
    }
    val issues = remember(ui.report) { ui.attention() }
    if (review == null && !ui.failed && issues.isEmpty()) {
        LaunchedEffect(ui) {
            Toast.makeText(context, ui.successMessage(), Toast.LENGTH_SHORT).show()
            dismiss()
        }
        return
    }
    var expanded by remember { mutableStateOf(false) }
    val sameHero = !review?.heroWarnings.isNullOrEmpty()
    val showConflicts = review != null && review.warnings.isNotEmpty() && !model.settings.autoSkip
    AlertDialog(onDismissRequest = dismiss, title = {
        Text(when {
            sameHero -> "Multiple skins for the same hero"
            review != null -> "Some files overlap"
            ui.failed -> "Couldn’t finish ${ui.operation.lowercase()}"
            ui.operation == "Inject" -> "Some skins were skipped"
            else -> "Cleanup needed"
        })
    }, text = {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (review != null) {
                if (sameHero) {
                    item {
                        Text("Applying multiple skins to one hero can mix their files. " +
                            if (review.target == null) "This operation affects only the sandbox."
                            else "The game may detect the changes and ban your account. Restore the existing skin first to avoid mixing.")
                    }
                    items(review.heroWarnings) { Text(it, fontWeight = FontWeight.SemiBold) }
                }
                if (showConflicts) {
                    item { Text("Earlier skins keep their files. Skipping shared files may change how a skin looks or sounds.") }
                }
                if (showConflicts) items(review.warnings) {
                    val detail = when {
                        it in review.fullyBlocked -> "All files conflict"
                        it.conflicts.size == 1 -> "1 conflict"
                        else -> "${it.conflicts.size} conflicts"
                    }
                    Text("${it.label} · $detail")
                }
                items(review.notes.filterNot { it.startsWith("All files conflict •") }) { Text(it.substringBefore('\n')) }
            } else {
                items(issues) { Text(it) }
            }
            if (showConflicts || (review == null && ui.report.size > issues.size)) {
                item { TextButton({ expanded = !expanded }) { Text(if (expanded) "Hide details" else "Show details") } }
                if (expanded) {
                    items(review?.warnings?.flatMap { it.conflicts } ?: ui.report) {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                }
            }
        }
    }, dismissButton = { if (review != null && review.steps.isNotEmpty()) TextButton(dismiss) { Text("Cancel") } },
        confirmButton = {
            if (review != null && review.steps.isNotEmpty()) TextButton(model::acceptReview) {
                Text(if (sameHero) "Inject anyway" else "Skip conflicts and inject")
            }
            else TextButton(dismiss) { Text("Done") }
        })
}
