package com.maxrave.data.repository

import com.maxrave.data.mapping.toHomeContent
import com.maxrave.data.parser.parseChart
import com.maxrave.data.parser.parseGenreObject
import com.maxrave.data.parser.parseMixedContent
import com.maxrave.data.parser.parseMoodsMomentObject
import com.maxrave.data.parser.parseNewRelease
import com.maxrave.domain.data.model.home.BrowsePage
import com.maxrave.domain.data.model.home.HomeItem
import com.maxrave.domain.data.model.home.chart.Chart
import com.maxrave.domain.data.model.mood.Mood
import com.maxrave.domain.data.model.mood.MoodItem
import com.maxrave.domain.data.model.mood.MoodSection
import com.maxrave.domain.data.model.mood.genre.GenreObject
import com.maxrave.domain.data.model.mood.moodmoments.MoodsMomentObject
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.repository.HomeRepository
import com.maxrave.domain.utils.Resource
import com.maxrave.kotlinytmusicscraper.YouTube
import com.maxrave.logger.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * One resolved category cover plus when it was fetched.
 *
 * Kept with a timestamp because the cover is whatever playlist YouTube happened to rank first in
 * that category — it drifts, so a cached copy should expire rather than stick forever.
 */
@Serializable
private data class MoodArtwork(
    val url: String,
    val cachedAt: Long,
) {
    @OptIn(ExperimentalTime::class)
    fun isStale(): Boolean = Clock.System.now().toEpochMilliseconds() - cachedAt > MOOD_ARTWORK_TTL_MILLIS
}

private const val MOOD_ARTWORK_TTL_MILLIS = 7L * 24 * 60 * 60 * 1000

