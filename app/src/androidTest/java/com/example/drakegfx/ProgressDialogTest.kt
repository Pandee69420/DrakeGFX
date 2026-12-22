package com.example.drakegfx

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.drakegfx.storage.ProgressUpdate
import com.example.drakegfx.storage.Stage
import com.example.drakegfx.ui.theme.DrakeGFXTheme
import org.junit.Rule
import org.junit.Test

class ProgressDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test fun onlyDownloadsOfferCancelIncludingConnectingAndUnknownSize() {
        val update = mutableStateOf(ProgressUpdate(Stage.DOWNLOAD, 0, -1))
        val cancelling = mutableStateOf(false)
        compose.setContent {
            DrakeGFXTheme {
                ProgressDialog("Download", update.value, cancelling.value) { cancelling.value = true }
            }
        }
        compose.onNodeWithText("Connecting…").assertExists()
        compose.onNodeWithText("Cancel").assertIsEnabled()
        compose.runOnIdle { update.value = ProgressUpdate(Stage.DOWNLOAD, 12_500_000, 25_000_000) }
        compose.onNodeWithText(update.value.detail()).assertExists()
        compose.onNodeWithText("50%").assertExists()
        compose.runOnIdle { update.value = update.value.copy(total = -1) }
        compose.onNodeWithText("50%").assertDoesNotExist()
        compose.onNodeWithText("MB downloaded", substring = true).assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Cancelling…").assertIsNotEnabled()
        compose.runOnIdle { update.value = ProgressUpdate(Stage.VERIFY, 0, 2) }
        compose.onNodeWithText("Cancel", substring = true).assertDoesNotExist()
    }

    @Test fun injectionAndRestoreShowFileProgressWithoutCancel() {
        val skin = "2/4 • Aamon"
        val update = mutableStateOf(ProgressUpdate(Stage.INJECT, 3, 4, "Art/android/skin.unity3d", skin))
        compose.setContent { DrakeGFXTheme { ProgressDialog("Inject", update.value, false) {} } }
        compose.onNodeWithText("Cancel").assertDoesNotExist()
        compose.onNodeWithText(skin).assertExists()
        compose.onNodeWithText("75%").assertExists()
        compose.onNodeWithText("skin.unity3d").assertExists()
        compose.runOnIdle { update.value = update.value.copy(stage = Stage.RESTORE) }
        compose.onNodeWithText("Restoring files…").assertExists()
        compose.onNodeWithText("Cancel").assertDoesNotExist()
    }
}
