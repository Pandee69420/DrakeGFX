package com.example.drakegfx

import com.example.drakegfx.storage.LocalSkin

internal data class SkinEntry(val hero: Hero, val from: Look?, val to: Look) {
    val pair = Pairing(hero.slug, from?.id ?: "custom", to.id)
    val startingLabel get() = from?.let { "From ${it.startingName}" } ?: "Custom"
    fun selection(links: Sources): Selection {
        val label = if (from == null) to.name else "${from.startingName} → ${to.name}"
        return Selection(pair, "${hero.name} · $label", links[pair.key].orEmpty())
    }
}

internal fun Hero.entry(pair: Pairing, saved: LocalSkin?): SkinEntry? {
    if (pair.hero != slug) return null
    if (pair.from == "custom") {
        if (saved == null || saved.id != pair.to || pair.key !in saved.pairings) return null
        return SkinEntry(this, null, Look(saved.id, saved.name.removeSuffix(".zip"), "Custom", skins.first().image))
    }
    val from = skins.find { it.id == pair.from } ?: return null
    val to = skins.find { it.id == pair.to } ?: return null
    return SkinEntry(this, from, to)
}

internal fun LocalSkin.entries(heroes: List<Hero>): List<SkinEntry> = pairings.mapNotNull { key ->
    val parts = key.split(':')
    if (parts.size != 3) return@mapNotNull null
    val (slug, from, to) = parts
    heroes.find { it.slug == slug }?.entry(Pairing(slug, from, to), this)
}
