package com.example.drakegfx.storage

import com.example.drakegfx.Injection
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ReleaseDestinationTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun onlySelectAnUnambiguousInstalledEdition() {
        val both = Game.entries.toSet()
        assertNull(localMode)
        assertNull(initialGame(null, emptySet()))
        assertNull(initialGame(null, both))
        assertNull(initialGame("invalid", both))
        assertNull(initialGame(Game.INDIA.appId, setOf(Game.GLOBAL)))
        for (game in both) {
            assertEquals(game, initialGame(null, setOf(game)))
            assertEquals(game, initialGame(game.appId, both))
            assertFalse(canModify(game, emptySet(), true))
            assertFalse(canModify(game, both, false))
            assertTrue(canModify(game, both, true))
        }
        assertFalse(canModify(null, both, true))
    }

    @Test fun noEditionAllowsOfflineLibraryButCannotApplyOrRestore() {
        val library = PackageLibrary(folder.root)
        val zip = ByteArrayOutputStream()
        ZipOutputStream(zip).use {
            it.putNextEntry(ZipEntry("Art/android/test.unity3d"))
            it.write(1)
        }
        library.importZip("test", zip.toByteArray().inputStream(), {})
        val saved = library.list().single()
        assertFalse(saved.applied)
        assertThrows(IllegalStateException::class.java) { Injection(library, null).prepare(emptyList(), {}) }
        assertThrows(IllegalStateException::class.java) { library.apply(saved.id, {}) }
        assertThrows(IllegalStateException::class.java) { library.restoreSelected(null, {}) }
        assertTrue(library.hasValid(saved.id))
        assertFalse(folder.root.resolve("installations").exists())
        // A stale private record from an older build must not block deletion.
        val legacy = folder.root.resolve("test/current/records/${saved.id}")
        assertTrue(legacy.mkdirs())
        library.delete(saved.id)
        assertTrue(legacy.isDirectory)
        assertTrue(library.list().isEmpty())
    }
}