@OptIn(ExperimentalTime::class)
internal class HomeRepositoryImpl(
    private val dataStoreManager: DataStoreManager,
    private val youTube: YouTube,
) : HomeRepository {
    /**
     * Same posture as the Room converters: a cache written by an older build must not crash the
     * app after the model gains a field, so unknown keys are dropped rather than rejected.
     */
    private val moodJson =
        Json {
            ignoreUnknownKeys = true
        }

    override fun getHomeData(
        params: String?,
        viewString: String,
        songString: String,
    ): Flow<Resource<Triple<String?, List<HomeItem>, String?>>> =
        flow {
            runCatching {
                val limit = dataStoreManager.homeLimit.first()
                youTube
                    .customQuery(browseId = "FEmusic_home", params = params)
                    .onSuccess { result ->
                        val list: ArrayList<HomeItem> = arrayListOf()
                        if (result.contents
                                ?.singleColumnBrowseResultsRenderer
                                ?.tabs
                                ?.get(
                                    0,
                                )?.tabRenderer
                                ?.content
                                ?.sectionListRenderer
                                ?.contents
                                ?.get(
                                    0,
                                )?.musicCarouselShelfRenderer
                                ?.header
                                ?.musicCarouselShelfBasicHeaderRenderer
                                ?.strapline
                                ?.runs
                                ?.get(
                                    0,
                                )?.text != null
                        ) {
                            val accountName =
                                result.contents
                                    ?.singleColumnBrowseResultsRenderer
                                    ?.tabs
                                    ?.get(
                                        0,
                                    )?.tabRenderer
                                    ?.content
                                    ?.sectionListRenderer
                                    ?.contents
                                    ?.get(
                                        0,
                                    )?.musicCarouselShelfRenderer
                                    ?.header
                                    ?.musicCarouselShelfBasicHeaderRenderer
                                    ?.strapline
                                    ?.runs
                                    ?.get(
                                        0,
                                    )?.text ?: ""
                            val accountThumbUrl =
                                result.contents
                                    ?.singleColumnBrowseResultsRenderer
                                    ?.tabs
                                    ?.get(
                                        0,
                                    )?.tabRenderer
                                    ?.content
                                    ?.sectionListRenderer
                                    ?.contents
                                    ?.get(
                                        0,
                                    )?.musicCarouselShelfRenderer
                                    ?.header
                                    ?.musicCarouselShelfBasicHeaderRenderer
                                    ?.thumbnail
                                    ?.musicThumbnailRenderer
                                    ?.thumbnail
                                    ?.thumbnails
                                    ?.get(
                                        0,
                                    )?.url
                                    ?.replace("s88", "s352") ?: ""
                            if (accountName != "" && accountThumbUrl != "") {
                                dataStoreManager.putString("AccountName", accountName)
                                dataStoreManager.putString("AccountThumbUrl", accountThumbUrl)
                            }
                        }
                        val continueParam =
                            result.contents
                                ?.singleColumnBrowseResultsRenderer
                                ?.tabs
                                ?.get(
                                    0,
                                )?.tabRenderer
                                ?.content
                                ?.sectionListRenderer
                                ?.continuations
                                ?.get(
                                    0,
                                )?.nextContinuationData
                                ?.continuation
                        val data =
                            result.contents
                                ?.singleColumnBrowseResultsRenderer
                                ?.tabs
                                ?.get(
                                    0,
                                )?.tabRenderer
                                ?.content
                                ?.sectionListRenderer
                                ?.contents
                        list.addAll(
                            parseMixedContent(
                                data,
                                viewString,
                                songString,
                            ),
                        )
//                        var count = 0
//                        while (count < limit && continueParam != null) {
//                            youTube
//                                .customQuery(browseId = "", continuation = continueParam)
//                                .onSuccess { response ->
//                                    continueParam =
//                                        response.continuationContents
//                                            ?.sectionListContinuation
//                                            ?.continuations
//                                            ?.get(
//                                                0,
//                                            )?.nextContinuationData
//                                            ?.continuation
//                                    Logger.d("Repository", "continueParam: $continueParam")
//                                    val dataContinue =
//                                        response.continuationContents?.sectionListContinuation?.contents
//                                    list.addAll(
//                                        parseMixedContent(
//                                            dataContinue,
//                                            viewString,
//                                            songString,
//                                        ),
//                                    )
//                                    count++
//                                    Logger.d("Repository", "count: $count")
//                                }.onFailure {
//                                    Logger.e("Repository", "Error: ${it.message}")
//                                    count++
//                                }
//                        }
                        Logger.d("Repository", "List size: ${list.size}")
                        val background = result.background?.musicThumbnailRenderer?.getThumbnailUrl()
                        emit(Resource.Success(Triple(continueParam, list.toList(), background)))
                    }.onFailure { error ->
                        emit(Resource.Error<Triple<String?, List<HomeItem>, String?>>(error.message.toString()))
                    }
            }
        }.flowOn(Dispatchers.IO)

    override fun getHomeDataContinue(
        continueParam: String,
        viewString: String,
        songString: String
    ): Flow<Resource<Pair<String?, List<HomeItem>>>> = flow {
        youTube
            .customQuery(browseId = "", continuation = continueParam)
            .onSuccess { response ->
                val newContinueParam =
                    response.continuationContents
                        ?.sectionListContinuation
                        ?.continuations
                        ?.get(
                            0,
                        )?.nextContinuationData
                        ?.continuation
                Logger.d("Repository", "continueParam: $continueParam")
                val dataContinue =
                    response.continuationContents?.sectionListContinuation?.contents
                val list =
                    parseMixedContent(
                        dataContinue,
                        viewString,
                        songString,
                    )
                emit(Resource.Success(newContinueParam to list))
            }.onFailure {
                emit(Resource.Error<Pair<String?, List<HomeItem>>>(it.message.toString()))
            }
    }.flowOn(Dispatchers.IO)

    override fun getNewRelease(
        newReleaseString: String,
        musicVideoString: String,
    ): Flow<Resource<List<HomeItem>>> =
        flow {
            youTube
                .newRelease()
                .onSuccess { result ->
                    emit(Resource.Success<List<HomeItem>>(parseNewRelease(result, newReleaseString, musicVideoString)))
                }.onFailure { error ->
                    emit(Resource.Error<List<HomeItem>>(error.message.toString()))
                }
        }.flowOn(Dispatchers.IO)

    override fun getChartData(countryCode: String): Flow<Resource<Chart>> =
        flow {
            runCatching {
                youTube
                    .customQuery("FEmusic_charts", country = countryCode)
                    .onSuccess { result ->
                        val data =
                            result.contents
                                ?.singleColumnBrowseResultsRenderer
                                ?.tabs
                                ?.get(
                                    0,
                                )?.tabRenderer
                                ?.content
                                ?.sectionListRenderer
                        val chart = parseChart(data)
                        if (chart != null) {
                            // Each chip is an independent chart browse endpoint. Preserve
                            // the selected response and every successfully fetched category.
                            val chips = data?.header?.chipCloudRenderer?.chips.orEmpty()
                            val selectedTitle = chips.firstOrNull {
                                it.chipCloudChipRenderer.isSelected == true
                            }?.chipCloudChipRenderer?.text?.runs
                                ?.joinToString("") { it.text }
                                ?.takeIf { it.isNotBlank() } ?: "Trending"
                            val otherCategories = chips
                                .filterNot { it.chipCloudChipRenderer.isSelected == true }
                                .mapNotNull { chip ->
                                    val renderer = chip.chipCloudChipRenderer
                                    val endpoint = renderer.navigationEndpoint.browseEndpoint
                                        ?: return@mapNotNull null
                                    val title = renderer.text?.runs?.joinToString("") { it.text }.orEmpty()
                                    if (endpoint.browseId.isBlank() || title.isBlank()) return@mapNotNull null
                                    runCatching {
                                        youTube.customQuery(
                                            browseId = endpoint.browseId,
                                            params = endpoint.params,
                                            country = countryCode,
                                        ).getOrNull()?.let { response ->
                                            val section = response.contents
                                                ?.singleColumnBrowseResultsRenderer
                                                ?.tabs?.firstOrNull()?.tabRenderer
                                                ?.content?.sectionListRenderer
                                            title to parseChart(section)
                                        }
                                    }.getOrNull()?.let { (title, parsed) ->
                                        parsed?.let { title to it }
                                    }
                                }
                            val categories = buildList {
                                add(
                                    com.maxrave.domain.data.model.home.chart.ChartCategory(
                                        title = selectedTitle,
                                        artists = chart.artists.itemArtists,
                                        listChartItem = chart.listChartItem,
                                        podcasts = chart.podcasts,
                                        songShelves = chart.songShelves,
                                    ),
                                )
                                otherCategories.forEach { (title, value) ->
                                    add(
                                        com.maxrave.domain.data.model.home.chart.ChartCategory(
                                            title = title,
                                            artists = value.artists.itemArtists,
                                            listChartItem = value.listChartItem,
                                            podcasts = value.podcasts,
                                            songShelves = value.songShelves,
                                        ),
                                    )
                                }
                            }.distinctBy { it.title.lowercase() }
                            emit(Resource.Success<Chart>(chart.copy(categories = categories)))
                        } else {
                            emit(Resource.Error<Chart>("Error"))
                        }
                    }.onFailure { error ->
                        emit(Resource.Error<Chart>(error.message.toString()))
                    }
            }
        }.flowOn(Dispatchers.IO)

    override fun getMoodAndMomentsData(): Flow<Resource<Mood>> =
        flow {
            // Serve the cached copy first so the grid paints instantly; the network result is
            // emitted right after and overwrites it. The category list changes about as often as
            // YouTube ships a new mood, so a stale frame costs nothing while a spinner does.
            val cached =
                dataStoreManager.moodAndGenresCache
                    .first()
                    ?.let { runCatching { moodJson.decodeFromString<Mood>(it) }.getOrNull() }
            if (cached != null) {
                emit(Resource.Success<Mood>(cached))
            }
            runCatching {
                youTube
                    .moodAndGenres()
                    .onSuccess { result ->
                        // Every section is kept, in the order YouTube sent it, under its own
                        // title. Indexing result[0]/result[1] used to break the moment a
                        // signed-in account got an extra "For you" section in front.
                        val sections =
                            result.map { section ->
                                MoodSection(
                                    title = section.title,
                                    items =
                                        section.items.map { item ->
                                            MoodItem(
                                                title = item.title,
                                                params = item.endpoint.params ?: "",
                                                stripeColor = item.stripeColor,
                                            )
                                        },
                                )
                            }
                        val mood = Mood(sections)
                        emit(Resource.Success<Mood>(mood))
                        dataStoreManager.setMoodAndGenresCache(moodJson.encodeToString(mood))
                    }.onFailure { e ->
                        // Already showing the cached copy — surfacing an error over it would
                        // replace working content with an error state.
                        if (cached == null) {
                            emit(Resource.Error<Mood>(e.message.toString()))
                        }
                    }
            }
        }.flowOn(Dispatchers.IO)

    override fun getMoodCategoryArtwork(params: String): Flow<String?> =
        flow {
            val cache = readMoodArtworkCache()
            val hit = cache[params]
            if (hit != null && !hit.isStale()) {
                emit(hit.url)
                return@flow
            }
            val resolved =
                youTube
                    .customQuery(
                        browseId = "FEmusic_moods_and_genres_category",
                        params = params,
                    ).getOrNull()
                    ?.let { parseMoodsMomentObject(it) }
                    ?.items
                    ?.firstNotNullOfOrNull { section ->
                        section.contents
                            .firstNotNullOfOrNull { it.thumbnails?.lastOrNull()?.url }
                    }
            emit(resolved)
            if (resolved != null) {
                dataStoreManager.setMoodArtworkCache(
                    moodJson.encodeToString(
                        cache + (params to MoodArtwork(resolved, Clock.System.now().toEpochMilliseconds())),
                    ),
                )
            }
        }.flowOn(Dispatchers.IO)

    private suspend fun readMoodArtworkCache(): Map<String, MoodArtwork> =
        dataStoreManager.moodArtworkCache
            .first()
            ?.let { runCatching { moodJson.decodeFromString<Map<String, MoodArtwork>>(it) }.getOrNull() }
            .orEmpty()

    override fun getMoodData(params: String): Flow<Resource<MoodsMomentObject>> =
        flow {
            runCatching {
                youTube
                    .customQuery(
                        browseId = "FEmusic_moods_and_genres_category",
                        params = params,
                    ).onSuccess { result ->
                        val data = parseMoodsMomentObject(result)
                        if (data != null) {
                            emit(Resource.Success<MoodsMomentObject>(data))
                        } else {
                            emit(Resource.Error<MoodsMomentObject>("Error"))
                        }
                    }.onFailure { e ->
                        emit(Resource.Error<MoodsMomentObject>(e.message.toString()))
                    }
            }
        }.flowOn(Dispatchers.IO)

    override fun getGenreData(params: String): Flow<Resource<GenreObject>> =
        flow {
            runCatching {
                youTube
                    .customQuery(
                        browseId = "FEmusic_moods_and_genres_category",
                        params = params,
                    ).onSuccess { result ->
                        val data = parseGenreObject(result)
                        if (data != null) {
                            emit(Resource.Success<GenreObject>(data))
                        } else {
                            emit(Resource.Error<GenreObject>("Error"))
                        }
                    }.onFailure { e ->
                        emit(Resource.Error<GenreObject>(e.message.toString()))
                    }
            }
        }.flowOn(Dispatchers.IO)

    override fun getBrowsePage(
        browseId: String,
        params: String?,
        songString: String,
    ): Flow<Resource<BrowsePage>> =
        flow {
            val firstPage = youTube.browse(browseId = browseId, params = params, songString = songString)
                .getOrElse { error ->
                    emit(Resource.Error<BrowsePage>(error.message ?: "Could not load browse page"))
                    return@flow
                }
            val allItems = firstPage.items.flatMap { it.items }.toMutableList()
            val seenIds = allItems.mapTo(mutableSetOf()) { it.id }
            var continuation = firstPage.continuation
            var pagesLoaded = 0
            while (continuation != null && pagesLoaded < 50) {
                val nextPage = youTube.browseContinuation(continuation, songString).getOrElse { error ->
                    emit(Resource.Error<BrowsePage>(error.message ?: "Could not load the next catalogue page"))
                    return@flow
                }
                nextPage.items.flatMap { it.items }.forEach { item ->
                    if (seenIds.add(item.id)) allItems.add(item)
                }
                val nextContinuation = nextPage.continuation
                if (nextContinuation == continuation) break
                continuation = nextContinuation
                pagesLoaded++
            }
            emit(
                Resource.Success(
                    BrowsePage(
                        title = firstPage.title,
                        contents = allItems.map { it.toHomeContent() },
                        moods =
                            firstPage.items.flatMap { it.moods }.map { item ->
                                MoodItem(
                                    title = item.title,
                                    params = item.endpoint.params ?: "",
                                    stripeColor = item.stripeColor,
                                )
                            },
                    ),
                ),
            )
        }.flowOn(Dispatchers.IO)
}
