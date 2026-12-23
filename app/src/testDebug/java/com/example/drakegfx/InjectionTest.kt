package com.example.drakegfx

import com.example.drakegfx.storage.PackageLibrary
import com.example.drakegfx.storage.Game
import com.example.drakegfx.storage.initialGame
import com.example.drakegfx.storage.canModify
import com.example.drakegfx.storage.Progress
import com.example.drakegfx.storage.ProgressUpdate
import com.example.drakegfx.storage.Stage
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class InjectionTest {
    @Test fun debugDefaultsToPrivateStorageEvenWithOneGameInstalled() {
        val games = setOf(Game.INDIA)
        assertNull(initialGame(null, games))
        assertTrue(canModify(null, games, false))
        assertEquals(Game.INDIA, initialGame(Game.INDIA.appId, games))
        assertFalse(canModify(Game.INDIA, games, false))
    }

    @get:Rule val folder = TemporaryFolder()
    private val library by lazy { PackageLibrary(folder.root) }
    private val injector by lazy { Injection(library, null) }
    private val progress: Progress = {}
    private val a = Selection(Pairing("a", "1", "2"), "First")
    private val b = Selection(Pairing("b", "1", "2"), "Second")

    private fun save(item: Selection?, vararg names: String): String {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            names.forEach {
                zip.putNextEntry(ZipEntry("wrapper/Art/android/$it.unity3d"))
                zip.write(it.toByteArray())
                zip.closeEntry()
            }
        }
        var id = ""
        library.importZip("test.zip", bytes.toByteArray().inputStream(), progress,
            pairing = item?.let { selection -> { _: String -> selection.pair.key } }) { id = it }
        return id
    }

    @Test fun downloadedCountIncludesAppliedFavoritesAndExcludesUnrelatedZips() {
        val favorites = listOf(a, b) + (1..5).map { Selection(Pairing("hero$it", "1", "2"), "Missing") }
        save(null, "unassigned")
        assertEquals(0, favorites.downloaded(library.list()).size)
        save(a, "first")
        save(b, "second")
        injector.run(prepare(a, b), null, progress)
        val skins = library.list()
        assertEquals(2, skins.count { it.applied })
        assertEquals(listOf(a, b), favorites.downloaded(skins))
    }

    @Test fun libraryResolvesAllPairingsAndCustomZipsForTheSamePreview() {
        val default = Look("1", "Original", "Default", "original.webp")
        val target = Look("2", "Special", "Epic", "special.webp")
        val hero = Hero("a", "Hero", "", emptyList(), "", "", "", listOf(default, target))
        val id = save(a, "saved")
        val custom = Pairing("a", "custom", id)
        library.associate(id, custom.key)
        val entries = library.list().single().entries(listOf(hero))
        assertEquals(setOf(a.pair, custom), entries.map { it.pair }.toSet())
        assertEquals(target, entries.single { it.pair == a.pair }.to)
        assertNull(entries.single { it.pair == custom }.from)
        assertTrue(entries.all { it.selection().saved(library.list())?.id == id })
    }

    @Test fun favoritesRestoreOnlyDistinctAppliedPairings() {
        val first = save(a, "first")
        library.associate(first, b.pair.key)
        val other = save(Selection(Pairing("a", "2", "3"), "Other pairing"), "other")
        val customId = save(null, "custom")
        val custom = Selection(Pairing("c", "custom", customId), "Custom")
        library.associate(customId, custom.pair.key)
        val items = listOf(a, b, custom, Selection(Pairing("d", "1", "2"), "Missing"))
        library.apply(other, progress)
        assertTrue(items.appliedIds(library.list()).isEmpty())
        assertThrows(IllegalStateException::class.java) { library.restoreSelected(emptySet(), progress) }
        library.apply(first, progress)
        library.apply(customId, progress)
        val ids = items.appliedIds(library.list())
        assertEquals(setOf(first, customId), ids)
        library.restoreSelected(ids, progress)
        assertEquals(other, library.list().single { it.applied }.id)
        assertTrue(items.appliedIds(library.list()).isEmpty())
    }

    @Test fun duplicatesRequireDeletionEvenAfterRestart() {
        val first = save(a, "original")
        assertEquals(first, a.saved(PackageLibrary(folder.root).list())?.id)
        assertThrows(IllegalStateException::class.java) { save(a, "alternative") }
        assertEquals(first, library.list().single().id)
        library.delete(first)
        assertNotEquals(first, save(a, "alternative"))
    }

    @Test fun unassignedArchiveNeedsHeroBeforeInjection() {
        val id = save(null, "custom")
        val custom = Selection(Pairing("a", "custom", id), "Custom")
        assertTrue(prepare(custom).steps.isEmpty())
        library.associate(id, custom.pair.key)
        assertEquals(id, prepare(custom).steps.single().id)
    }

    private fun prepare(vararg items: Selection) =
        injector.prepare(items.toList(), progress)

    @Test fun sameHeroRequiresReviewAcrossStartingSkinsEvenWithoutFileConflicts() {
        val old = save(a, "previous")
        val next = Selection(Pairing("a", "3", "4"), "New skin")
        save(next, "next")
        save(b, "unrelated")
        library.apply(old, progress)
        val plan = prepare(b, next)
        assertTrue(plan.warnings.isEmpty())
        assertTrue(plan.needsReview(autoSkip = true))
        assertTrue(plan.needsReview(autoSkip = false))
        assertTrue(plan.heroWarnings.single().contains(next.label))
        assertEquals(old, library.list().single { it.applied }.id)
        assertFalse(prepare(a, b).needsReview(autoSkip = false))
        assertFalse(Injection(library, Game.INDIA).prepare(listOf(next), progress).needsReview(false))
        injector.run(plan, null, progress)
        assertEquals(3, library.list().count { it.applied })
    }

    @Test fun customHeroWarningSurvivesAutoSkipButCompletelyBlockedSkinsCannotInject() {
        val customId = save(null, "shared")
        val custom = Pairing("a", "custom", customId)
        library.associate(customId, custom.key)
        save(a, "shared", "new")
        val blocked = Selection(Pairing("a", "2", "4"), "Blocked")
        save(blocked, "new")
        library.apply(customId, progress)
        val partial = prepare(a)
        assertTrue(partial.needsReview(true))
        assertEquals(1, partial.warnings.size)
        assertEquals(customId, a.pair.appliedFavoriteToReplace(custom, library.list())?.id)
        assertNull(custom.appliedFavoriteToReplace(custom, library.list()))
        assertNull(b.pair.appliedFavoriteToReplace(custom, library.list()))
        injector.run(partial, null, progress)
        val full = prepare(blocked)
        assertTrue(full.steps.isEmpty())
        assertFalse(full.needsReview(true))
        assertTrue(full.needsReview(false))
    }

    @Test fun bulkProgressTracksSavedSkinsAndFiles() {
        save(a, "one", "two")
        save(b, "three")
        val updates = mutableListOf<ProgressUpdate>()
        val plan = injector.prepare(listOf(a, b)) { updates += it }
        assertTrue(updates.all { it.stage == Stage.CHECK })
        assertEquals("2/2 • Second", updates.last().skin)
        updates.clear()
        injector.run(plan, null) { updates += it }
        val files = updates.filter { it.path.isNotEmpty() }
        assertEquals(listOf(0, 25, 50), files.map { it.percent })
        assertEquals(listOf("one.unity3d", "two.unity3d", "three.unity3d"), files.map { it.detail() })
        assertEquals(100, updates.last().percent)
        updates.clear()
        library.restore(null) { updates += it }
        assertTrue(updates.all { it.stage == Stage.RESTORE })
        assertEquals(files.map { it.path }.toSet(), updates.map { it.path }.toSet())
    }

    @Test fun everyConflictUsesTheSamePreferenceAndNeverOwnsTheSameFileTwice() {
        val shared = "h/heroshow_ip03_add"
        save(a, shared, "a")
        val second = save(b, shared.uppercase(), "b")
        val plan = prepare(a, b)
        assertTrue(plan.needsReview(autoSkip = false))
        assertFalse(plan.needsReview(autoSkip = true))
        val results = injector.run(plan, null, progress)
        assertTrue(LibraryState(operation = "Inject", report = results).attention().isEmpty())
        assertEquals(1, library.restore(second, progress).size)
        assertEquals(1, prepare(b).warnings.single().conflicts.size)
        val only = Selection(Pairing("c", "1", "2"), "Shared only")
        save(only, shared)
        val full = prepare(only)
        assertTrue(full.steps.isEmpty())
        assertTrue(full.needsReview(autoSkip = false))
        assertFalse(full.needsReview(autoSkip = true))
        assertTrue(LibraryState(operation = "Inject", report = full.notes).attention().isEmpty())
        assertFalse(only.saved(library.list())!!.applied)
    }

    @Test fun bulkChecksBeforeWritingAndRestoresIndependently() {
        val first = save(a, "shared", "h/heroshow_ip03_add", "a")
        save(b, "shared", "h/heroshow_ip03_add", "b")
        val plan = prepare(a, b)
        assertEquals(listOf("Art/android/shared.unity3d", "Art/android/h/heroshow_ip03_add.unity3d"),
            plan.warnings.single().conflicts)
        assertTrue(library.list().none { it.applied })
        injector.run(plan, null, progress)
        assertTrue(library.list().all { it.applied })
        assertEquals(2, b.saved(library.list())?.skipped)
        assertTrue(prepare(a, b).steps.isEmpty())
        library.restore(first, progress)
        assertTrue(b.saved(library.list())!!.applied)
        library.restore(null, progress)
        assertTrue(library.ownedPaths(null).isEmpty())
    }

    @Test fun missingSelectionsCannotDownloadOrInjectEvenIfTheLibraryChanges() {
        val first = save(a, "one")
        val second = save(b, "two")
        val batch = listOf(a, b).downloaded(library.list())
        library.delete(second)
        val plan = injector.prepare(batch, progress)
        assertEquals(first, plan.steps.single().id)
        assertTrue(plan.notes.single().contains("Download this skin first"))
        injector.run(plan, null, progress)
        assertTrue(library.list().single().applied)
        assertNull(b.saved(library.list()))
    }

    @Test fun routineActionsAreQuietButSkippedAndFailedSkinsRemainVisible() {
        val deleted = LibraryState(operation = "Delete", report = listOf("Removed the saved ZIP"))
        assertTrue(deleted.attention().isEmpty())
        assertEquals("Download deleted", deleted.successMessage())
        val applied = LibraryState(operation = "Inject",
            report = listOf("Injected • First", "Already applied • Second", "File details", "Created  Art/file"))
        assertTrue(applied.attention().isEmpty())
        assertEquals("Skin applied", applied.successMessage())
        val skipped = "Skipped • Third\nNo source"
        assertEquals(listOf(skipped), applied.copy(report = listOf(skipped) + applied.report).attention())
        assertEquals(listOf("Could not delete"), deleted.copy(failed = true, report = listOf("Could not delete")).attention())
    }

    @Test fun restoreFeedbackDistinguishesClearedStateFromFileChanges() {
        val stale = LibraryState(operation = "Restore", report = listOf("Kept external change  Art/a.bnk"))
        assertTrue(stale.successMessage().startsWith("Applied status cleared"))
        val mixed = stale.copy(report = stale.report + "Removed  Audio/b.bnk")
        assertTrue(mixed.successMessage().contains("External changes preserved"))
        assertEquals("Restored successfully", stale.copy(report = listOf("Restored  Art/a.bnk")).successMessage())
    }

    @Test fun sfileNavigationChecksDomainBoundaries() {
        assertTrue(isSFileHost("sfile.co"))
        assertTrue(isSFileHost("www.sfile.mobi"))
        assertFalse(isSFileHost("sfile.co.example.org"))
        assertFalse(isSFileHost("notsfile.co"))
    }

    @Test fun browserRejectsLocalFilesAndNonZipPages() {
        listOf("file:///sdcard/test.zip", "http://example.org", "https://user@example.org",
            "javascript:alert(1)", "content://test").forEach { assertNull(webAddress(it)) }
        assertNotNull(webAddress("https://example.org/file.zip"))
        assertTrue(zipCandidate("test.ZIP", null))
        assertTrue(zipCandidate("test", "application/zip"))
        assertFalse(zipCandidate("test.html", "text/html"))
    }
}
