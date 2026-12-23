package com.example.drakegfx

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.drakegfx.storage.LocalSkin
import com.example.drakegfx.storage.packageId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

internal data class Pairing(val hero: String, val from: String, val to: String) {
    val key get() = "$hero:$from:$to"
}

internal data class Source(
    val name: String, val url: String, val sha256: String? = null,
    val direct: Boolean = sha256 != null, val custom: Boolean = false,
    val uploader: String? = null
) {
    val host = URI(url).let {
        require(it.scheme == "https" && !it.host.isNullOrBlank() && it.userInfo == null &&
            '\\' !in url && url.length <= 2048) { "Use a public HTTPS URL" }
        it.host
    }
    val credit get() = uploader?.let { "$host · Uploaded by $it" }

    init {
        require(name.isNotBlank() && name.length <= 100)
        require(sha256 == null || packageId.matches(sha256)) { "Invalid SHA-256" }
    }
}

internal typealias Sources = Map<String, List<Source>>

internal fun readSources(data: String, custom: Boolean = false): Sources {
    val json = JSONObject(data)
    return json.keys().asSequence().associateWith { key ->
        val rows = json.getJSONArray(key)
        List(rows.length()) { i ->
            val row = rows.getJSONObject(i)
            val sha = row.optString("sha256").ifBlank { null }
            Source(row.getString("name"), row.getString("url"), sha,
                row.optBoolean("direct", sha != null), custom,
                if (custom) null else row.optString("uploader").trim().ifBlank { null })
        }
    }
}

internal fun Pairing.appliedFavoriteToReplace(current: Pairing?, skins: List<LocalSkin>): LocalSkin? {
    if (current == null || current == this || current.hero != hero) return null
    return skins.firstOrNull { it.applied && current.key in it.pairings }
}

/** One preference per hero makes replacing a favorite a single persistent update. */
internal class Choices(private val prefs: SharedPreferences) {
    private val picks = MutableStateFlow(prefs.all.mapNotNull { (slug, value) ->
        val parts = (value as? String)?.split(':') ?: return@mapNotNull null
        if (parts.size != 2) return@mapNotNull null
        slug to Pairing(slug, parts[0], parts[1])
    }.toMap())
    val favorites = picks.asStateFlow()

    fun changeFavorite(pair: Pairing, skins: List<LocalSkin>, restore: (String) -> List<String>): List<String> {
        val applied = pair.appliedFavoriteToReplace(picks.value[pair.hero], skins)
        // Restore may throw. Keep the previous pairing until the transaction has committed.
        val results = applied?.let { restore(it.id) }.orEmpty()
        toggle(pair)
        return results
    }

    fun toggle(pair: Pairing) {
        val remove = picks.value[pair.hero] == pair
        prefs.edit { putString(pair.hero, if (remove) null else "${pair.from}:${pair.to}") }
        picks.value = if (remove) picks.value - pair.hero else picks.value + (pair.hero to pair)
    }
}

internal class SourceBook(context: Context) {
    private val prefs = context.getSharedPreferences("custom_sources", Context.MODE_PRIVATE)
    private val user = readSources(prefs.getString("links", "{}")!!, true).toMutableMap()
    private var supplied: Sources = emptyMap()
    private val all = MutableStateFlow<Sources>(user.toMap())
    val links = all.asStateFlow()

    @Synchronized fun load(data: Sources) {
        supplied = data
        all.value = data + user.mapValues { (key, extras) ->
            // A previously custom URL may now have a credited catalogue entry.
            val bundled = data[key].orEmpty().associateBy { it.url }.toMutableMap()
            extras.map { it.copy(uploader = bundled.remove(it.url)?.uploader) } + bundled.values
        }
    }

    @Synchronized fun update(pair: Pairing, source: Source, remove: Boolean) {
        require(source.custom)
        val key = pair.key
        val items = user[key].orEmpty()
        if (!remove) require(all.value[key].orEmpty().none { it.url == source.url }) { "Already listed" }
        val next = if (remove) items.filterNot { it.url == source.url } else items + source
        if (next.isEmpty()) user.remove(key) else user[key] = next
        val json = JSONObject()
        user.forEach { (id, sources) ->
            val rows = JSONArray()
            sources.forEach { s ->
                rows.put(JSONObject().put("name", s.name).put("url", s.url)
                    .put("direct", s.direct).put("sha256", s.sha256))
            }
            json.put(id, rows)
        }
        prefs.edit { putString("links", json.toString()) }
        load(supplied)
    }
}
