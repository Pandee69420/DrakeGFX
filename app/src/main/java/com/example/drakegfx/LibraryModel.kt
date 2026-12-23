package com.example.drakegfx

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.drakegfx.storage.DownloadCancelled
import com.example.drakegfx.storage.DownloadControl
import com.example.drakegfx.storage.LocalSkin
import com.example.drakegfx.storage.Game
import com.example.drakegfx.storage.GameAssets
import com.example.drakegfx.storage.PackageLibrary
import com.example.drakegfx.storage.Progress
import com.example.drakegfx.storage.ProgressUpdate
import com.example.drakegfx.storage.downloadZip
import com.example.drakegfx.storage.BrowserRequest
import com.example.drakegfx.storage.hashAndCopy
import com.example.drakegfx.storage.initialGame
import com.example.drakegfx.storage.localMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class LibraryState(
    val skins: List<LocalSkin> = emptyList(),
    val operation: String = "",
    val progress: ProgressUpdate? = null,
    val report: List<String> = emptyList(),
    val failed: Boolean = false,
    val busy: Boolean = false,
    val cancelling: Boolean = false,
    val target: Game? = null,
    val recovery: Boolean = false,
    val feedback: Boolean = false,
    val review: InjectionPlan? = null
)

internal class LibraryModel(application: Application) : AndroidViewModel(application) {
    val connection = ShizukuConnection(application.packageManager)
    val settings = AppSettings(application.getSharedPreferences("settings", 0))
    val help = HelpState(application.getSharedPreferences("onboarding", 0))
    val choices = Choices(application.getSharedPreferences("favorites", 0))
    val book = SourceBook(application)
    private val downloads = application.getSharedPreferences("downloads", 0)
    private val resolver = application.contentResolver
    private val library = PackageLibrary(application.noBackupFilesDir.resolve("drake"))
    private val preferences = application.getSharedPreferences("targets", 0)
    private val state = MutableStateFlow(LibraryState(target = initialGame(
        preferences.getString("selected", null), connection.status.value.games.keys
    )))
    val ui = state.asStateFlow()
    val heroes = flow { emit(application.assets.roster()) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        state.value.target?.let { game -> preferences.edit { putString("selected", game.appId) } }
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

    @Volatile private var activeDownload: DownloadControl? = null

    fun download(item: Selection, source: Source, request: BrowserRequest? = null) = execute("Download") { progress ->
        require(source.direct == (request == null))
        check(item.saved(library.list()) == null) { "Already downloaded. Delete the saved copy to switch sources." }
        val cached = source.sha256
        if (cached != null && library.hasValid(cached)) {
            library.associate(cached, item.pair.key)
            return@execute listOf("Already saved • reused the existing ZIP")
        }
        val control = DownloadControl()
        activeDownload = control
        try {
            downloadZip(request?.url ?: source.url, progress, request, control) { stream ->
                library.importZip("${item.label} · ${source.credit ?: source.name}.zip", stream, progress, source.sha256,
                    pairing = { item.pair.key })
            }
        } finally {
            activeDownload = null
        }
    }

    fun cancelDownload() {
        val disconnect = activeDownload?.requestCancel() ?: return
        state.update { if (it.busy) it.copy(cancelling = true) else it }
        viewModelScope.launch(Dispatchers.IO) { disconnect() }
    }

    fun dismissFeedback() {
        if (!state.value.busy) state.update { it.copy(feedback = false, review = null) }
    }

    fun inject(items: List<Selection>) = execute("Inject") { progress ->
        val game = state.value.target
        val plan = Injection(library, game).prepare(items, progress)
        if (plan.needsReview(settings.autoSkip)) throw ReviewNeeded(plan)
        runPlan(plan, progress)
    }

    fun acceptReview() {
        val plan = state.value.review ?: return
        execute("Inject") { runPlan(plan, it) }
    }

    private fun runPlan(plan: InjectionPlan, progress: Progress): List<String> {
        check(plan.target == state.value.target) { "Destination changed. Start again." }
        if (plan.steps.isEmpty()) return plan.notes
        val injection = Injection(library, plan.target)
        return if (plan.target == null) injection.run(plan, null, progress)
        else access(plan.target) { injection.run(plan, it, progress) }
    }

    fun assign(hero: Hero, id: String) = execute("Assign") {
        check(library.list().single { it.id == id }.pairings.isEmpty())
        library.associate(id, Pairing(hero.slug, "custom", id).key)
        listOf("Assigned to ${hero.name}")
    }

    fun importZip(hero: Hero, uri: Uri, pair: Pairing?) = execute("Import") { progress ->
        require(uri.scheme == "content") { "Select a ZIP from the document picker" }
        val label = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        checkNotNull(resolver.openInputStream(uri)) { "Cannot open this document" }.use {
            library.importZip(label ?: "Imported skin", it, progress,
                pairing = { id -> pair?.key ?: Pairing(hero.slug, "custom", id).key })
        }
    }

    fun select(game: Game?) {
        if (state.value.busy) return
        if (game == null && localMode == null) return
        if (game != null && game !in connection.status.value.games) return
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

    fun toggleFavorite(pair: Pairing, restoreId: String? = null) {
        val ui = state.value
        if (ui.busy) return
        val current = choices.favorites.value[pair.hero]
        if (pair.appliedFavoriteToReplace(current, ui.skins)?.id != restoreId) return
        if (restoreId == null) {
            choices.toggle(pair)
            return
        }
        execute("Replace favorite") { progress ->
            choices.changeFavorite(pair, library.list(ui.target)) { id ->
                check(id == restoreId) { "Applied favorite changed. Try again." }
                restoreSelected(setOf(id), progress)
            }
        }
    }

    fun restore(ids: Set<String>?) = execute("Restore") { restoreSelected(ids, it) }

    private fun restoreSelected(ids: Set<String>?, progress: Progress): List<String> {
        val game = state.value.target
        return if (game == null) library.restoreSelected(ids, progress)
        else access(game) { library.transactions(game).restoreSelected(ids, it, progress) }
    }

    fun recover() = execute("Recovery") {
        val game = checkNotNull(state.value.target)
        access(game) { library.transactions(game).recover(it) }
    }

    fun remove(id: String) = execute("Delete") {
        val results = library.delete(id)
        choices.favorites.value.values.filter { it.from == "custom" && it.to == id }.forEach(choices::toggle)
        results
    }

    private fun execute(name: String, action: (Progress) -> List<String>) {
        if (state.value.busy) return
        val game = state.value.target
        val feedback = name != "Reading library"
        state.value = state.value.copy(operation = name, busy = true, cancelling = false, progress = null,
            report = emptyList(), failed = false, feedback = feedback, review = null)
        viewModelScope.launch(Dispatchers.IO) {
            synchronized(writer) {
                try {
                    val results = action { update -> state.update { it.copy(progress = update) } }
                    state.value = LibraryState(library.list(game), name, report = results, target = game, feedback = feedback,
                        failed = name == "Inject" && results.any { it.startsWith("Stopped •") },
                        recovery = game != null && library.transactions(game).needsRecovery)
                } catch (e: DownloadCancelled) {
                    state.update { it.copy(operation = "Download cancelled", busy = false, cancelling = false,
                        progress = null, report = listOf("Download cancelled")) }
                } catch (e: ReviewNeeded) {
                    val refreshed = runCatching { library.list(game) }.getOrNull()
                    state.update { it.copy(busy = false, review = e.plan, skins = refreshed ?: it.skins, report = e.plan.notes) }
                } catch (e: Exception) {
                    val message = e.message ?: e.javaClass.simpleName
                    val refreshed = runCatching { library.list(game) }.getOrNull()
                    state.update {
                        it.copy(busy = false, feedback = true, failed = true, report = message.lines(), skins = refreshed ?: it.skins,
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
