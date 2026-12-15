package com.example.drakegfx

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.drakegfx.storage.LocalSkin
import com.example.drakegfx.storage.Game
import com.example.drakegfx.storage.GameAssets
import com.example.drakegfx.storage.AssetConflict
import com.example.drakegfx.storage.PackageLibrary
import com.example.drakegfx.storage.Progress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class LibraryState(
    val skins: List<LocalSkin> = emptyList(),
    val operation: String = "",
    val progress: Float? = null,
    val path: String = "",
    val report: List<String> = emptyList(),
    val failed: Boolean = false,
    val busy: Boolean = false,
    val target: Game? = null,
    val recovery: Boolean = false,
    val conflict: AssetConflict? = null
)

internal class LibraryModel(application: Application) : AndroidViewModel(application) {
    val connection = ShizukuConnection(application.packageManager)
    private val resolver = application.contentResolver
    private val library = PackageLibrary(application.noBackupFilesDir.resolve("drake"))
    private val preferences = application.getSharedPreferences("targets", 0)
    private val state = MutableStateFlow(LibraryState(target = Game.entries.find {
        it.appId == preferences.getString("selected", null)
    }))
    val ui = state.asStateFlow()

    init {
        execute("Reading library") { emptyList() }
    }

    override fun onCleared() = connection.close()

    fun importZip(uri: Uri) = execute("Import") { progress ->
        require(uri.scheme == "content") { "Select a ZIP from the document picker" }
        val label = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        checkNotNull(resolver.openInputStream(uri)) { "Cannot open this document" }.use {
            library.importZip(label ?: "Imported skin", it, progress)
        }
    }

    fun select(game: Game?) {
        if (state.value.busy) return
        preferences.edit { putString("selected", game?.appId) }
        state.value = LibraryState(target = game)
        execute("Reading library") { emptyList() }
    }

    private fun access(game: Game, action: (GameAssets) -> List<String>): List<String> {
        val context = getApplication<Application>()
        check(android.os.Environment.getExternalStorageDirectory().absolutePath == "/storage/emulated/0") {
            "Only primary user storage is supported"
        }
        connection.refresh()
        check(game in connection.status.value.games) { "${game.label} is no longer installed" }
        return withGameAccess(context, game, action)
    }

    fun cancelConflict() = state.update { it.copy(conflict = null) }

    fun apply(id: String, approved: List<String> = emptyList()) = execute("Apply") { progress ->
        val game = state.value.target
        if (game == null) library.apply(id, progress, approved)
        else access(game) { library.applyGame(id, game, it, progress, approved) }
    }

    fun restore(id: String?) = execute("Restore") { progress ->
        val game = state.value.target
        if (game == null) library.restore(id, progress)
        else access(game) { library.transactions(game).restore(id, it, progress) }
    }

    fun recover() = execute("Recovery") {
        val game = checkNotNull(state.value.target)
        access(game) { library.transactions(game).recover(it) }
    }

    fun seed(id: String) = execute("Test setup") { library.seed(id) }
    fun remove(id: String) = execute("Delete") { library.delete(id) }

    private fun execute(name: String, action: (Progress) -> List<String>) {
        if (state.value.busy) return
        val game = state.value.target
        state.value = state.value.copy(operation = name, busy = true, progress = null, path = "",
            report = emptyList(), failed = false, conflict = null)
        viewModelScope.launch(Dispatchers.IO) {
            synchronized(writer) {
                try {
                    val results = action { index, total, path ->
                        state.update { it.copy(progress = index.toFloat() / total, path = path) }
                    }
                    state.value = LibraryState(library.list(game), name, report = results, target = game,
                        recovery = game != null && library.transactions(game).needsRecovery)
                } catch (e: AssetConflict) {
                    state.update { it.copy(busy = false, conflict = e) }
                } catch (e: Exception) {
                    val message = e.message ?: e.javaClass.simpleName
                    state.update {
                        it.copy(busy = false, failed = true, report = message.lines(),
                            recovery = game != null && library.transactions(game).needsRecovery)
                    }
                }
            }
        }
    }

    // Serialize across overlapping Activity lifetimes, including finishing during IO.
    private companion object {
        val writer = Any()
    }
}
