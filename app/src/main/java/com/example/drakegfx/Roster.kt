package com.example.drakegfx

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.drakegfx.ui.theme.Panel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal data class Look(val id: String, val name: String, val label: String, val image: String) {
    val startingName get() = when (label) {
        "Default", "Basic" -> "$label · $name"
        else -> name
    }
}
internal data class Hero(
    val slug: String, val name: String, val title: String, val roles: List<String>,
    val profile: String, val lanes: String, val banner: String, val skins: List<Look>
)

private fun JSONObject.strings(key: String) = getJSONArray(key).let { a ->
    List(a.length()) { a.getString(it) }
}

private val strengths = mapOf(
    "Chase" to "pursuing fleeing enemies", "Guard" to "protecting teammates",
    "Initiator" to "starting team fights", "Finisher" to "finishing off weakened opponents",
    "Magic Damage" to "dealing magic damage", "Mixed Damage" to "combining physical and magic damage",
    "Burst" to "dealing heavy damage in a short window", "Regen" to "recovering health during fights",
    "Poke" to "wearing enemies down from a distance", "Push" to "pressuring enemy towers",
    "Charge" to "closing the gap quickly", "Control" to "restricting enemy movement",
    "Crowd Control" to "disrupting enemy formations", "Support" to "helping allies in fights",
    "Damage" to "dealing sustained damage"
)

internal fun AssetManager.roster(): List<Hero> {
    val rows = open("roster/heroes.json").bufferedReader().use { JSONArray(it.readText()) }
    return List(rows.length()) { index ->
        val row = rows.getJSONObject(index)
        val looks = row.getJSONArray("skins")
        val skins = List(looks.length()) { i ->
            val s = looks.getJSONObject(i)
            val label = when {
                i == 0 -> "Default"
                s.getString("label") == "Common" -> "Basic"
                else -> s.getString("label").ifBlank { "Skin" }
            }
            Look(s.getString("id"), s.getString("name"), label, s.getString("image"))
        }
        val name = row.getString("name")
        val attack = row.getString("attackType")
        val damage = row.getString("damageType").replace("Phyiscal", "Physical").lowercase()
        val specialties = row.strings("specialties").joinToString(" and ") { strengths[it] ?: it.lowercase() }
        Hero(row.getString("slug"), name, row.getString("title"), row.strings("roles"),
            "$name specializes in $specialties.",
            row.strings("lanes").joinToString(" · ") + "   /   " + row.getString("region") +
                "\n$attack attacks  ·  $damage damage",
            row.optString("banner", skins.first().image), skins)
    }.sortedBy { it.name.lowercase() }
}

private val images = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

@Composable
internal fun Artwork(file: String, modifier: Modifier, scale: ContentScale = ContentScale.Crop) {
    val assets = LocalContext.current.assets
    val bitmap by produceState(images.get(file), file) {
        value = images.get(file) ?: withContext(Dispatchers.IO) {
            assets.open("roster/$file").use { BitmapFactory.decodeStream(it) }
                ?.asImageBitmap()?.also { images.put(file, it) }
        }
    }
    bitmap?.let { Image(it, null, modifier, contentScale = scale) }
        ?: androidx.compose.foundation.layout.Box(modifier.background(Panel))
}
