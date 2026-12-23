package com.example.drakegfx

import com.example.drakegfx.storage.DownloadCancelled
import com.example.drakegfx.storage.DownloadControl
import com.example.drakegfx.storage.DownloadStream
import com.example.drakegfx.storage.PackageLibrary
import com.example.drakegfx.storage.ProgressUpdate
import com.example.drakegfx.storage.Stage
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ProgressTest {
    // Exercise cancellation with an active private installation.
    @get:Rule val folder = TemporaryFolder()

    @Test fun cancellingAStalledReadDisconnectsAndRejectsLateData() {
        val control = DownloadControl()
        val started = CountDownLatch(1)
        val disconnected = CountDownLatch(1)
        control.attach { disconnected.countDown() }
        val stream = DownloadStream(object : InputStream() {
            override fun read(): Int {
                started.countDown()
                check(disconnected.await(5, TimeUnit.SECONDS))
                return 1
            }
        }, -1, control) { fail("Cancelled read reported progress") }
        val read = FutureTask { assertThrows(DownloadCancelled::class.java) { stream.read() } }
        Thread(read).start()
        assertTrue(started.await(5, TimeUnit.SECONDS))
        checkNotNull(control.requestCancel()).invoke()
        read.get(5, TimeUnit.SECONDS)
        assertNull(control.requestCancel())
        assertThrows(DownloadCancelled::class.java) { control.attach { fail("Unexpected redirect") } }
    }

    @Test fun cancelledImportDiscardsStagingPreservesAppliedSkinAndAllowsRetry() {
        fun zip(name: String) = ByteArrayOutputStream().also { buffer ->
            ZipOutputStream(buffer).use {
                it.putNextEntry(ZipEntry("Art/android/$name.unity3d"))
                it.write(name.toByteArray())
            }
        }.toByteArray()
        val library = PackageLibrary(folder.root)
        library.importZip("existing", zip("existing").inputStream(), {})
        val id = library.list().single().id
        library.apply(id, {})
        val bytes = zip("new")
        val control = DownloadControl()
        val input = DownloadStream(bytes.inputStream(), bytes.size, control) {
            // The last chunk has arrived, but EOF has not been accepted yet.
            checkNotNull(control.requestCancel()).invoke()
        }
        assertThrows(DownloadCancelled::class.java) {
            library.importZip("new", input, {}, pairing = { "hero:1:2" })
        }
        assertFalse(folder.root.resolve("incoming").exists())
        assertEquals(id, library.list().single().id)
        assertTrue(library.list().single().applied)
        val retry = DownloadControl()
        val complete = DownloadStream(bytes.inputStream(), bytes.size, retry) {
            if (it.stage == Stage.VERIFY) assertNull(retry.requestCancel())
        }
        library.importZip("new", complete, {}, pairing = { "hero:1:2" })
        assertNull(retry.requestCancel())
        assertEquals(2, library.list().size)
    }

    @Test fun downloadReportsActualBytesAndPercentWithoutOverflow() {
        val updates = mutableListOf<ProgressUpdate>()
        DownloadStream(ByteArray(2_000_000).inputStream(), 2_000_000) { updates += it }.use {
            val buffer = ByteArray(1_000_000)
            assertEquals(1_000_000, it.read(buffer))
            assertEquals(1_000_000, it.read(buffer))
            assertEquals(-1, it.read(buffer))
        }
        assertEquals(listOf(50, 100), updates.filter { it.stage == Stage.DOWNLOAD }.map { it.percent })
        assertEquals("%.2f MB / %.2f MB".format(1.0, 2.0), updates.first().detail())
        assertEquals(75, ProgressUpdate(Stage.DOWNLOAD, 150_000_000, 200_000_000).percent)
    }

    @Test fun unknownLengthKeepsReceivedBytesWithoutGuessingATotal() {
        val updates = mutableListOf<ProgressUpdate>()
        DownloadStream(ByteArray(500_000).inputStream(), -1) { updates += it }.use { it.readBytes() }
        val last = updates.last { it.stage == Stage.DOWNLOAD }
        assertEquals("%.2f MB downloaded".format(0.5), last.detail())
        assertNull(last.fraction)
        assertNull(last.percent)
    }

    @Test fun truncatedStreamStillFails() {
        val input = DownloadStream(byteArrayOf(1).inputStream(), 2) {}
        assertThrows(IllegalStateException::class.java) { input.use { it.readBytes() } }
    }
}
