package com.example.drakegfx.storage

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class GameTransactionsTest {
    @get:Rule val temp = TemporaryFolder()
    private val library get() = PackageLibrary(temp.root.resolve("private"))
    private val noop: Progress = { _, _, _ -> }
    private val a = "Art/android/unit.unity3d"
    private val b = "Audio/android/unit.bnk"

    private inner class TestAssets(val edition: Game) : GameAssets {
        val root = temp.root.resolve(edition.destination.removePrefix("/")).canonicalFile
        val original = root.resolve(a)
        private val directory: AssetDirectory
        var offline = false
        var disconnectAfterWrite = false
        init {
            original.parentFile!!.mkdirs()
            original.writeText(edition.label)
            root.resolve("Audio").mkdirs()
            directory = AssetDirectory(root)
        }

        override fun inspect(path: String, backup: File?): String {
            if (offline) throw IOException("Offline")
            return backup?.outputStream().use { directory.read(path, it) }
        }

        override fun replace(path: String, expected: String, desired: String, source: File?) {
            if (offline) throw IOException("Offline")
            source?.inputStream().use { directory.write(path, expected, desired, it) }
            if (disconnectAfterWrite) {
                offline = true
                disconnectAfterWrite = false
                throw IOException("Lost reply")
            }
        }
    }

    private fun save(name: String, vararg paths: String): String {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            for (path in paths) {
                zip.putNextEntry(ZipEntry("Android/data/com.mobile.legends/files/dragon2017/assets/$path"))
                zip.write(name.toByteArray())
                zip.closeEntry()
            }
        }
        library.importZip(name, bytes.toByteArray().inputStream(), noop)
        return library.list().single { it.name == name }.id
    }

    @Test fun sameGlobalPackageUsesIsolatedTargetsAndBackups() {
        val india = TestAssets(Game.INDIA)
        val global = TestAssets(Game.GLOBAL)
        val id = save("skin", "art/android/unit.unity3d", b)
        assertEquals("/storage/emulated/0/Android/data/com.mobiin.gp/files/dragon2017/assets", Game.INDIA.destination)
        assertEquals("/storage/emulated/0/Android/data/com.mobile.legends/files/dragon2017/assets", Game.GLOBAL.destination)
        library.applyGame(id, Game.INDIA, india, noop)
        assertEquals("skin", india.original.readText())
        assertEquals("Global", global.original.readText())
        assertFalse(library.list(Game.GLOBAL).single().applied)
        assertFalse(library.list().single().applied)
        assertThrows(IllegalStateException::class.java) { library.delete(id) }
        library.applyGame(id, Game.GLOBAL, global, noop)
        library.transactions(Game.INDIA).restore(id, india, noop)
        assertEquals("India", india.original.readText())
        assertFalse(india.root.resolve(b).exists())
        assertEquals("skin", global.original.readText())
        library.transactions(Game.GLOBAL).restore(null, global, noop)
        assertEquals("Global", global.original.readText())
        library.delete(id)
    }

    @Test fun disconnectDuringApplyAndRestoreRecoversAcrossRestart() {
        val game = TestAssets(Game.INDIA)
        val id = save("skin", a, b)
        game.disconnectAfterWrite = true
        assertThrows(IOException::class.java) { library.applyGame(id, game.edition, game, noop) }
        assertTrue(library.transactions(game.edition).needsRecovery)
        game.offline = false
        library.transactions(game.edition).recover(game)
        assertEquals("India", game.original.readText())
        library.applyGame(id, game.edition, game, noop)
        game.disconnectAfterWrite = true
        assertThrows(IOException::class.java) {
            library.transactions(game.edition).restore(null, game, noop)
        }
        game.offline = false
        library.transactions(game.edition).recover(game)
        assertEquals("skin", game.original.readText())
        assertTrue(library.list(game.edition).single().applied)
        library.transactions(game.edition).restore(null, game, noop)
        assertEquals("India", game.original.readText())
    }

    @Test fun conflictsChangesAndFailedMultiRestoreProtectOtherFiles() {
        val game = TestAssets(Game.GLOBAL)
        val first = save("first", a)
        val second = save("second", b)
        val conflict = save("third", a.uppercase())
        library.applyGame(first, game.edition, game, noop)
        library.applyGame(second, game.edition, game, noop)
        assertThrows(IllegalArgumentException::class.java) { library.applyGame(conflict, game.edition, game, noop) }
        val tx = library.transactions(game.edition)
        assertThrows(IOException::class.java) {
            tx.restore(null, game) { n, _, _ -> if (n == 3) throw IOException("Injected failure") }
        }
        assertFalse(tx.needsRecovery)
        assertEquals("first", game.original.readText())
        assertEquals("second", game.root.resolve(b).readText())
        game.original.writeText("update")
        val results = tx.restore(null, game, noop)
        assertTrue("Kept external change  $a" in results)
        assertTrue("Removed  $b" in results)
        assertEquals("update", game.original.readText())
        assertFalse(game.root.resolve(b).exists())
        assertTrue(library.list(game.edition).none { it.applied })
    }

    @Test fun staleSkinClearsWithoutWritesAndReinjectionUsesUpdatedOriginals() {
        val game = TestAssets(Game.INDIA)
        val global = TestAssets(Game.GLOBAL)
        val id = save("skin", a, b)
        library.applyGame(id, game.edition, game, noop)
        library.applyGame(id, global.edition, global, noop)
        assertTrue(game.original.delete())
        game.root.resolve(b).writeText("game update")
        game.disconnectAfterWrite = true
        val results = library.transactions(game.edition).restore(id, game, noop)
        assertEquals(listOf("Already missing  $a", "Kept external change  $b"), results)
        assertFalse(game.original.exists())
        assertEquals("game update", game.root.resolve(b).readText())
        assertFalse(library.list(game.edition).single().applied)
        assertTrue(library.list(global.edition).single().applied)
        assertTrue(library.hasValid(id))
        assertTrue(library.ownedPaths(game.edition).isEmpty())

        game.disconnectAfterWrite = false
        library.applyGame(id, game.edition, game, noop)
        assertEquals("skin", game.original.readText())
        library.transactions(game.edition).restore(id, game, noop)
        assertFalse(game.original.exists())
        assertEquals("game update", game.root.resolve(b).readText())
    }

    @Test fun updateDuringRestoreIsNeverRolledBackAfterDisconnect() {
        val game = TestAssets(Game.INDIA)
        val id = save("skin", a, b)
        library.applyGame(id, game.edition, game, noop)
        val tx = library.transactions(game.edition)
        game.disconnectAfterWrite = true
        assertThrows(IOException::class.java) {
            tx.restore(id, game) { index, _, _ ->
                if (index == 2) game.original.writeText("update after preflight")
            }
        }
        assertTrue(tx.needsRecovery)
        game.offline = false
        tx.recover(game)
        assertEquals("update after preflight", game.original.readText())
        assertEquals("skin", game.root.resolve(b).readText())
        assertTrue(tx.activeIds().contains(id))
        tx.restore(id, game, noop)
        assertTrue(tx.activeIds().isEmpty())
    }

    @Test fun inspectionErrorsAndDamagedRequiredBackupsKeepAppliedState() {
        val game = TestAssets(Game.GLOBAL)
        val id = save("skin", a, b)
        library.applyGame(id, game.edition, game, noop)
        val tx = library.transactions(game.edition)
        game.offline = true
        assertThrows(IOException::class.java) { tx.restore(id, game, noop) }
        game.offline = false
        temp.root.resolve("private/installations/${game.edition.appId}/active/$id/0/original").writeText("broken")
        assertThrows(IllegalStateException::class.java) { tx.restore(id, game, noop) }
        assertTrue(tx.activeIds().contains(id))
        assertEquals("skin", game.original.readText())
        assertEquals("skin", game.root.resolve(b).readText())
        game.original.writeText("new game version")
        tx.restore(id, game, noop)
        assertEquals("new game version", game.original.readText())
        assertFalse(game.root.resolve(b).exists())
        assertTrue(tx.activeIds().isEmpty())
    }

    @Test fun restoreSkipsVerifiedOriginalsEvenWhenRecoveryRuns() {
        val game = TestAssets(Game.INDIA)
        val id = save("skin", a, b)
        library.applyGame(id, game.edition, game, noop)
        game.original.writeText("India")
        val tx = library.transactions(game.edition)
        game.disconnectAfterWrite = true
        assertThrows(IOException::class.java) { tx.restore(id, game, noop) }
        game.offline = false
        tx.recover(game)
        assertEquals("India", game.original.readText())
        assertEquals("skin", game.root.resolve(b).readText())
        assertTrue(tx.restore(id, game, noop).first().startsWith("Already original"))
        assertFalse(game.root.resolve(b).exists())
        assertTrue(tx.activeIds().isEmpty())
    }

    @Test fun updatesWhileRestoreIsDisconnectedDoNotBlockRecoveryOrRetry() {
        val game = TestAssets(Game.GLOBAL)
        val id = save("skin", a)
        library.applyGame(id, game.edition, game, noop)
        game.disconnectAfterWrite = true
        assertThrows(IOException::class.java) {
            library.transactions(game.edition).restore(id, game, noop)
        }
        game.original.writeText("new version")
        game.offline = false
        val tx = library.transactions(game.edition)
        assertTrue("Kept external change  $a" in tx.recover(game))
        assertFalse(tx.needsRecovery)
        assertEquals("new version", game.original.readText())
        tx.restore(id, game, noop)
        assertTrue(tx.activeIds().isEmpty())
        assertEquals("new version", game.original.readText())
    }

    @Test fun selectedRestoreUsesOneJournalAndLeavesOtherSkinsApplied() {
        val game = TestAssets(Game.INDIA)
        val first = save("first", a)
        val second = save("second", b)
        val other = save("other", "Art/other.unity3d")
        for (id in listOf(first, second, other)) library.applyGame(id, game.edition, game, noop)
        val tx = library.transactions(game.edition)
        val ids = setOf(first, second)
        assertThrows(IllegalStateException::class.java) { tx.restoreSelected(emptySet(), game, noop) }
        assertThrows(IOException::class.java) {
            tx.restoreSelected(ids, game) { index, _, _ -> if (index == 3) throw IOException("Interrupted") }
        }
        assertEquals("first", game.original.readText())
        assertEquals("second", game.root.resolve(b).readText())
        tx.restoreSelected(ids, game, noop)
        assertEquals(setOf(other), tx.activeIds())
        assertEquals("other", game.root.resolve("Art/other.unity3d").readText())
        assertEquals("India", game.original.readText())
        assertFalse(game.root.resolve(b).exists())
    }

    @Test fun partialApplyKeepsOwnershipSeparateInEitherRestoreOrder() {
        val game = TestAssets(Game.INDIA)
        val first = save("first", a)
        val second = save("second", a, b)
        val all = save("all", a)
        for (ownerFirst in listOf(true, false)) {
            library.applyGame(first, game.edition, game, noop)
            val warning = assertThrows(AssetConflict::class.java) {
                library.applyGame(second, game.edition, game, noop)
            }
            assertFalse(game.root.resolve(b).exists())
            assertThrows(AssetConflict::class.java) {
                library.applyGame(all, game.edition, game, noop, warning.paths)
            }
            library.applyGame(second, game.edition, game, noop, warning.paths)
            assertEquals(1, library.list(game.edition).single { it.id == second }.skipped)
            assertEquals("first", game.original.readText())
            assertEquals("second", game.root.resolve(b).readText())
            val tx = library.transactions(game.edition)
            tx.restore(if (ownerFirst) first else second, game, noop)
            assertEquals(if (ownerFirst) "India" else "first", game.original.readText())
            assertEquals(ownerFirst, game.root.resolve(b).exists())
            tx.restore(null, game, noop)
            assertEquals("India", game.original.readText())
            assertFalse(game.root.resolve(b).exists())
        }
    }

    @Test fun invalidOrMissingRootsNeverCreateGameDirectories() {
        val game = TestAssets(Game.GLOBAL)
        assertThrows(IllegalArgumentException::class.java) { game.inspect("Art/../../file.bnk") }
        assertThrows(IllegalArgumentException::class.java) { game.inspect("Art/example.exe") }
        val id = save("skin", "UI/item.unity3d")
        assertThrows(IllegalStateException::class.java) { library.applyGame(id, game.edition, game, noop) }
        assertThrows(IllegalStateException::class.java) { AssetDirectory(temp.root.resolve("missing")) }
        assertFalse(game.root.resolve("UI").exists())
    }

    @Test fun missingResourceTreeClearsWithoutRecreatingItOrEnablingWrites() {
        val game = TestAssets(Game.INDIA)
        val id = save("skin", a)
        library.applyGame(id, game.edition, game, noop)
        val art = game.root.resolve("Art")
        assertTrue(art.renameTo(game.root.resolve("Retired")))
        val tx = library.transactions(game.edition)
        assertEquals(listOf("Already missing  $a"), tx.restore(id, game, noop))
        assertTrue(tx.activeIds().isEmpty())
        assertThrows(IllegalStateException::class.java) { library.applyGame(id, game.edition, game, noop) }
        assertFalse(art.exists())
    }

    @Test fun suppliedArchivesRoundTripThroughGameFileBackend() {
        val samples = File("../sample_skins").listFiles().orEmpty()
        val names = listOf("Dyrroth", "Martis", "Selena")
        org.junit.Assume.assumeTrue(names.all { name -> samples.any { it.name.startsWith(name) } })
        val india = TestAssets(Game.INDIA)
        val global = TestAssets(Game.GLOBAL)
        for (game in listOf(india, global)) {
            game.root.resolve("UI").mkdirs()
            game.root.resolve("AstcInPack").mkdirs()
        }
        for (name in names) {
            val zip = samples.first { it.name.startsWith(name) }
            zip.inputStream().use { library.importZip(name, it, noop) }
        }
        val skins = library.list().associateBy { it.name }
        for (game in listOf(india, global)) {
            val tx = library.transactions(game.edition)
            val first = skins.getValue("Dyrroth").id
            val second = skins.getValue("Martis").id
            val third = skins.getValue("Selena").id
            library.applyGame(first, game.edition, game, noop)
            library.applyGame(second, game.edition, game, noop)
            val shared = listOf("Art/android/h/heroshow_ip03_add.unity3d",
                "AstcInPack/UI/android/Atlas_Hero_Head.unity3d", "UI/android/Atlas_Hero_Head.unity3d")
            val before = shared.map { game.root.resolve(it).sha256() }
            val warning = assertThrows(AssetConflict::class.java) {
                library.applyGame(third, game.edition, game, noop)
            }
            assertEquals(shared.toSet(), warning.paths.toSet())
            val result = library.applyGame(third, game.edition, game, noop, warning.paths)
            assertEquals(3, result.count { it.startsWith("Skipped conflict") })
            assertEquals(before, shared.map { game.root.resolve(it).sha256() })
            assertEquals(203, tx.restore(third, game, noop).size)
            assertEquals(before, shared.map { game.root.resolve(it).sha256() })
            assertEquals(67, tx.restore(first, game, noop).size)
            library.applyGame(third, game.edition, game, noop)
            assertEquals(260, tx.restore(null, game, noop).size)
            assertEquals(listOf(game.original), game.root.walk().filter { it.isFile }.toList())
        }
    }
}
