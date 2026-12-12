package com.maxrave.kotlinytmusicscraper.pages

import com.maxrave.kotlinytmusicscraper.models.YTItem

data class BrowseResult(
    val title: String?,
    val items: List<Item>,
    val continuation: String? = null,
) {
    data class Item(
        val title: String?,
        val items: List<YTItem>,
        /** Mood & genre buttons: not [YTItem]s, so they ride alongside. */
        val moods: List<MoodAndGenres.Item> = emptyList(),
    )
}