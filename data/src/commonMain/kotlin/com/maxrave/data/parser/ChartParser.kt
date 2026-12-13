package com.maxrave.data.parser

import com.maxrave.domain.data.model.browse.artist.ResultPlaylist
import com.maxrave.domain.data.model.home.chart.Artists
import com.maxrave.domain.data.model.home.chart.Chart
import com.maxrave.domain.data.model.home.chart.ChartItemPlaylist
import com.maxrave.domain.data.model.home.chart.ChartPodcasts
import com.maxrave.domain.data.model.home.chart.ChartSongShelf
import com.maxrave.data.mapping.toTrack
import com.maxrave.domain.data.model.home.chart.ItemArtist
import com.maxrave.kotlinytmusicscraper.models.MusicCarouselShelfRenderer
import com.maxrave.kotlinytmusicscraper.models.MusicShelfRenderer
import com.maxrave.kotlinytmusicscraper.parser.toSongItem
import com.maxrave.kotlinytmusicscraper.models.SectionListRenderer

internal fun parseChart(data: SectionListRenderer?): Chart? {
    val content = data?.contents ?: return null
    val listArtistItem: ArrayList<ItemArtist> = arrayListOf()
    val listItemPlaylist: ArrayList<ChartItemPlaylist> = arrayListOf()
    var podcasts: ChartPodcasts? = null
    val songShelves: ArrayList<ChartSongShelf> = arrayListOf()
    content.forEach {
        val contents = it.musicCarouselShelfRenderer?.contents ?: return@forEach
        val pageType =
            contents
                .firstOrNull()
                ?.musicResponsiveListItemRenderer
                ?.navigationEndpoint
                ?.browseEndpoint
                ?.browseEndpointContextSupportedConfigs
                ?.browseEndpointContextMusicConfig
                ?.pageType
        if (pageType == "MUSIC_PAGE_TYPE_ARTIST") {
            parseArtistChart(contents)?.let { listArtistItem.addAll(it) }
        } else if (pageType == "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE") {
            // Same ranked rows as the artist chart; the second column is the show's author.
            parseArtistChart(contents)?.takeIf { shows -> shows.isNotEmpty() }?.let { shows ->
                podcasts =
                    ChartPodcasts(
                        title =
                            it.musicCarouselShelfRenderer
                                ?.header
                                ?.musicCarouselShelfBasicHeaderRenderer
                                ?.title
                                ?.runs
                                ?.firstOrNull()
                                ?.text ?: "",
                        shows = shows,
                    )
            }
        } else {
            val tracks = contents.mapNotNull { contentItem ->
                val renderer = contentItem.musicResponsiveListItemRenderer ?: return@mapNotNull null
                MusicShelfRenderer.Content(
                    musicResponsiveListItemRenderer = renderer,
                    musicMultiRowListItemRenderer = null,
                    continuationItemRenderer = null,
                ).toSongItem()?.toTrack()
            }
            if (tracks.isNotEmpty()) {
                songShelves.add(
                    ChartSongShelf(
                        title = it.musicCarouselShelfRenderer
                            ?.header
                            ?.musicCarouselShelfBasicHeaderRenderer
                            ?.title
                            ?.runs
                            ?.firstOrNull()
                            ?.text ?: "",
                        tracks = tracks,
                    ),
                )
            }
            // Chart playlists use two-row cards; song charts use responsive list rows.
            val playlists =
                contents.mapNotNull { contentItem ->
                    val item = contentItem.musicTwoRowItemRenderer ?: return@mapNotNull null
                    ResultPlaylist(
                        id = item.navigationEndpoint?.browseEndpoint?.browseId ?: return@mapNotNull null,
                        thumbnails =
                            item.thumbnailRenderer
                                ?.musicThumbnailRenderer
                                ?.thumbnail
                                ?.thumbnails
                                ?.toListThumbnail() ?: emptyList(),
                        title = item.title?.runs?.firstOrNull()?.text ?: "",
                        author = item.subtitle?.runs?.joinToString(separator = " ") { it.text } ?: "",
                    )
                }
            if (playlists.isNotEmpty()) {
                listItemPlaylist.add(
                    ChartItemPlaylist(
                        title =
                            it.musicCarouselShelfRenderer
                                ?.header
                                ?.musicCarouselShelfBasicHeaderRenderer
                                ?.title
                                ?.runs
                                ?.firstOrNull()
                                ?.text ?: "",
                        playlists = playlists,
                    ),
                )
            }
        }
    }
    // YouTube Music frequently serves chart collections as gridRenderer rather than
    // musicCarouselShelfRenderer. Keep these collections instead of silently dropping them.
    content.forEach { section ->
        val grid = section.gridRenderer ?: return@forEach
        val title = grid.header?.gridHeaderRenderer?.title?.runs?.joinToString("") { it.text }.orEmpty()
        val playlists = grid.items.mapNotNull { gridItem ->
            val item = gridItem.musicTwoRowItemRenderer ?: return@mapNotNull null
            val id = item.navigationEndpoint?.browseEndpoint?.browseId ?: return@mapNotNull null
            val itemTitle = item.title?.runs?.joinToString("") { it.text }.orEmpty()
            if (itemTitle.isBlank()) return@mapNotNull null
            ResultPlaylist(
                id = id,
                thumbnails = item.thumbnailRenderer?.musicThumbnailRenderer?.thumbnail?.thumbnails?.toListThumbnail() ?: emptyList(),
                title = itemTitle,
                author = item.subtitle?.runs?.joinToString(" ") { it.text }.orEmpty(),
            )
        }
        if (playlists.isNotEmpty()) {
            listItemPlaylist.add(ChartItemPlaylist(title = title, playlists = playlists))
        }
    }
    return Chart(
        artists = Artists(itemArtists = listArtistItem, playlist = ""),
        countries = null,
        listChartItem = listItemPlaylist,
        podcasts = podcasts,
        songShelves = songShelves,
    )
}

internal fun parseArtistChart(contents: List<MusicCarouselShelfRenderer.Content>?): ArrayList<ItemArtist>? =
    if (contents != null) {
        val artists: ArrayList<ItemArtist> = arrayListOf()
        for (i in contents.indices) {
            val content = contents[i]
            if (content.musicResponsiveListItemRenderer != null) {
                val title =
                    content.musicResponsiveListItemRenderer
                        ?.flexColumns
                        ?.get(0)
                        ?.musicResponsiveListItemFlexColumnRenderer
                        ?.text
                        ?.runs
                        ?.get(
                            0,
                        )?.text
                val subscriber =
                    content.musicResponsiveListItemRenderer
                        ?.flexColumns
                        ?.get(1)
                        ?.musicResponsiveListItemFlexColumnRenderer
                        ?.text
                        ?.runs
                        ?.get(
                            0,
                        )?.text
                val thumbnails =
                    content.musicResponsiveListItemRenderer
                        ?.thumbnail
                        ?.musicThumbnailRenderer
                        ?.thumbnail
                        ?.thumbnails
                val artistId =
                    content.musicResponsiveListItemRenderer
                        ?.navigationEndpoint
                        ?.browseEndpoint
                        ?.browseId
                artists.add(
                    ItemArtist(
                        browseId = artistId ?: "",
                        rank = "${i + 1}",
                        subscribers = subscriber ?: "",
                        thumbnails = thumbnails?.toListThumbnail() ?: listOf(),
                        title = title ?: "",
                        trend = "",
                    ),
                )
            }
        }
        artists
    } else {
        null
    }