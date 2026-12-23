package com.example.drakegfx.storage

import java.io.File
import java.io.IOException
import java.nio.file.Files

internal val localMode: LocalMode? = LocalMode("Sandbox") { Sandbox(it.resolve("test")) }

private data class Change(val path: String, val installed: String, val original: String) {
    fun encode() = "$path\t$installed\t$original"

    companion object {
        fun decode(line: String): Change {
            val fields = line.split('\t')
            require(fields.size == 3 && packageId.matches(fields[1]) &&
                (fields[2] == "-" || packageId.matches(fields[2]))) { "Damaged backup record" }
            checkPath(fields[0])
            return Change(fields[0], fields[1], fields[2])
        }
    }
}

/**
 * Private, single-writer test workspace. A snapshot includes both assets and undo records.
 * Only complete snapshots are published. A process restart rolls back an interrupted swap
 * or discards the previous snapshot if publication already succeeded.
 */
internal class Sandbox(private val root: File) : LocalStore {
    private val current = root.resolve("current")
    private val previous = root.resolve("previous")
    private val next = root.resolve("next")

    private fun recover() {
        root.ensureDirectory()
        if (previous.exists()) {
            if (!current.exists()) previous.moveTo(current) else previous.clearPrivateTree()
        }
        next.clearPrivateTree()
        current.resolve("assets").ensureDirectory()
        current.resolve("records").ensureDirectory()
    }

    override fun active(): Set<String> {
        recover()
        return current.resolve("records").listFilesOrThrow().map {
            check(packageId.matches(it.name) && it.isDirectory) { "Unexpected restore record" }
            it.name
        }.toSet()
    }

    override fun appliedCount(id: String) = changes(id).size
    override fun ownedPaths() = active().flatMap { id -> changes(id).map { it.path } }

    private fun changes(id: String): List<Change> {
        val record = current.resolve("records/$id")
        val manifest = record.resolve("manifest")
        check(manifest.sha256() == record.resolve("checksum").readText()) { "Backup record changed" }
        return manifest.readLines().map(Change::decode)
            .also { check(it.isNotEmpty()) { "Empty backup record" } }
    }

    private fun transaction(edit: (File) -> List<String>): List<String> {
        try {
            // Do not follow symlinks or silently omit files from the replacement tree.
            current.walkTopDown().onFail { _, error -> throw error }.forEach { file ->
                val copy = next.resolve(file.relativeTo(current))
                check(!Files.isSymbolicLink(file.toPath())) { "Unexpected link in test workspace" }
                if (file.isDirectory) copy.ensureDirectory() else file.copyTo(copy)
            }
            val results = edit(next)
            current.moveTo(previous)
            next.moveTo(current)
            // A cleanup failure after publication must not be reported as a rollback.
            return if (previous.deleteRecursively()) results
                else results + "Cleanup pending • reopen to retry"
        } catch (error: Exception) {
            try {
                recover()
            } catch (recovery: Exception) {
                throw IOException("Recovery pending • ${recovery.message}", error)
            }
            throw error
        }
    }

    /** Optional fixture so a fresh install can exercise replacement and restoration. */
    fun seed(path: String): List<String> {
        checkPath(path)
        val records = active().flatMap { changes(it) }
        check(records.none { overlaps(path, it.path) }) { "Path in use by an applied skin • $path" }
        return transaction { stage ->
            val file = stage.resolve("assets/$path")
            file.parentFile!!.ensureDirectory()
            check(file.createNewFile()) { "A test original already exists • $path" }
            file.writeText("DrakeGFX sandbox original\n")
            listOf("Created test original • $path")
        }
    }

    override fun apply(id: String, archive: SkinArchive, progress: Progress,
                       approved: List<String>?): List<String> {
        val owned = active()
        require(packageId.matches(id) && id !in owned) { "Already applied" }
        val existing = owned.flatMap { changes(it) }
        val (assets, skipped) = archive.available(existing.map { it.path }, approved)
        if (assets.isEmpty()) return skipped
        return skipped + transaction { stage ->
            val record = stage.resolve("records/$id").ensureDirectory()
            val manifest = assets.mapIndexed { index, asset ->
                val path = asset.path
                progress(ProgressUpdate(Stage.INJECT, index, assets.size, path))
                atPath(path) {
                    val target = stage.resolve("assets/$path")
                    val original = if (target.exists()) {
                        check(target.isFile) { "Expected a file" }
                        val backup = target.copyTo(record.resolve("original/$path"))
                        target.sha256().also { check(backup.sha256() == it) { "Backup failed" } }
                    } else "-"
                    target.parentFile!!.ensureDirectory()
                    target.outputStream().use { archive.read(asset, it) }
                    Change(path, target.sha256(), original)
                }
            }
            val index = record.resolve("manifest")
            index.writeText(manifest.joinToString("\n") { it.encode() })
            record.resolve("checksum").writeText(index.sha256())
            manifest.map {
                if (it.original == "-") "Created  ${it.path}" else "Backed up and replaced  ${it.path}"
            }
        }
    }

    override fun restoreSelected(ids: Set<String>?, progress: Progress): List<String> {
        val records = active().selectForRestore(ids).associateWith { changes(it) }
        val total = records.values.sumOf { it.size }
        check(total > 0) { "Nothing to restore" }
        return transaction { stage ->
            val results = mutableListOf<String>()
            for ((key, entries) in records) {
                val record = stage.resolve("records/$key")
                for ((path, installed, original) in entries) {
                    progress(ProgressUpdate(Stage.RESTORE, results.size, total, path))
                    atPath(path) {
                        val target = stage.resolve("assets/$path")
                        val current = if (Files.notExists(target.toPath())) ABSENT else target.sha256()
                        val skip = restoreSkipReason(current, original, installed)
                        if (skip != null) {
                            results += "$skip  $path"
                        } else if (original == ABSENT) {
                            check(target.delete()) { "Could not remove test file" }
                            results += "Removed  $path"
                        } else {
                            val backup = record.resolve("original/$path")
                            check(backup.isFile && backup.sha256() == original) { "Backup changed" }
                            backup.copyTo(target, overwrite = true)
                            check(target.sha256() == original) { "Restore verification failed" }
                            results += "Restored  $path"
                        }
                    }
                }
                record.clearPrivateTree()
            }
            results
        }
    }

    private fun <T> atPath(path: String, operation: () -> T): T = try {
        operation()
    } catch (e: Exception) {
        throw IOException("$path — ${e.message}", e)
    }
}
