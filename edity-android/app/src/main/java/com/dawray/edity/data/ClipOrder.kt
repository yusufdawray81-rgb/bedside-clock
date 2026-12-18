package com.dawray.edity.data

/**
 * Clips are edited in the order they were picked. These helpers keep that
 * order: picking adds to the end (no duplicates), removing closes the gap.
 */
object ClipOrder {
    fun <T> add(current: List<T>, picked: List<T>): List<T> =
        current + picked.filter { it !in current }.distinct()

    fun <T> remove(current: List<T>, item: T): List<T> = current.filterNot { it == item }

    /** 1-based number shown on a clip, or null if it is not selected. */
    fun <T> numberOf(current: List<T>, item: T): Int? =
        current.indexOf(item).takeIf { it >= 0 }?.plus(1)
}
