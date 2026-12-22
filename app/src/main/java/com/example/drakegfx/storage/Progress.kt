package com.example.drakegfx.storage

internal enum class Stage { CHECK, DOWNLOAD, VERIFY, BACKUP, INJECT, RESTORE }

/** Download counts are bytes. Other stages count completed work before the current file or skin. */
internal data class ProgressUpdate(
    val stage: Stage,
    val done: Int,
    val total: Int,
    val path: String = "",
    val skin: String = ""
) {
    val fraction: Float? get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
    val percent: Int? get() = if (total > 0) (done * 100L / total).toInt().coerceIn(0, 100) else null
}

internal typealias Progress = (ProgressUpdate) -> Unit
