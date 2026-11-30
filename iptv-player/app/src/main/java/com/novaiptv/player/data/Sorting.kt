package com.novaiptv.player.data

import com.novaiptv.player.i18n.tr
import java.text.Collator

/** Sort orders of the movie and series lists (the provider's order by default). */
enum class SortOrder(private val labelKey: String) {
    DEFAULT("Provider order"), ADDED("Recently added"), NAME("A–Z"), YEAR("Year"), RATING("Rating");

    val label: String get() = tr(labelKey)
    fun next(): SortOrder = entries[(ordinal + 1) % entries.size]
}

object Sorting {
    private val collator: Collator get() = Collator.getInstance().apply { strength = Collator.PRIMARY }

    /**
     * Sorts [items]. "Recently added" uses the provider's date when known, otherwise the end of the playlist
     * first (providers append new titles). Unknown years / ratings go last.
     */
    fun <T> sort(
        items: List<T>, order: SortOrder,
        name: (T) -> String, year: (T) -> Int?, rating: (T) -> Double?, added: (T) -> Long?,
    ): List<T> = when (order) {
        SortOrder.DEFAULT -> items
        SortOrder.NAME -> items.sortedWith { a, b -> collator.compare(name(a), name(b)) }
        SortOrder.YEAR -> items.sortedWith(compareBy<T> { year(it) == null }.thenByDescending { year(it) ?: 0 })
        SortOrder.RATING -> items.withIndex().sortedWith(
            compareBy<IndexedValue<T>> { rating(it.value) == null }.thenByDescending { rating(it.value) ?: 0.0 }.thenBy { it.index },
        ).map { it.value }
        SortOrder.ADDED -> items.withIndex().sortedWith(
            compareByDescending<IndexedValue<T>> { added(it.value) ?: Long.MIN_VALUE }.thenByDescending { it.index },
        ).map { it.value }
    }

    fun movies(titles: List<MovieTitle>, order: SortOrder, ratingOf: (MovieTitle) -> Double?) = sort(
        titles, order, { it.title }, { it.year }, ratingOf, { t -> t.versions.mapNotNull { it.added }.maxOrNull() },
    )

    fun shows(shows: List<Show>, order: SortOrder, yearOf: (Show) -> Int?, ratingOf: (Show) -> Double?, addedOf: (Show) -> Long?) =
        sort(shows, order, { it.name }, yearOf, ratingOf, addedOf)
}
