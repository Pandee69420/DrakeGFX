package com.example.drakegfx.storage

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

private const val MIB = 1024L * 1024
private const val MAX_FILE = 64 * MIB
private const val MAX_TOTAL = 384 * MIB
private const val MAX_ENTRIES = 2048
private val segment = Regex("[A-Za-z0-9_ .-]{1,128}")
internal val assetRoots = listOf("Art", "Audio", "AstcInPack", "UI").associateBy { it.lowercase() }

internal fun checkAsset(path: String) {
    checkPath(path)
    val key = path.lowercase()
    require('/' in key && key.substringBefore('/') in assetRoots &&
        (key.endsWith(".unity3d") || key.endsWith(".bnk"))) { "Unsupported asset: $path" }
}

// Wrappers are never copied. The first resource root owns all its descendants,
// including UI inside AstcInPack. Avoid treating a creator's outer label as a root.
private fun assetPath(name: String): String? {
    val parts = name.removeSuffix("/").split('/')
    require(name.length <= 1024 && parts.size <= 40 && parts.none {
        it.isBlank() || it == "." || it == ".." || ':' in it || '\\' in it || it.any(Char::isISOControl)
    }) { "Unsafe ZIP path: $name" }
    if (name.endsWith("/")) return null
    val dirs = parts.dropLast(1)
    val base = dirs.indexOfLast { it.equals("dragon2017", true) || it.equals("assets", true) }
    val root = dirs.indices.firstOrNull { it > base && dirs[it].lowercase() in assetRoots } ?: return null
    return parts.drop(root).joinToString("/").also(::checkAsset)
}

internal fun checkPath(path: String) {
    val parts = path.split('/')
    require(path.length <= 480 && parts.size <= 20 && parts.all {
        segment.matches(it) && it == it.trim() && !it.endsWith('.')
    }) { "Unsafe or unsupported ZIP path: $path" }
}

internal fun MessageDigest.hex() = digest().joinToString("") {
    (it.toInt() and 255).toString(16).padStart(2, '0')
}

internal fun InputStream.hashAndCopy(output: OutputStream? = null): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(65536)
    var total = 0L
    while (true) {
        val n = read(buffer)
        if (n < 0) break
        total += n
        require(total <= 192 * MIB) { "ZIP exceeds 192 MiB" }
        digest.update(buffer, 0, n)
        output?.write(buffer, 0, n)
    }
    return digest.hex()
}

internal fun File.sha256() = inputStream().use { it.hashAndCopy() }

internal fun overlaps(left: String, right: String): Boolean {
    val a = left.lowercase()
    val b = right.lowercase()
    return a == b || a.startsWith("$b/") || b.startsWith("$a/")
}

internal data class Asset(val path: String, val entry: ZipEntry)

private val sharedAssets = setOf(
    "art/android/h/heroshow_ip03_add.unity3d",
    "astcinpack/ui/android/atlas_hero_head.unity3d",
    "ui/android/atlas_hero_head.unity3d"
)

internal data class Conflicts(val paths: List<String>, val review: List<String>)

/** Only exact file collisions are routine. File/directory overlaps always need review. */
internal fun conflicts(paths: List<String>, owned: List<String>): Conflicts {
    val blocked = paths.filter { path -> owned.any { overlaps(path, it) } }
    val review = blocked.filterNot { path ->
        path.lowercase() in sharedAssets && owned.any { path.equals(it, ignoreCase = true) }
    }
    return Conflicts(blocked, review)
}

internal class AssetConflict(val id: String, val total: Int, val blocked: Conflicts) :
    IllegalArgumentException("Conflicts with applied files\n" + blocked.review.joinToString("\n")) {
    val paths get() = blocked.paths
}

// A null approval is a fresh Library action. Recheck any previously planned skip list in full.
internal fun SkinArchive.available(id: String, owned: List<String>, approved: List<String>?): Pair<List<Asset>, List<String>> {
    val all = plan()
    val blocked = conflicts(all.map { it.path }, owned)
    val paths = blocked.paths
    if (blocked.review.isNotEmpty() && (paths != approved || paths.size == all.size)) {
        throw AssetConflict(id, all.size, blocked)
    }
    require(approved == null || paths == approved) { "Conflicts changed. Review the selection again." }
    val skipped = paths.toSet()
    return all.filterNot { it.path in skipped } to paths.map { "Skipped conflict  $it" }
}

/** Reads only central-directory entries. Never interprets links, permissions or executable metadata. */
internal class SkinArchive(file: File) : java.io.Closeable {
    private val zip = ZipFile(file)

    override fun close() = zip.close()

    fun plan(): List<Asset> {
        require(zip.size() in 1..MAX_ENTRIES) { "Expected 1–2048 ZIP entries" }
        var total = 0L
        val paths = mutableSetOf<String>()
        val assets = mutableListOf<Asset>()
        for (entry in zip.entries()) {
            val name = entry.name
            val path = assetPath(name)
            if (entry.isDirectory) {
                require(entry.size == 0L) { "Directory contains data: $name" }
                continue
            }
            if (path == null) continue
            val key = path.lowercase()
            require(paths.add(key)) { "Duplicate asset: $path" }
            require(entry.size in 0..MAX_FILE && entry.crc >= 0 &&
                entry.method in listOf(ZipEntry.DEFLATED, ZipEntry.STORED)) {
                "Invalid size or compression: $path"
            }
            total += entry.size
            require(total <= MAX_TOTAL) { "Expanded ZIP exceeds 384 MiB" }
            assets += Asset(path, entry)
        }
        require(assets.isNotEmpty()) { "No assets found" }
        for (key in paths) {
            var parent = key.substringBeforeLast('/', "")
            while (parent.isNotEmpty()) {
                require(parent !in paths) { "Asset is also a directory: $parent" }
                parent = parent.substringBeforeLast('/', "")
            }
        }
        return assets
    }

    // Recheck actual lengths and CRC during validation and again when writing the staging tree.
    fun read(asset: Asset, output: OutputStream? = null) {
        val crc = CRC32()
        var bytes = 0L
        val buffer = ByteArray(65536)
        val entry = asset.entry
        try {
            zip.getInputStream(entry).use { stream ->
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    bytes += count
                    require(bytes <= entry.size) { "Expanded beyond declared size" }
                    crc.update(buffer, 0, count)
                    output?.write(buffer, 0, count)
                }
            }
            require(bytes == entry.size && crc.value == entry.crc) { "Size or CRC mismatch" }
        } catch (e: Exception) {
            throw java.io.IOException("${asset.path} — ${e.message}", e)
        }
    }
}
