package com.example.drakegfx.storage

import java.io.File

/** Only builds providing a local destination can write without a game selected. */
internal class LocalMode(val label: String, val open: (File) -> LocalStore)

internal interface LocalStore {
    fun active(): Set<String>
    fun appliedCount(id: String): Int
    fun ownedPaths(): List<String>
    fun apply(id: String, archive: SkinArchive, progress: Progress, approved: List<String>?): List<String>
    fun restoreSelected(ids: Set<String>?, progress: Progress): List<String>
}

internal fun initialGame(savedId: String?, installed: Set<Game>): Game? {
    // Never silently switch a previous selection to another edition.
    if (savedId != null) return installed.find { it.appId == savedId }
    return if (localMode == null) installed.singleOrNull() else null
}

internal fun canModify(target: Game?, installed: Set<Game>, granted: Boolean): Boolean =
    if (target == null) localMode != null else target in installed && granted
