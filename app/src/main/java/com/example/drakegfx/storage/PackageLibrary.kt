package com.example.drakegfx.storage

import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE

internal fun File.ensureDirectory() = apply {
    check(isDirectory || mkdirs()) { "Cannot create $name" }
}

internal fun File.moveTo(destination: File) {
    check(!destination.exists()) { "Already exists: ${destination.name}" }
    Files.move(toPath(), destination.toPath(), ATOMIC_MOVE)
}

internal fun File.clearPrivateTree() {
    check(!exists() || deleteRecursively()) { "Cannot clean up $name" }
}

internal val packageId = Regex("[0-9a-f]{64}")

internal data class LocalSkin(
    val id: String,
    val name: String,
    val count: Int,
    val bytes: Long,
    val applied: Boolean,
    val skipped: Int = 0,
    val savedAt: Long = 0,
    val pairings: Set<String> = emptySet()
)

/** Called serially on the IO dispatcher. Names from document providers are display-only. */
internal class PackageLibrary(private val root: File) {
    private val packages = root.resolve("packages")
    private val incoming = root.resolve("incoming")
    private val local = localMode?.open?.invoke(root)
    private fun requireLocal() = checkNotNull(local) { "Select a game edition in Settings." }
    fun transactions(game: Game) = GameTransactions(root.resolve("installations/${game.appId}"))
    private fun directory(id: String): File {
        require(packageId.matches(id))
        return packages.resolve(id)
    }

    fun list(game: Game? = null): List<LocalSkin> {
        incoming.clearPrivateTree()
        val active = if (game == null) local?.active().orEmpty() else transactions(game).activeIds()
        return packages.ensureDirectory().listFilesOrThrow().map { dir ->
            require(packageId.matches(dir.name))
            val info = dir.resolve("info").readLines()
            val count = info[1].toInt()
            val applied = dir.name in active
            val skipped = when {
                !applied -> 0
                game == null -> count - requireLocal().appliedCount(dir.name)
                else -> count - transactions(game).appliedCount(dir.name)
            }
            val pairs = dir.resolve("pairings")
            LocalSkin(dir.name, info[0], count, dir.resolve("skin.zip").length(), applied, skipped,
                dir.resolve("info").lastModified(), if (pairs.isFile) pairs.readLines().toSet() else emptySet())
        }.sortedBy { it.name.lowercase() }
    }

    fun hasValid(id: String): Boolean {
        val file = directory(id).resolve("skin.zip")
        return file.isFile && file.sha256() == id
    }

    private fun checkPairing(id: String, key: String) {
        require(key.isNotBlank() && key.none(Char::isISOControl))
        check(packages.listFilesOrThrow().none {
            val other = it.resolve("pairings")
            it.name != id && other.isFile && key in other.readLines()
        }) { "Already downloaded. Delete the existing copy to switch sources." }
    }

    fun associate(id: String, key: String) {
        checkPairing(id, key)
        val file = directory(id).resolve("pairings")
        if (!file.exists() || key !in file.readLines()) file.appendText("$key\n")
    }

    fun paths(id: String) = openVerified(id).use { archive -> archive.plan().map { it.path } }

    fun ownedPaths(game: Game?) = if (game == null) requireLocal().ownedPaths() else transactions(game).ownedPaths()

    fun importZip(name: String, input: InputStream, progress: Progress,
                  expected: String? = null, pairing: ((String) -> String)? = null,
                  saved: (String) -> Unit = {}): List<String> {
        packages.ensureDirectory()
        incoming.clearPrivateTree()
        incoming.ensureDirectory()
        try {
            val file = incoming.resolve("skin.zip")
            val id = file.outputStream().use { input.hashAndCopy(it) }
            require(expected == null || expected == id) { "ZIP checksum mismatch. Try another source." }
            val dest = directory(id)
            if (dest.exists() && dest.resolve("skin.zip").sha256() == id) {
                pairing?.let { associate(id, it(id)) }
                saved(id)
                return listOf("Already saved • reused the existing ZIP")
            }
            check(!dest.exists()) { "Stored ZIP is damaged. Restore and remove it before importing again." }
            val results = SkinArchive(file).use { archive ->
                val assets = archive.plan()
                assets.mapIndexed { index, asset ->
                    progress(ProgressUpdate(Stage.VERIFY, index, assets.size, asset.path))
                    archive.read(asset)
                    "Verified  ${asset.path}"
                }
            }
            val label = name.replace(Regex("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]"), " ")
                .trim().take(180).ifBlank { "Imported skin" }
            incoming.resolve("info").writeText("$label\n${results.size}")
            pairing?.invoke(id)?.let { key ->
                checkPairing(id, key)
                incoming.resolve("pairings").writeText("$key\n")
            }
            incoming.moveTo(dest)
            saved(id)
            return results
        } finally {
            incoming.clearPrivateTree()
        }
    }

    fun delete(id: String): List<String> {
        check(id !in local?.active().orEmpty() && Game.entries.none { transactions(it).owns(id) }) {
            "Restore or recover this skin in every target before deleting it"
        }
        incoming.clearPrivateTree()
        directory(id).moveTo(incoming)
        incoming.clearPrivateTree()
        return listOf("Removed the saved ZIP")
    }

    private fun openVerified(id: String): SkinArchive {
        val zip = directory(id).resolve("skin.zip")
        check(zip.sha256() == id) { "Saved ZIP has changed" }
        return SkinArchive(zip)
    }

    fun apply(id: String, progress: Progress, approved: List<String>? = null) =
        requireLocal().let { store -> openVerified(id).use { store.apply(id, it, progress, approved) } }

    fun applyGame(id: String, game: Game, assets: GameAssets, progress: Progress,
                  approved: List<String>? = null) =
        openVerified(id).use { transactions(game).apply(id, it, assets, progress, approved) }

    fun restore(id: String?, progress: Progress) = restoreSelected(id?.let { setOf(it) }, progress)

    fun restoreSelected(ids: Set<String>?, progress: Progress) = requireLocal().restoreSelected(ids, progress)
}

internal fun File.listFilesOrThrow() = checkNotNull(listFiles()) { "Cannot read $name" }

/** Null is an explicit full restore. An empty or stale selection must never expand to all skins. */
internal fun Set<String>.selectForRestore(ids: Set<String>?): Set<String> {
    val selected = ids ?: this
    check(selected.isNotEmpty()) { "Nothing to restore" }
    check(containsAll(selected)) { "Applied skins changed. Refresh and try again." }
    return selected
}
