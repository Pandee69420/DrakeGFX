package com.example.drakegfx

import com.example.drakegfx.storage.Game
import com.example.drakegfx.storage.GameAssets
import com.example.drakegfx.storage.LocalSkin
import com.example.drakegfx.storage.PackageLibrary
import com.example.drakegfx.storage.Progress
import com.example.drakegfx.storage.conflicts

internal data class Selection(
    val pair: Pairing, val label: String, val options: List<Source> = emptyList()
) {
    fun saved(saved: List<LocalSkin>) = saved.firstOrNull { pair.key in it.pairings }
}

internal fun List<Selection>.downloadedCount(skins: List<LocalSkin>) = count { it.saved(skins) != null }

internal fun List<Selection>.appliedIds(skins: List<LocalSkin>) =
    mapNotNullTo(linkedSetOf()) { it.saved(skins)?.takeIf { skin -> skin.applied }?.id }

internal data class InjectionStep(val label: String, val id: String, val conflicts: List<String>)
internal data class InjectionPlan(
    val target: Game?, val steps: List<InjectionStep>, val notes: List<String>,
    val fullyBlocked: List<InjectionStep>
) {
    val warnings = steps.filter { it.conflicts.isNotEmpty() } + fullyBlocked
    fun needsReview(autoSkip: Boolean) = !autoSkip && warnings.isNotEmpty()
}
internal class ReviewNeeded(val plan: InjectionPlan) : Exception()

/** Preflight the full selection before touching the destination. Earlier entries keep shared paths. */
internal class Injection(private val library: PackageLibrary, private val target: Game?) {
    fun prepare(
        selection: List<Selection>, progress: Progress, fetch: (Selection, Source, Progress) -> String
    ): InjectionPlan {
        val saved = library.list(target)
        val reserved = library.ownedPaths(target).toMutableList()
        val steps = mutableListOf<InjectionStep>()
        val fullyBlocked = mutableListOf<InjectionStep>()
        val notes = mutableListOf<String>()
        val used = mutableSetOf<String>()
        for ((index, item) in selection.withIndex()) {
            val label = item.label
            val report: Progress = { _, _, text ->
                progress(index, selection.size, "Checking ${index + 1}/${selection.size} • $label\n$text")
            }
            report(0, 0, "")
            val copy = item.saved(saved)
            if (copy?.applied == true) {
                notes += "Already applied • $label"
                continue
            }
            var id = copy?.id
            var reason = if (item.options.isEmpty())
                "No source" else "Open the download page first"
            if (id == null) {
                for (source in item.options.filter { it.direct }) {
                    try {
                        id = fetch(item, source, report)
                        break
                    } catch (e: Exception) {
                        reason = "Download failed • ${e.message}"
                    }
                }
            }
            if (id == null) {
                notes += "Skipped • $label\n$reason"
                continue
            }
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
            steps += step
            reserved += available
        }
        return InjectionPlan(target, steps, notes, fullyBlocked)
    }

    /** Each skin commits independently. A failed write leaves prior successes restorable. */
    fun run(plan: InjectionPlan, game: GameAssets?, progress: Progress): List<String> {
        check(plan.target == target && (game == null) == (target == null))
        val results = mutableListOf<String>()
        val details = mutableListOf<String>()
        for ((index, step) in plan.steps.withIndex()) {
            val report: Progress = { done, total, file ->
                val part = if (total <= 0) 0 else done * 1000 / total
                progress(index * 1000 + part, plan.steps.size * 1000,
                    "Injecting ${index + 1}/${plan.steps.size} • ${step.label}\n$file")
            }
            try {
                val paths = step.conflicts
                val files = if (target == null) library.apply(step.id, report, paths)
                    else library.applyGame(step.id, target, checkNotNull(game), report, paths)
                val skipped = paths.size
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
