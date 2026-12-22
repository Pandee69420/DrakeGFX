package com.example.drakegfx

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.drakegfx.storage.Game
import com.example.drakegfx.ui.theme.DrakeGFXTheme
import org.junit.Rule
import org.junit.Test

class DestinationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun preferencesDefaultOnAndPersistIndependently() {
        val prefs = InstrumentationRegistry.getInstrumentation().context.getSharedPreferences("settings_test", 0)
        prefs.edit().clear().apply()
        val settings = AppSettings(prefs)
        compose.setContent { DrakeGFXTheme { PreferencesCard(settings) } }
        val counts = compose.onNodeWithText("Show source counts")
        val downloads = compose.onNodeWithText("Download missing favorites")
        counts.assertIsOn().performClick().assertIsOff()
        downloads.assertIsOn()
        check(!AppSettings(prefs).showCounts && AppSettings(prefs).autoDownload)
        val skip = compose.onNodeWithText("Always skip files with conflicts")
        skip.assertIsOn().performClick().assertIsOff()
        check(!AppSettings(prefs).autoSkip)
        downloads.performClick().assertIsOff()
        check(!AppSettings(prefs).autoDownload)
    }

    @Test fun onlyDetectedEditionsAreSelectableAndShowTheirOwnDestination() {
        val ui = mutableStateOf(LibraryState())
        val detected = mutableStateOf(Connection())
        compose.setContent {
            DrakeGFXTheme {
                DestinationCard(ui.value, detected.value) { ui.value = ui.value.copy(target = it) }
            }
        }
        compose.onNodeWithText("Sandbox").assertIsSelected()
        compose.onNodeWithText("India").assertIsNotEnabled()
        compose.onNodeWithText("Global").assertIsNotEnabled()
        compose.runOnIdle { detected.value = Connection(games = mapOf(Game.INDIA to "test")) }
        compose.onNodeWithText("India").performClick().assertIsSelected()
        compose.onNodeWithText(Game.INDIA.destination).assertExists()
        compose.onNodeWithText("Global").assertIsNotEnabled()
        compose.runOnIdle { detected.value = Connection(games = Game.entries.associateWith { "test" }) }
        compose.onNodeWithText("Global").performClick().assertIsSelected()
        compose.onNodeWithText(Game.GLOBAL.destination).assertExists()
        compose.onNodeWithText(Game.INDIA.destination).assertDoesNotExist()
        compose.onNodeWithText("Sandbox").performClick().assertIsSelected()
        compose.onNodeWithText(Game.GLOBAL.destination).assertDoesNotExist()
    }
}
