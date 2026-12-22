package com.example.drakegfx.storage

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

internal enum class Game(val label: String, val appId: String) {
    INDIA("India", "com.mobiin.gp"),
    GLOBAL("Global", "com.mobile.legends");

    val destination get() = "/storage/emulated/0/Android/data/$appId/files/dragon2017/assets"
}

internal const val ABSENT = "-"

/** Only undo bytes we still own. An inspection error must never count as a missing file. */
internal fun restoreSkipReason(current: String, original: String, applied: String): String? {
    require(current == ABSENT || packageId.matches(current)) { "Invalid resource hash" }
    return when (current) {
        original -> "Already original"
        applied -> null
        ABSENT -> "Already missing"
        else -> "Kept external change"
    }
}

internal interface GameAssets {
    /** Return the original hash, optionally backing up its bytes. */
    fun inspect(path: String, backup: File? = null): String
    fun replace(path: String, expected: String, desired: String, source: File?)
}

/** Runs on the Shizuku side. All file names are revalidated across the IPC boundary. */
internal class AssetDirectory(private val base: File) {
    init {
        check(base.isDirectory && base.canonicalFile == base.absoluteFile &&
            base.canRead() && base.canWrite()) { "Cannot access the existing assets folder • $base" }
    }

    private fun findTarget(path: String): File? {
        checkAsset(path)
        val root = path.substringBefore('/')
        val matches = base.listFilesOrThrow().filter { it.name.equals(root, ignoreCase = true) }
        if (matches.isEmpty()) return null
        check(matches.size == 1 && matches.single().isDirectory) { "Invalid or ambiguous resource folder • $root" }
        val folder = matches.single()
        var file = folder
        for (part in path.substringAfter('/').split('/')) {
            check(!Files.isSymbolicLink(file.toPath())) { "Unexpected resource link" }
            file = file.resolve(part)
        }
        check(!Files.isSymbolicLink(file.toPath()) && file.canonicalFile == file.absoluteFile) {
            "Unsafe resource path • $path"
        }
        return file
    }

    private fun target(path: String) = checkNotNull(findTarget(path)) {
        "Missing resource folder • ${path.substringBefore('/')}"
    }

    private fun digest(file: File, output: OutputStream? = null): String {
        if (Files.notExists(file.toPath(), NOFOLLOW_LINKS)) return ABSENT
        check(file.isFile) { "Cannot inspect ${file.name}" }
        return file.inputStream().use { it.hashAndCopy(output) }
    }

    fun read(path: String, output: OutputStream?): String {
        // An update can retire a resource tree. Backups and writes still require that tree.
        if (output != null) return digest(target(path), output)
        val file = findTarget(path) ?: return ABSENT
        return digest(file)
    }

    fun write(path: String, expected: String, desired: String, input: InputStream?) {
        require(expected == ABSENT || packageId.matches(expected))
        val file = target(path)
        check(digest(file) == expected) { "Resource changed • $path" }
        if (desired == ABSENT) {
            require(expected != ABSENT && input == null)
            Files.delete(file.toPath())
            return
        }
        require(packageId.matches(desired) && input != null)
        val parent = file.parentFile!!.ensureDirectory()
        val temp = File.createTempFile(".drake-", ".tmp", parent)
        try {
            temp.outputStream().use {
                check(input.hashAndCopy(it) == desired) { "Transfer failed • $path" }
                it.fd.sync()
            }
            check(temp.sha256() == desired && digest(target(path)) == expected) { "Resource changed • $path" }
            Files.move(temp.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }
}
