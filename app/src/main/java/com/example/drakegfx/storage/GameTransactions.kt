package com.example.drakegfx.storage

import java.io.File
import java.io.IOException

private data class Resource(val path: String, val original: String, val applied: String, val dir: File) {
    fun bytes(hash: String): File? = when (hash) {
        ABSENT -> null
        original -> dir.resolve("original")
        applied -> dir.resolve("skin")
        else -> error("Unknown resource hash")
    }

    init {
        checkAsset(path)
        require(packageId.matches(applied) && (original == ABSENT || packageId.matches(original)))
    }

    fun verify() {
        for (hash in listOf(original, applied)) {
            val file = bytes(hash) ?: continue
            check(file.sha256() == hash) { "Damaged private copy • $path" }
        }
    }
}

/**
 * One private journal per installation. Never rename or recursively remove a game directory.
 * The pending folder exists from before the first write until the commit rename.
 */
internal class GameTransactions(private val root: File) {
    private val active = root.resolve("active")
    private val staging = root.resolve("staging")
    private val pending = root.resolve("pending")
    private val restored = root.resolve("restored")

    val needsRecovery get() = pending.exists()

    private fun ids(dir: File): List<String> = dir.resolve("ids").readLines().also { ids ->
        require(ids.isNotEmpty() && ids.all { packageId.matches(it) })
    }

    fun activeIds(): Set<String> {
        if (restored.exists()) {
            ids(restored).forEach { active.resolve(it).clearPrivateTree() }
            restored.moveTo(root.resolve("discard"))
        }
        root.resolve("discard").clearPrivateTree()
        staging.clearPrivateTree()
        return active.ensureDirectory().listFilesOrThrow().map {
            require(packageId.matches(it.name))
            it.name
        }.toSet()
    }

    fun owns(id: String) = id in activeIds() || (needsRecovery && id in ids(pending))

    fun appliedCount(id: String) = records(active.resolve(id)).size
    fun ownedPaths() = activeIds().flatMap { id -> records(active.resolve(id)).map { it.path } }

    private fun records(dir: File): List<Resource> {
        val manifest = dir.resolve("manifest")
        check(manifest.sha256() == dir.resolve("checksum").readText()) { "Damaged game backup record" }
        return manifest.readLines().mapIndexed { index, line ->
            val (path, original, applied) = line.split('\t')
            Resource(path, original, applied, dir.resolve(index.toString()))
        }.also { check(it.isNotEmpty()) }
    }

    fun apply(id: String, archive: SkinArchive, game: GameAssets, progress: Progress,
              approved: List<String>? = null): List<String> {
        check(!needsRecovery) { "Recover the interrupted operation first" }
        val saved = activeIds()
        require(packageId.matches(id) && id !in saved) { "Already applied" }
        val owned = saved.flatMap { records(active.resolve(it)) }
        val (assets, skipped) = archive.available(owned.map { it.path }, approved)
        if (assets.isEmpty()) return skipped
        staging.ensureDirectory().resolve("ids").writeText(id)
        val lines = assets.mapIndexed { index, asset ->
            progress(ProgressUpdate(Stage.BACKUP, index, assets.size * 2, asset.path))
            val dir = staging.resolve(index.toString()).ensureDirectory()
            val skin = dir.resolve("skin")
            skin.outputStream().use { archive.read(asset, it) }
            val original = game.inspect(asset.path, dir.resolve("original"))
            "${asset.path}\t$original\t${skin.sha256()}"
        }
        val manifest = staging.resolve("manifest")
        manifest.writeText(lines.joinToString("\n"))
        staging.resolve("checksum").writeText(manifest.sha256())
        records(staging).forEach { it.verify() }
        return skipped + publish(game, progress, applying = true)
    }

    fun restore(id: String?, game: GameAssets, progress: Progress) =
        restoreSelected(id?.let { setOf(it) }, game, progress)

