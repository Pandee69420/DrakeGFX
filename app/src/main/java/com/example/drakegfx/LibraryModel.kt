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
import com.example.drakegfx.storage.downloadZip
import com.example.drakegfx.storage.BrowserRequest
import com.example.drakegfx.storage.hashAndCopy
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
    val conflict: AssetConflict? = null,
    val feedback: Boolean = false,
    val review: InjectionPlan? = null
)

internal class LibraryModel(application: Application) : AndroidViewModel(application) {
    val connection = ShizukuConnection(application.packageManager)
    val choices = Choices(application.getSharedPreferences("favorites", 0))
    val book = SourceBook(application)
    private val downloads = application.getSharedPreferences("downloads", 0)
    private val resolver = application.contentResolver
    private val library = PackageLibrary(application.noBackupFilesDir.resolve("drake"))
    private val preferences = application.getSharedPreferences("targets", 0)
    private val state = MutableStateFlow(LibraryState(target = Game.entries.find {
        it.appId == preferences.getString("selected", null)
    }))
    val ui = state.asStateFlow()

    init {
        execute("Reading library") {
            book.load(application.assets.open("sources.json").bufferedReader().use { readSources(it.readText()) })
            // Older builds had no association record. Only migrate a known digest or direct URL.
            val saved = library.list().sortedBy { it.savedAt }
            if (saved.any { it.pairings.isEmpty() }) {
                book.links.value.forEach { (key, sources) ->
                    if (saved.none { key in it.pairings }) {
                        val ids = sources.filter { it.direct }.mapNotNull {
                            it.sha256 ?: downloads.getString(it.url.byteInputStream().use { stream -> stream.hashAndCopy() }, null)
                        }
                        saved.firstOrNull { it.pairings.isEmpty() && it.id in ids }?.let {
                            library.associate(it.id, key)
                        }
                    }
                }
            }
            emptyList()
        }
    }

    override fun onCleared() = connection.close()

    fun selection(hero: Hero, from: Look, to: Look): Selection {
        val pair = Pairing(hero.slug, from.id, to.id)
        val options = book.links.value[pair.key].orEmpty()
        return Selection(pair, "${hero.name} · ${from.startingName} → ${to.name}", options)
    }

    private fun save(
        item: Selection, source: Source, progress: Progress, request: BrowserRequest? = null
    ): Pair<String, List<String>> {
        require(source.direct == (request == null))
        check(item.saved(library.list()) == null) { "Already downloaded. Delete the saved copy to switch sources." }
        val cached = source.sha256
        if (cached != null && library.hasValid(cached)) {
            library.associate(cached, item.pair.key)
            return cached to listOf("Already saved • reused the existing ZIP")
        }
        var stored: String? = null
        val files = downloadZip(request?.url ?: source.url, progress, request) { stream ->
            library.importZip("${item.label} · ${source.name}.zip", stream, progress, source.sha256,
                pairing = { item.pair.key }) { id ->
                stored = id
            }
        }
        return checkNotNull(stored) to files
    }

    fun download(item: Selection, source: Source, request: BrowserRequest? = null) =
        execute("Download", feedback = true) { save(item, source, it, request).second }

    fun dismissFeedback() {
        if (!state.value.busy) state.update { it.copy(feedback = false, review = null) }
    }

    fun inject(items: List<Selection>) = execute("Inject", feedback = true) { progress ->
        val game = state.value.target
        val plan = Injection(library, game).prepare(items, progress) { item, source, report ->
            save(item, source, report).first
        }
        if (plan.warnings.isNotEmpty()) throw ReviewNeeded(plan)
        runPlan(plan, progress)
    }

    fun acceptReview() {
        val plan = state.value.review ?: return
        execute("Inject", feedback = true) { runPlan(plan, it) }
    }

    private fun runPlan(plan: InjectionPlan, progress: Progress): List<String> {
        check(plan.target == state.value.target) { "Destination changed. Start again." }
        if (plan.steps.isEmpty()) return plan.notes
        val injection = Injection(library, plan.target)
        return if (plan.target == null) injection.run(plan, null, progress)
        else access(plan.target) { injection.run(plan, it, progress) }
    }

    fun assign(hero: Hero, id: String) = execute("Assign", feedback = true) {
        check(library.list().single { it.id == id }.pairings.isEmpty())
        library.associate(id, Pairing(hero.slug, "custom", id).key)
        listOf("Assigned to ${hero.name}")
    }

    fun importZip(hero: Hero, uri: Uri) = execute("Import", feedback = true) { progress ->
        require(uri.scheme == "content") { "Select a ZIP from the document picker" }
        val label = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        checkNotNull(resolver.openInputStream(uri)) { "Cannot open this document" }.use {
            library.importZip(label ?: "Imported skin", it, progress,
                pairing = { id -> Pairing(hero.slug, "custom", id).key })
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
        check(library.list().any { it.id == id && it.pairings.isNotEmpty() }) { "Assign a hero first" }
        val game = state.value.target
        if (game == null) library.apply(id, progress, approved)
        else access(game) { library.applyGame(id, game, it, progress, approved) }
    }

    fun restore(id: String?, feedback: Boolean = false) = execute("Restore", feedback) { progress ->
        val game = state.value.target
        if (game == null) library.restore(id, progress)
        else access(game) { library.transactions(game).restore(id, it, progress) }
    }

    fun recover() = execute("Recovery") {
        val game = checkNotNull(state.value.target)
        access(game) { library.transactions(game).recover(it) }
    }

    fun seed(id: String) = execute("Test setup") { library.seed(id) }
    fun remove(id: String, feedback: Boolean = false) = execute("Delete", feedback) {
        val results = library.delete(id)
        choices.favorites.value.values.filter { it.from == "custom" && it.to == id }.forEach(choices::toggle)
        results
    }

    private fun execute(name: String, feedback: Boolean = false, action: (Progress) -> List<String>) {
        if (state.value.busy) return
        val game = state.value.target
        state.value = state.value.copy(operation = name, busy = true, progress = null, path = "",
            report = emptyList(), failed = false, conflict = null, feedback = feedback, review = null)
        viewModelScope.launch(Dispatchers.IO) {
            synchronized(writer) {
                try {
                    val results = action { index, total, path ->
                        state.update { it.copy(progress = if (total > 0) index.toFloat() / total else null, path = path) }
                    }
                    state.value = LibraryState(library.list(game), name, report = results, target = game, feedback = feedback,
                        failed = name == "Inject" && results.any { it.startsWith("Stopped •") },
                        recovery = game != null && library.transactions(game).needsRecovery)
                } catch (e: ReviewNeeded) {
                    val refreshed = runCatching { library.list(game) }.getOrNull()
                    state.update { it.copy(busy = false, review = e.plan, skins = refreshed ?: it.skins) }
                } catch (e: AssetConflict) {
                    state.update { it.copy(busy = false, conflict = e) }
                } catch (e: Exception) {
                    val message = e.message ?: e.javaClass.simpleName
                    val refreshed = runCatching { library.list(game) }.getOrNull()
                    state.update {
                        it.copy(busy = false, failed = true, report = message.lines(), skins = refreshed ?: it.skins,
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
