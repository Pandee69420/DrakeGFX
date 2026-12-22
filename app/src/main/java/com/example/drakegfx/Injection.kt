package com.example.drakegfx

import com.example.drakegfx.storage.Game
import com.example.drakegfx.storage.GameAssets
import com.example.drakegfx.storage.LocalSkin
import com.example.drakegfx.storage.PackageLibrary
import com.example.drakegfx.storage.Progress
import com.example.drakegfx.storage.ProgressUpdate
import com.example.drakegfx.storage.Stage
import com.example.drakegfx.storage.conflicts

internal data class Selection(
    val pair: Pairing, val label: String
) {
    fun saved(saved: List<LocalSkin>) = saved.firstOrNull { pair.key in it.pairings }
}

internal fun List<Selection>.downloaded(skins: List<LocalSkin>) = filter { it.saved(skins) != null }

internal fun List<Selection>.appliedIds(skins: List<LocalSkin>) =
    mapNotNullTo(linkedSetOf()) { it.saved(skins)?.takeIf { skin -> skin.applied }?.id }

internal data class InjectionStep(val label: String, val id: String, val conflicts: List<String>)
internal data class InjectionPlan(
    val target: Game?, val steps: List<InjectionStep>, val notes: List<String>,
    val fullyBlocked: List<InjectionStep>, val heroWarnings: List<String>
) {
    val warnings = steps.filter { it.conflicts.isNotEmpty() } + fullyBlocked
    fun needsReview(autoSkip: Boolean) = heroWarnings.isNotEmpty() || (!autoSkip && warnings.isNotEmpty())
}
internal class ReviewNeeded(val plan: InjectionPlan) : Exception()

/** Preflight the full selection before touching the destination. Earlier entries keep shared paths. */
internal class Injection(private val library: PackageLibrary, private val target: Game?) {
    fun prepare(selection: List<Selection>, progress: Progress): InjectionPlan {
        val saved = library.list(target)
        val reserved = library.ownedPaths(target).toMutableList()
        val steps = mutableListOf<InjectionStep>()
        val fullyBlocked = mutableListOf<InjectionStep>()
        val notes = mutableListOf<String>()
        val used = mutableSetOf<String>()
        val heroWarnings = mutableListOf<String>()
        val occupied = mutableMapOf<String, MutableSet<String>>()
        for (skin in saved.filter { it.applied }) {
            for (pair in skin.pairings) {
                occupied.getOrPut(pair.substringBefore(':')) { linkedSetOf() }.add(skin.name)
            }
        }
        for ((index, item) in selection.withIndex()) {
            val label = item.label
            val skin = "${index + 1}/${selection.size} • $label"
            progress(ProgressUpdate(Stage.CHECK, index, selection.size, skin = skin))
            val copy = item.saved(saved)
            if (copy == null) {
                notes += "Skipped • $label\nDownload this skin first"
                continue
            }
            if (copy.applied) {
                notes += "Already applied • $label"
                continue
            }
            val id = copy.id
            if (!used.add(id)) {
                notes += "Duplicate ZIP • $label"
                continue
            }
            val paths = try {
                library.paths(id)
            } catch (e: Exception) {
                notes += "Skipped • $label\n${e.message}"
                continue
            }
            val blocked = conflicts(paths, reserved)
            val available = paths - blocked.toSet()
            val step = InjectionStep(label, id, blocked)
            if (available.isEmpty()) {
                fullyBlocked += step
                notes += "All files conflict • $label\n${blocked.joinToString("\n")}"
                continue
            }
            // Check the hero even when both ZIPs have completely different paths.
            val existing = occupied.getOrPut(item.pair.hero) { linkedSetOf() }
            if (existing.isNotEmpty()) {
                heroWarnings += "$label\nOther skins on this hero · ${existing.joinToString()}"
            }
            existing.add(label)
            steps += step
            reserved += available
        }
        return InjectionPlan(target, steps, notes, fullyBlocked, heroWarnings)
    }

    /** Each skin commits independently. A failed write leaves prior successes restorable. */
    fun run(plan: InjectionPlan, game: GameAssets?, progress: Progress): List<String> {
        check(plan.target == target && (game == null) == (target == null))
        val results = mutableListOf<String>()
        val details = mutableListOf<String>()
        for ((index, step) in plan.steps.withIndex()) {
            val skin = "${index + 1}/${plan.steps.size} • ${step.label}"
            val report: Progress = { update ->
                // Give each skin equal weight, including its backup work on game destinations.
                progress(update.copy(done = index * update.total + update.done,
                    total = plan.steps.size * update.total, skin = skin))
            }
            try {
                progress(ProgressUpdate(Stage.INJECT, index, plan.steps.size, skin = skin))
                val paths = step.conflicts
                val files = if (target == null) library.apply(step.id, report, paths)
                    else library.applyGame(step.id, target, checkNotNull(game), report, paths)
                val skipped = paths.size
                progress(ProgressUpdate(Stage.INJECT, index + 1, plan.steps.size, skin = skin))
                results += "Injected • ${step.label}\n${files.size - skipped} files • $skipped skipped"
                details += step.label
                details += files
            } catch (e: Exception) {
                results += "Stopped • ${step.label}\n${e.message}"
                // Later approvals may depend on this skin owning its planned files.
                results += plan.steps.drop(index + 1).map { "Not attempted • ${it.label}" }
                break
            }
        }
        return results + plan.notes + if (details.isEmpty()) emptyList() else listOf("File details") + details
    }
}
