package com.example.drakegfx

import android.graphics.BitmapFactory
import androidx.test.platform.app.InstrumentationRegistry
import com.example.drakegfx.storage.PackageLibrary
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RosterTest {
    @Test fun replacementRestoresOnlyTheAppliedFavoriteBeforePersistingAndKeepsTheZip() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("replace_test", 0)
        prefs.edit().clear().commit()
        val root = Files.createTempDirectory(context.cacheDir.toPath(), "replace").toFile()
        try {
            val choices = Choices(prefs)
            val library = PackageLibrary(root)
            val old = Pairing("a", "1", "2")
            val next = Pairing("a", "3", "4")
            fun saveAndApply(pair: Pairing): String {
                val bytes = ByteArrayOutputStream()
                ZipOutputStream(bytes).use {
                    it.putNextEntry(ZipEntry("Art/android/${pair.to}.unity3d"))
                    it.write(1)
                }
                library.importZip("test.zip", bytes.toByteArray().inputStream(), {}, pairing = { pair.key })
                val id = library.list().single { pair.key in it.pairings }.id
                library.apply(id, {})
                return id
            }
            val id = saveAndApply(old)
            val other = saveAndApply(Pairing("a", "5", "6"))
            choices.toggle(old)
            assertThrows(IllegalStateException::class.java) {
                choices.changeFavorite(next, library.list()) { error("Restore failed") }
            }
            assertEquals(old, Choices(prefs).favorites.value["a"])
            choices.changeFavorite(next, library.list()) {
                assertEquals(old, Choices(prefs).favorites.value["a"])
                assertEquals(id, it)
                library.restoreSelected(setOf(it), {})
            }
            assertEquals(next, Choices(prefs).favorites.value["a"])
            assertEquals(other, library.list().single { it.applied }.id)
            assertTrue(library.hasValid(id))
            choices.changeFavorite(old, library.list()) { error("No restore for a missing ZIP") }
            choices.changeFavorite(next, library.list()) { error("No restore for a saved inactive ZIP") }
            assertEquals(next, Choices(prefs).favorites.value["a"])
        } finally {
            root.deleteRecursively()
            prefs.edit().clear().apply()
        }
    }

    @Test fun customLinksAreScopedPersistentAndRemovable() {
        val context = InstrumentationRegistry.getInstrumentation().context
        val pair = Pairing("dyrroth", "851", "853")
        val reverse = Pairing("dyrroth", "853", "851")
        val bundled = Source("Fixture", "https://example.invalid/creator")
        val custom = Source("Local", "https://example.invalid/script.zip", direct = true, custom = true)
        val defaults = mapOf(pair.key to listOf(bundled))
        val book = SourceBook(context)
        book.load(defaults)
        book.update(pair, custom, false)
        try {
            val reopened = SourceBook(context)
            reopened.load(defaults)
            assertEquals(listOf(custom, bundled), reopened.links.value[pair.key])
            assertNull(reopened.links.value[reverse.key])
            assertThrows(IllegalArgumentException::class.java) { reopened.update(pair, custom, false) }
            val credited = bundled.copy(url = custom.url, uploader = "Uploader")
            reopened.load(mapOf(pair.key to listOf(credited)))
            val merged = reopened.links.value.getValue(pair.key).single()
            assertTrue(merged.custom)
            assertEquals("Uploader", merged.uploader)
            reopened.update(pair, merged, true)
            assertEquals(credited, reopened.links.value.getValue(pair.key).single())
        } finally {
            book.update(pair, custom, true)
        }
        assertEquals(defaults, book.links.value)
        assertThrows(IllegalArgumentException::class.java) { Source("Local", "file:///test.zip") }
    }

    @Test fun everyPairingExistsAndDirectLinksHaveChecksums() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val heroes = assets.roster().associateBy { it.slug }
        val sources = readSources(assets.open("sources.json").bufferedReader().use { it.readText() })
        assertTrue(sources.getValue("dyrroth:851:853").size >= 2)
        val sfile = sources.mapValues { (_, options) ->
            options.filter { it.uploader == "Script Skin MLBB" }
        }
        assertTrue(sfile.getValue("dyrroth:851:853").single().name.contains("Default", ignoreCase = true))
        assertTrue(sfile.getValue("dyrroth:852:853").single().name.contains("Basic", ignoreCase = true))
        assertTrue(sfile.values.all { it.size <= 1 })
        assertTrue(sfile.values.flatten().all { !it.direct && it.host == "sfile.co" })
        sources.forEach { (key, options) ->
            val (hero, from, to) = key.split(':')
            val skins = heroes.getValue(hero).skins
            assertTrue(skins.any { it.id == from })
            assertTrue(skins.drop(1).any { it.id == to })
            assertNotEquals(from, to)
            assertEquals(options.size, options.distinctBy { it.url }.size)
            assertTrue(options.all { !it.direct || it.sha256 != null })
            val uploads = options.filter { it.host == "sfile.co" }
            assertTrue(uploads.all { !it.direct && !it.uploader.isNullOrBlank() })
            assertTrue(uploads.size <= 3)
            assertEquals(uploads.size, uploads.distinctBy { it.uploader }.size)
            assertTrue(options.none { it.host.removePrefix("www.") in setOf("safefileku.com", "scriptmlbb.com") })
        }
    }

    @Test fun favoritesPersistAndReplaceOnlyTheSameHero() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("test_picks", 0)
        prefs.edit().clear().apply()
        val first = Pairing("dyrroth", "851", "853")
        val other = Pairing("aamon", "1091", "1094")
        val second = Pairing("dyrroth", "853", "858")
        val picks = Choices(prefs)
        listOf(first, other, second).forEach(picks::toggle)
        val reopened = Choices(prefs)
        assertEquals(mapOf("dyrroth" to second, "aamon" to other), reopened.favorites.value)
        reopened.toggle(second)
        assertEquals(listOf(other), Choices(prefs).favorites.value.values.toList())
    }

    @Test fun offlineRosterHasUniqueSkinsAndReadableArt() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val heroes = assets.roster()
        assertEquals(134, heroes.distinctBy { it.slug }.size)
        assertEquals(1105, heroes.sumOf { it.skins.size })
        val dori = heroes.single { it.slug == "dori" }
        assertEquals("1341", dori.skins.first().id)
        assertEquals("Shepherd of Smiles", dori.skins.first().name)
        assertEquals("Basic · Seabreeze Whimsy", dori.skins.single { it.id == "event-seabreeze-whimsy" }.startingName)
        for ((slug, name) in mapOf("lylia" to "Dragon Charmer", "zilong" to "Aang", "kadita" to "Katara")) {
            val hero = heroes.single { it.slug == slug }
            val skin = hero.skins.single { it.name == name }
            val pair = Pairing(slug, hero.skins.first().id, skin.id)
            assertEquals(skin, hero.entry(pair, null)?.to)
        }
        assertEquals("dori.webp", dori.banner)
        assertTrue(heroes.single { it.slug == "julian" }.skins.any { it.id == "1168" })
        val dyrroth = heroes.single { it.slug == "dyrroth" }.skins
        assertEquals("Default · Prince of the Abyss", dyrroth.single { it.id == "851" }.startingName)
        assertEquals("Basic · Scalebore", dyrroth.single { it.id == "852" }.startingName)
        val files = mutableSetOf<String>()
        for (hero in heroes) {
            assertTrue(hero.roles.isNotEmpty())
            assertEquals("Default", hero.skins.first().label)
            assertTrue(hero.skins.drop(1).none { it.label == "Default" || it.label == "Common" })
            assertEquals(hero.skins.size, hero.skins.distinctBy { it.id }.size)
            files.add(hero.banner)
            files.addAll(hero.skins.map { it.image })
        }
        for (file in files) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            assets.open("roster/$file").use { BitmapFactory.decodeStream(it, null, bounds) }
            assertTrue(file, bounds.outWidth > 0 && bounds.outHeight > 0)
        }
    }
}