    fun restoreSelected(ids: Set<String>?, game: GameAssets, progress: Progress): List<String> {
        check(!needsRecovery) { "Recover the interrupted operation first" }
        val selected = activeIds().selectForRestore(ids)
        val entries = selected.flatMap { records(active.resolve(it)) }
        val verified = mutableSetOf<String>()
        entries.forEachIndexed { i, item ->
            progress(ProgressUpdate(Stage.CHECK, i, entries.size * 2, item.path))
            if (restoreSkipReason(game.inspect(item.path), item.original, item.applied) == null) {
                item.verify()
                verified.add(item.path)
            }
        }
        staging.ensureDirectory().resolve("ids").writeText(selected.joinToString("\n"))
        return publish(game, progress, applying = false, verifiedForRestore = verified)
    }

    private fun entries(applying: Boolean) = if (applying) records(pending)
        else ids(pending).flatMap { records(active.resolve(it)) }

    private fun publish(
        game: GameAssets, progress: Progress, applying: Boolean,
        verifiedForRestore: Set<String> = emptySet()
    ): List<String> {
        staging.resolve("mode").writeText(if (applying) "apply" else "restore")
        staging.resolve("started").createNewFile()
        staging.moveTo(pending)
        var path = ""
        try {
            val items = entries(applying)
            val results = items.mapIndexed { index, item ->
                path = item.path
                progress(ProgressUpdate(if (applying) Stage.INJECT else Stage.RESTORE,
                    items.size + index, items.size * 2, path))
                val before = if (applying) item.original else item.applied
                val after = if (applying) item.applied else item.original
                if (!applying) {
                    val skip = restoreSkipReason(game.inspect(path), item.original, item.applied)
                    if (skip != null) {
                        // Keep journal indices aligned. Rollback must never reapply a skipped skin.
                        pending.resolve("started").appendBytes(byteArrayOf(0))
                        return@mapIndexed "$skip  $path"
                    }
                    check(path in verifiedForRestore) { "Skin reappeared during restore. Retry." }
                }
                // Persist intent before IPC. A disconnect can happen after the rename but before reply.
                pending.resolve("started").appendBytes(byteArrayOf(1))
                if (before != after) game.replace(path, before, after, item.bytes(after))
                check(game.inspect(path) == after) { "Verification failed" }
                when {
                    before == after -> "Unchanged  $path"
                    after == ABSENT -> "Removed  $path"
                    !applying -> "Restored  $path"
                    before == ABSENT -> "Created  $path"
                    else -> "Backed up and replaced  $path"
                }
            }
            pending.moveTo(if (applying) active.resolve(ids(pending).single()) else restored)
            return results
        } catch (failure: Exception) {
            val result = try {
                recover(game)
                "Rolled back"
            } catch (rollback: Exception) {
                "Recovery required • ${rollback.message}"
            }
            throw IOException("$result\n$path • ${failure.message}", failure)
        }
    }

    fun recover(game: GameAssets): List<String> {
        check(needsRecovery) { "No interrupted operation" }
        val applying = when (pending.resolve("mode").readText()) {
            "apply" -> true
            "restore" -> false
            else -> error("Unrecognized recovery journal")
        }
        val started = pending.resolve("started")
        check(started.isFile)
        val items = entries(applying)
        check(started.length() <= items.size)
        val errors = mutableListOf<String>()
        val preserved = mutableListOf<String>()
        val flags = started.readBytes()
        for (index in flags.indices.reversed()) {
            if (flags[index] == 0.toByte()) continue
            val item = items[index]
            try {
                val before = if (applying) item.original else item.applied
                val after = if (applying) item.applied else item.original
                val current = game.inspect(item.path)
                if (current == before) continue
                // Restore rollback leaves the active record in place for a fresh restore.
                // Never put a skin back over an update that arrived while disconnected.
                if (!applying && current != after) {
                    val reason = checkNotNull(restoreSkipReason(current, item.original, item.applied))
                    preserved += "$reason  ${item.path}"
                    continue
                }
                check(current == after) { "Resource changed outside DrakeGFX" }
                item.verify()
                game.replace(item.path, after, before, item.bytes(before))
                check(game.inspect(item.path) == before) { "Rollback verification failed" }
            } catch (error: Exception) {
                errors += "${item.path} • ${error.message}"
            }
        }
        check(errors.isEmpty()) { errors.joinToString("\n") }
        pending.moveTo(root.resolve("discard"))
        return listOf("Previous game files recovered") + preserved
    }
}
