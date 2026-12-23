package com.dawray.edity.edit

import com.dawray.edity.plan.EditPlan

/** Changing what a caption says. */
object CaptionOps {
    /**
     * Retypes the caption made of [indices] (places in plan.words). The same number of
     * words keeps every word's timing; more or fewer share the time out by length.
     */
    fun retype(plan: EditPlan, indices: List<Int>, text: String): EditPlan {
        val old = indices.sorted().mapNotNull { i -> plan.words.getOrNull(i)?.let { i to it } }
        val typed = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (old.isEmpty() || typed.isEmpty()) return plan
        val list = plan.words.toMutableList()
        if (typed.size == old.size) {
            old.forEachIndexed { k, (i, w) -> list[i] = w.copy(text = typed[k]) }
            return plan.copy(words = list)
        }
        val first = old.first().second
        val from = first.t
        val length = (old.last().second.end - from).coerceAtLeast(0.05)
        val letters = typed.sumOf { it.length + 1 }.toDouble()
        var t = from
        val fresh = typed.map { w ->
            val d = length * (w.length + 1) / letters
            first.copy(t = t, d = d, text = w).also { t += d }
        }
        old.reversed().forEach { (i, _) -> list.removeAt(i) }
        list.addAll(old.first().first, fresh)
        return plan.copy(words = list)
    }
}
