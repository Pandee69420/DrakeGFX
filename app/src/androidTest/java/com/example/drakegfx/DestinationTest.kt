package com.example.drakegfx

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasText
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.drakegfx.storage.Game
import com.example.drakegfx.ui.theme.DrakeGFXTheme
import org.junit.Rule
import org.junit.Test

class DestinationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun sameHeroReviewNamesTheSkinAndOffersCancelOrExplicitOverride() {
        val model = compose.runOnIdle { ViewModelProvider(compose.activity)[LibraryModel::class.java] }
        val step = InjectionStep("Dori · Seabreeze Whimsy", "fixture", emptyList())
        val plan = InjectionPlan(Game.INDIA, listOf(step), emptyList(), emptyList(),
            listOf("Dori · Seabreeze Whimsy\nOther skins on this hero · previous.zip"))
        val ui = LibraryState(operation = "Inject", target = Game.INDIA, review = plan)
        compose.setContent { DrakeGFXTheme { OperationFeedback(ui, model) } }
        compose.onNodeWithText("Multiple skins for the same hero").assertExists()
        compose.onNodeWithText("ban your account", substring = true).assertExists()
        compose.onNodeWithText("previous.zip", substring = true).assertExists()
        compose.onNodeWithText("Some files overlap").assertDoesNotExist()
        compose.onNodeWithText("Cancel").assertExists()
        compose.onNodeWithText("Inject anyway").assertExists()
    }

    private val welcomePrefs get() = InstrumentationRegistry.getInstrumentation().context
        .getSharedPreferences("test_welcome", 0)

    @Test fun firstLaunchShowsHelpAfterBrandAndSettingsReopensIt() {
        val model = compose.runOnIdle { ViewModelProvider(compose.activity)[LibraryModel::class.java] }
        welcomePrefs.edit().clear().commit()
        val help = HelpState(welcomePrefs)
        compose.mainClock.autoAdvance = false
        compose.setContent { DrakeGFXTheme { DrakeApp(model, help) } }
        compose.onNodeWithText("DrakeGFX").assertExists()
        compose.onNodeWithText("Skin Manager for MLBB").assertExists()
        compose.onNodeWithText("Heroes").assertDoesNotExist()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(10_000) { model.heroes.value != null }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Skin Manager for MLBB").assertDoesNotExist()
        compose.onNodeWithText("Welcome to DrakeGFX").assertExists()
        compose.onNodeWithText("Account ban risk").assertExists()
        compose.onNodeWithText("Search heroes").assertDoesNotExist()
        check(HelpState(welcomePrefs).needsWelcome)
        compose.onNodeWithText("Continue to Heroes").performClick()
        compose.onNodeWithText("Search heroes").assertExists()
        check(!HelpState(welcomePrefs).needsWelcome)
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Help").performClick()
        compose.onNodeWithText("DrakeGFX help").assertExists()
        compose.onNodeWithText("Back to Settings").performClick()
        compose.onNodeWithText("Help").assertExists()
    }

    @Test fun guideTargetsWirelessDebuggingAndShowsCopyableLinkWhenNoBrowserIsAvailable() {
        var requested = ""
        val browser = object : UriHandler {
            override fun openUri(uri: String) {
                requested = uri
                throw IllegalArgumentException("No browser")
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides browser) {
                DrakeGFXTheme { HelpScreen(welcome = false) {} }
            }
        }
        compose.onNodeWithText("Official wireless debugging guide", substring = true)
            .performScrollTo().performClick()
        check(requested == "https://shizuku.rikka.app/guide/setup/#start-via-wireless-debugging")
        compose.onNodeWithText(requested).performScrollTo().assertExists()
        compose.onNodeWithText("Apply and restore skins").performScrollTo().assertExists()
    }

    @Test fun doriBasicSkinOpensWithoutABundledDownload() {
        val model = compose.runOnIdle { ViewModelProvider(compose.activity)[LibraryModel::class.java] }
        val help = HelpState(welcomePrefs).apply { finishWelcome() }
        compose.setContent { DrakeGFXTheme { DrakeApp(model, help) } }
        compose.waitUntil(10_000) { model.heroes.value != null }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Search heroes").performTextInput("Dori")
        compose.onNode(hasText("Dori") and hasText("Mage")).performClick()
        compose.onNode(hasText("Seabreeze Whimsy") and hasText("Basic")).performScrollTo().performClick()
        compose.onNodeWithText("Import ZIP from device").assertExists()
        compose.onNodeWithText("Download sources").assertDoesNotExist()
        compose.onNodeWithText("☆ Favorite").assertExists()
    }

    @Test fun missingDirectFavoriteOnlyOpensTheSourcePicker() {
        val model = compose.runOnIdle { ViewModelProvider(compose.activity)[LibraryModel::class.java] }
        compose.waitUntil(10_000) { !model.ui.value.busy }
        val hero = compose.activity.assets.roster().first { it.skins.size > 1 }.copy(slug = "fixture")
        val pair = Pairing(hero.slug, hero.skins[0].id, hero.skins[1].id)
        model.book.load(mapOf(pair.key to listOf(
            Source("Fixture", "https://example.invalid/test.zip", direct = true),
            Source("File one", "https://sfile.co/one", uploader = "First"),
            Source("File two", "https://sfile.co/two", uploader = "Second")
        )))
        compose.setContent { DrakeGFXTheme { FavoritesPage(listOf(hero), mapOf(hero.slug to pair), model) } }
        compose.onNodeWithText("1 skin").assertExists()
        compose.onNodeWithText("Inject all (0)").assertIsNotEnabled()
        compose.onNodeWithText("Download").performClick()
        compose.onNodeWithText("Import ZIP from device").assertExists()
        compose.onNodeWithText("Download ZIP").assertExists()
        compose.onNodeWithText("sfile.co · Uploaded by First").assertExists()
        compose.onNodeWithText("sfile.co · Uploaded by Second").assertExists()
        compose.onNodeWithText("File two").assertExists()
        compose.onNodeWithText("Download & inject").assertDoesNotExist()
        compose.onNodeWithText("Inject").assertDoesNotExist()
        check(model.ui.value.operation == "Reading library")
    }

    @Test fun preferencesDefaultOnAndPersistIndependently() {
        val prefs = InstrumentationRegistry.getInstrumentation().context.getSharedPreferences("settings_test", 0)
        prefs.edit().clear().apply()
        val settings = AppSettings(prefs)
        compose.setContent { DrakeGFXTheme { PreferencesCard(settings) } }
        val counts = compose.onNodeWithText("Show source counts")
        compose.onNodeWithText("Download missing favorites").assertDoesNotExist()
        counts.assertIsOn().performClick().assertIsOff()
        check(!AppSettings(prefs).showCounts && AppSettings(prefs).autoSkip)
        val skip = compose.onNodeWithText("Always skip files with conflicts")
        skip.assertIsOn().performClick().assertIsOff()
        check(!AppSettings(prefs).autoSkip)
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
