package com.example.drakegfx

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.example.drakegfx.ui.theme.*

internal class HelpState(private val prefs: SharedPreferences) {
    var needsWelcome by mutableStateOf(!prefs.getBoolean("welcomeSeen", false))
        private set

    fun finishWelcome() {
        prefs.edit { putBoolean("welcomeSeen", true) }
        needsWelcome = false
    }
}

internal const val SHIZUKU_GUIDE = "https://shizuku.rikka.app/guide/setup/#start-via-wireless-debugging"

@Composable
internal fun HelpScreen(welcome: Boolean, close: () -> Unit) {
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize(), color = Ink) {
        Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 740.dp).fillMaxSize().padding(horizontal = 18.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Image(painterResource(R.drawable.drake_mark), null, Modifier.size(44.dp))
                        Text(if (welcome) "Welcome to DrakeGFX" else "DrakeGFX help",
                            Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold)
                    }
                    Text("DrakeGFX is a skin manager for MLBB.", color = Muted)
                    PanelCard {
                        HelpHeading("Account ban risk", warning = true)
                        Text("Injecting skins can get your account banned. DrakeGFX replaces local game files, " +
                            "just as extracting a ZIP manually does. This risk applies to any tool or skin script.")
                        Text("You use skin scripts at your own risk. The game publisher decides account penalties.",
                            color = Muted)
                    }
                    PanelCard {
                        HelpHeading("Before you use DrakeGFX")
                        HelpStep("1", "Close the game and swipe it away from recents before opening DrakeGFX.")
                        HelpStep("2", "Finish your match. Never use DrakeGFX during a match, even if you’ve removed the game from recents.")
                        HelpStep("3", "Avoid injecting multiple skins for a single hero to avoid skin effects mixing.")
                        Text("These precautions help prevent file conflicts and may reduce risk, but they can’t guarantee protection from a ban.",
                            color = Muted, style = MaterialTheme.typography.bodyMedium)
                    }
                    ShizukuHelp()
                    PanelCard {
                        HelpHeading("Apply and restore skins")
                        HelpStep("1", "Open Heroes and pick a hero. Choose the starting skin you’ll use in the game, then the skin you want to see.")
                        HelpStep("2", "Download a ZIP from a source you trust or import one from your device. Tap Inject and confirm the game edition.")
                        HelpStep("3", "Open library to find all skins downloaded or applied, skins can be applied or restored from here.")
                        Text("Frequently used skins can be added to favourites for quick injection and restoration.",
                            color = Muted)
                    }
                }
                Button(close, Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text(if (welcome) "Continue to Heroes" else "Back to Settings")
                }
            }
        }
    }
}

@Composable
private fun ShizukuHelp() {
    val browser = LocalUriHandler.current
    var unavailable by remember { mutableStateOf(false) }
    PanelCard {
        HelpHeading("Set up Shizuku")
        Text("Shizuku is a separate Android app. DrakeGFX needs its permission to access the game’s data folder when injecting or restoring skins.")
        Text("Install Shizuku, then follow the official guide to pair and start it with wireless debugging. Start it again after restarting your device.", color = Muted)
        OutlinedButton(onClick = {
            try {
                browser.openUri(SHIZUKU_GUIDE)
                unavailable = false
            } catch (_: IllegalArgumentException) {
                unavailable = true
            }
        }) { Text("Official wireless debugging guide ↗") }
        if (unavailable) {
            Text("Couldn’t open a browser. Copy this link to view the guide.", color = Muted)
            SelectionContainer { Text(SHIZUKU_GUIDE, color = Lime) }
        }
        Text("Back in DrakeGFX, open Settings and select India or Global. Under Shizuku, tap Refresh, then Request access if prompted. Allow access in Shizuku.")
    }
}

@Composable
private fun HelpHeading(title: String, warning: Boolean = false) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold, color = if (warning) MaterialTheme.colorScheme.error else Lime)
}

@Composable
private fun HelpStep(number: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(number, color = Lime, fontWeight = FontWeight.Bold)
        Text(text)
    }
}
