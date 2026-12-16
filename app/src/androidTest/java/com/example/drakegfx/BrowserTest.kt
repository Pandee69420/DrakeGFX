package com.example.drakegfx

import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.example.drakegfx.storage.BrowserRequest
import com.example.drakegfx.storage.PackageLibrary
import com.example.drakegfx.storage.Progress
import com.example.drakegfx.storage.downloadZip
import com.example.drakegfx.ui.theme.DrakeGFXTheme
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BrowserTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val directory = TemporaryFolder(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)

    // Explicit opt-in because this exercises a live host and downloads a real archive.
    @Test fun captureAndValidateHostedZip() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveBrowser") == "true")
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val key = "dyrroth:851:853"
        val source = assets.open("sources.json").bufferedReader().use {
            readSources(it.readText()).getValue(key).first { option -> option.sha256 != null }
        }
        var captured: BrowserRequest? = null
        compose.setContent {
            DrakeGFXTheme {
                DownloadBrowser(source.copy(direct = false, sha256 = null), "Dyrroth", {}) { captured = it }
            }
        }
        val save = compose.onNodeWithText("Save ZIP")
        compose.waitUntil(30000) { save.isDisplayed() }
        save.performClick()
        val request = compose.runOnIdle { checkNotNull(captured) }
        val library = PackageLibrary(directory.root)
        val progress: Progress = { _, _, _ -> }
        downloadZip(request.url, progress, request) {
            library.importZip("browser.zip", it, progress, source.sha256, pairing = { key })
        }
        val saved = library.list().single()
        assertEquals(source.sha256, saved.id)
        assertEquals(setOf(key), saved.pairings)
    }
}
