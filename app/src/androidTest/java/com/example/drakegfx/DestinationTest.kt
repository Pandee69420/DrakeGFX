package com.example.drakegfx

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.drakegfx.storage.Game
import com.example.drakegfx.ui.theme.DrakeGFXTheme
import org.junit.Rule
import org.junit.Test

class DestinationTest {
    @get:Rule val compose = createComposeRule()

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
