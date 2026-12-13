package com.maxrave.domain.data.model.home.chart

data class Chart(
    val artists: Artists,
    val countries: Countries?,
    val listChartItem: List<ChartItemPlaylist>,
    // Null where the country's chart carries no podcast shelf (only the US one does, so far).
    val podcasts: ChartPodcasts? = null,
    val songShelves: List<ChartSongShelf> = emptyList(),
    val categories: List<ChartCategory> = emptyList(),
)

/** One independently browsable category returned by YouTube Music Charts. */
data class ChartCategory(
    val title: String,
    val artists: List<ItemArtist> = emptyList(),
    val listChartItem: List<ChartItemPlaylist> = emptyList(),
    val podcasts: ChartPodcasts? = null,
    val songShelves: List<ChartSongShelf> = emptyList(),
)

/**
 * A ranked shelf of podcast shows — the US chart's "Weekly top podcast shows". Its rows have the
 * artist chart's shape (rank, title, thumbnail, browseId), so they reuse [ItemArtist]; there,
 * [ItemArtist.subscribers] carries the show's author instead of a subscriber count.
 */
data class ChartPodcasts(
    val title: String,
    val shows: List<ItemArtist>,
)

/** A ranked chart shelf containing individual song rows rather than playlist cards. */
data class ChartSongShelf(
    val title: String,
    val tracks: List<com.maxrave.domain.data.model.browse.album.Track>,
)
