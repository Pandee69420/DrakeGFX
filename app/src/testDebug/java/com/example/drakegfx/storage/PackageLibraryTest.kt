package com.example.drakegfx.storage

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PackageLibraryTest {
    @get:Rule val temp = TemporaryFolder()
    private val library get() = PackageLibrary(temp.root)
    private val tree get() = temp.root.resolve("test/current")
    private val assets get() = tree.resolve("assets")
    private val noop: Progress = {}
    private val a = "Art/android/model.unity3d"
    private val b = "Audio/android/music.bnk"

    @Test fun rejectBadDownloadsBeforeSavingAndRetryAnotherSource() {
        val valid = zip(a)
        val digest = valid.inputStream().hashAndCopy()
        assertThrows(IllegalArgumentException::class.java) {
            library.importZip("changed", zip(b).inputStream(), noop, digest)
        }
        assertThrows(IOException::class.java) {
            library.importZip("bad", "not a zip".byteInputStream(), noop)
        }
        assertTrue(library.list().isEmpty())
        library.importZip("other", valid.inputStream(), noop, digest)
        assertTrue(library.hasValid(digest))
        library.delete(digest)
        assertFalse(library.hasValid(digest))
    }

    private fun zip(vararg paths: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            for (path in paths) {
                zip.putNextEntry(ZipEntry(path))
                zip.write("skin".toByteArray())
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    private fun save(name: String, vararg paths: String): String {
        library.importZip(name, zip(*paths).inputStream(), noop)
        return library.list().single { it.name == name }.id
    }

    private fun seed(path: String, contents: String): File {
        val file = assets.resolve(path)
        file.parentFile!!.mkdirs()
        file.writeText(contents)
        return file
    }

    @Test fun roundTripWithOriginalUnrelatedFileDedupAndIndependentRestore() {
        val original = seed(a, "original")
        val unrelated = seed("keep.txt", "safe")
        val wrapper = "label/com.mobile.legends/files/dragon2017/assets/"
        val bytes = zip(wrapper + a)
        library.importZip("one", bytes.inputStream(), noop)
        library.importZip("duplicate", bytes.inputStream(), noop)
        val first = library.list().single().id
        val second = save("two", b)
        library.apply(first, noop)
        library.apply(second, noop)
        assertTrue(library.list().all { it.applied })
        assertEquals("skin", original.readText())
        assertThrows(IllegalStateException::class.java) { library.delete(first) }
        library.restore(first, noop)
        assertEquals("original", original.readText())
        assertTrue(assets.resolve(b).exists())
        library.delete(first)
        library.restore(null, noop)
        assertFalse(assets.resolve(b).exists())
        assertEquals("safe", unrelated.readText())
        assertFalse(library.list().single().applied)
    }

    @Test fun backupFixtureIsNeverOverwrittenAndCorruptBackupsBlockRestore() {
        val id = save("a", a, b)
        val sandbox = Sandbox(temp.root.resolve("test"))
        sandbox.seed(a)
        val original = assets.resolve(a).readText()
        assertThrows(IllegalStateException::class.java) { sandbox.seed(a) }
        assertTrue(library.apply(id, noop).first().startsWith("Backed up"))
        assertThrows(IllegalStateException::class.java) { sandbox.seed(a) }
        val record = tree.resolve("records/$id")
        record.resolve("original/$a").writeText("broken")
        assertThrows(IOException::class.java) { library.restore(id, noop) }
        assertEquals("skin", assets.resolve(a).readText())
        record.resolve("original/$a").writeText(original)
        library.restore(id, noop)
        assertEquals(original, assets.resolve(a).readText())
    }

    @Test fun rejectsInvalidPathsAndLayoutsBeforePublishing() {
        for (bad in listOf("../evil", "/Art/a.bnk", "Art/../../evil.bnk", "Art\\a.bnk",
            "Art/a.exe", "C:/Art/a.bnk", "Art//a.bnk", a.uppercase(), "$a/sub.bnk",
            "com.mobile.legends/files/dragon2017/assets/$a")) {
            assertThrows(bad, IllegalArgumentException::class.java) { save("bad", a, bad) }
        }
        assertTrue(library.list().isEmpty())
    }

    @Test fun mixedWrappersAndNestedUiPreserveOnlyResourcePaths() {
        val nested = "AstcInPack/UI/android/item.unity3d"
        val id = save("mixed", "Creator (v2)/Android/data/com.mobile.legends/files/dragon2017/assets/$a",
            "dragon2017/$b", "More [HD]/$nested", "UI/android/item.unity3d", "readme.txt")
        assertEquals(4, library.apply(id, noop).size)
        assertEquals(setOf(a, b, nested, "UI/android/item.unity3d"),
            assets.walk().filter { it.isFile }.map { it.relativeTo(assets).invariantSeparatorsPath }.toSet())
        assertThrows(IllegalArgumentException::class.java) { save("empty", "readme.txt") }
    }

    @Test fun tamperedArchiveIsRejected() {
        val id = save("a", a)
        temp.root.resolve("packages/$id/skin.zip").appendText("changed")
        assertThrows(IllegalStateException::class.java) { library.apply(id, noop) }
        assertFalse(assets.resolve(a).exists())
    }

    @Test fun overlappingPathsAndEditsAreProtected() {
        val first = save("a", a, b)
        val other = save("b", a.uppercase())
        library.apply(first, noop)
        assertThrows(IllegalArgumentException::class.java) { library.apply(other, noop) }
        assets.resolve(b).writeText("external")
        val results = library.restore(null, noop)
        assertTrue("Kept external change  $b" in results)
        assertFalse(assets.resolve(a).exists())
        assertEquals("external", assets.resolve(b).readText())
        assertFalse(library.list().single { it.id == first }.applied)
    }

    @Test fun missingAndAlreadyRestoredAssetsReleaseSandboxOwnership() {
        val original = seed(a, "old version")
        val id = save("skin", a, b)
        library.apply(id, noop)
        assertTrue(original.delete())
        assertTrue(assets.resolve(b).delete())
        assertEquals(listOf("Already missing  $a", "Already original  $b"), library.restore(id, noop))
        assertFalse(original.exists())
        assertFalse(library.list().single().applied)
        library.apply(id, noop)
        library.restore(id, noop)
        assertFalse(original.exists())
    }

    @Test fun interruptedApplyAndRestoreLeaveSnapshotIntact() {
        val original = seed(a, "original")
        val id = save("a", a, b)
        val fail: Progress = { if (it.done == 1) throw IOException("interrupted") }
        assertThrows(IOException::class.java) { library.apply(id, fail) }
        assertEquals("original", original.readText())
        assertFalse(library.list().single().applied)
        library.apply(id, noop)
        assertThrows(IOException::class.java) { library.restore(null, fail) }
        assertEquals("skin", original.readText())
        tree.moveTo(tree.parentFile!!.resolve("previous"))
        seedInNext()
        assertTrue(library.list().single().applied)
        assertFalse(assets.resolve("partial").exists())
        library.restore(null, noop)
        assertEquals("original", original.readText())
    }

    private fun seedInNext() {
        val partial = temp.root.resolve("test/next/assets/partial")
        partial.parentFile!!.mkdirs()
        partial.writeText("incomplete")
    }

    @Test fun suppliedArchivesValidateAndExerciseRealConflicts() {
        val samples = File("../sample_skins").listFiles()?.filter { it.extension == "zip" }.orEmpty()
        assumeTrue(listOf("Basic", "Martis", "Dyrroth", "Selena").all { prefix ->
            samples.any { it.name.startsWith(prefix) }
        })
        fun import(prefix: String) {
            val sample = samples.first { it.name.startsWith(prefix) }
            sample.inputStream().use { library.importZip(prefix, it, noop) }
        }
        assertThrows(IOException::class.java) { import("Basic") }
        import("Martis")
        import("Dyrroth")
        import("Selena")
        val saved = library.list().associateBy { it.name }
        assertEquals(mapOf("Martis" to 54, "Dyrroth" to 67, "Selena" to 206), saved.mapValues { it.value.count })
        val martis = saved.getValue("Martis").id
        val dyrroth = saved.getValue("Dyrroth").id
        val selena = saved.getValue("Selena").id
        library.apply(martis, noop)
        library.apply(dyrroth, noop)
        val warning = assertThrows(AssetConflict::class.java) { library.apply(selena, noop) }
        assertEquals(3, library.apply(selena, noop, warning.paths).count { it.startsWith("Skipped conflict") })
        library.restore(dyrroth, noop)
        assertEquals(257, library.restore(null, noop).size)
        library.apply(selena, noop)
        val reverse = assertThrows(AssetConflict::class.java) { library.apply(dyrroth, noop) }
        val report = library.apply(dyrroth, noop, reverse.paths)
        assertEquals(3, report.count { it.startsWith("Skipped conflict") })
        assertEquals(64, library.restore(dyrroth, noop).size)
        assertEquals(206, library.restore(selena, noop).size)
        assertFalse(assets.walk().any { it.isFile })
    }
}
