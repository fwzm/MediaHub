package com.mediahub.feature.detail

import androidx.lifecycle.SavedStateHandle
import com.mediahub.core.database.prefs.UserPreferencesRepository
import com.mediahub.core.database.repository.ProgressStore
import com.mediahub.core.database.repository.ServerStore
import com.mediahub.core.logging.LogTag
import com.mediahub.core.logging.Logger
import com.mediahub.feature.detail.source.CanonicalSourceResolver
import com.mediahub.model.ExternalIds
import com.mediahub.model.MediaDetail
import com.mediahub.model.MediaItem
import com.mediahub.model.MediaLibrary
import com.mediahub.model.MediaServer
import com.mediahub.model.MediaType
import com.mediahub.model.MediaVersion
import com.mediahub.model.PageRequest
import com.mediahub.model.PagedResult
import com.mediahub.model.PlaybackProgress
import com.mediahub.model.ServerType
import com.mediahub.model.UserData
import com.mediahub.model.UserPreferences
import com.mediahub.provider.api.ConnectionStatus
import com.mediahub.provider.api.MediaDetailProvider
import com.mediahub.provider.api.MediaLibraryProvider
import com.mediahub.provider.api.MediaProvider
import com.mediahub.provider.api.MediaProviderFactory
import com.mediahub.provider.api.MediaProviderRegistry
import com.mediahub.provider.api.ProviderDescriptor
import com.mediahub.provider.api.ProviderException
import com.mediahub.provider.api.ProviderHandle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        kotlinx.coroutines.Dispatchers.setMain(testDispatcher)
    }

    private class FakeLogger : Logger {
        override fun d(tag: LogTag, message: String) {}
        override fun i(tag: LogTag, message: String) {}
        override fun w(tag: LogTag, message: String, throwable: Throwable?) {}
        override fun e(tag: LogTag, message: String, throwable: Throwable?) {}
    }

    private class FakePreferences(
        val state: MutableStateFlow<UserPreferences> = MutableStateFlow(UserPreferences()),
    ) : UserPreferencesRepository {
        override val flow: Flow<UserPreferences> = state
        override suspend fun update(transform: (UserPreferences) -> UserPreferences) {
            state.value = transform(state.value)
        }
    }

    private val testServer = MediaServer(
        id = "srv", name = "Test", type = ServerType.EMBY,
        baseUrl = "https://example.com", createdAtEpochMs = 0L,
    )

    private val stubDescriptor = ProviderDescriptor(
        id = "emby", serverType = ServerType.EMBY, displayName = "Emby",
        category = com.mediahub.provider.api.ProviderCategory.MEDIA_SERVER,
        declaredCapabilities = setOf(
            com.mediahub.provider.api.ProviderCapability.DETAIL,
            com.mediahub.provider.api.ProviderCapability.LIBRARY,
            com.mediahub.provider.api.ProviderCapability.IDENTITY_LOOKUP,
        ),
        authMethod = com.mediahub.provider.api.AuthMethod.USERNAME_PASSWORD,
        status = com.mediahub.provider.api.ProviderStatus.STABLE,
    )

    private fun fakeProvider(): MediaProvider = object : MediaProvider {
        override val serverId = "srv"
        override val type = ServerType.EMBY
        override val displayName = "Test"
        override val descriptor = stubDescriptor
        override suspend fun testConnection() = ConnectionStatus.Unknown
    }

    private fun fakeServerStore(): ServerStore = object : ServerStore {
        override fun observeServers(): Flow<List<MediaServer>> = flowOf(emptyList())
        override suspend fun getServer(id: String): MediaServer? = testServer
    }

    private fun makeItem(
        id: String, type: MediaType, seasonNumber: Int? = null,
        episodeNumber: Int? = null, runtimeMs: Long? = null,
        playedPercentage: Double? = null, playCount: Int = 0,
        playbackPositionMs: Long = 0L,
    ): MediaItem = MediaItem(
        serverId = "srv", id = id, type = type, title = id,
        seasonNumber = seasonNumber, episodeNumber = episodeNumber,
        runtimeMs = runtimeMs,
        userData = UserData(
            playedPercentage = playedPercentage,
            playCount = playCount,
            playbackPositionMs = playbackPositionMs,
        ),
    )

    /** 条目 72：内存版进度仓储，只实现详情页需要的读契约。 */
    private class FakeProgressStore(
        val data: MutableMap<String, PlaybackProgress> = mutableMapOf(),
    ) : ProgressStore {
        override fun observeContinueWatching(limit: Int): Flow<List<PlaybackProgress>> =
            flowOf(data.values.toList())

        override suspend fun getResume(serverId: String, itemId: String): Long? =
            data["$serverId/$itemId"]?.positionMs

        override suspend fun save(progress: PlaybackProgress) {
            data["${progress.serverId}/${progress.itemId}"] = progress
        }

        override suspend fun get(serverId: String, itemId: String): PlaybackProgress? =
            data["$serverId/$itemId"]

        override suspend fun clearAll(): Int {
            val count = data.size
            data.clear()
            return count
        }
    }

    private fun createViewModel(
        detail: MediaDetail,
        libraryItems: Map<String, List<MediaItem>> = emptyMap(),
        libraryProvider: MediaLibraryProvider? = null,
        libraryNull: Boolean = false,
        identityLookup: com.mediahub.provider.api.MediaIdentityLookupProvider? = null,
        preferences: UserPreferencesRepository = FakePreferences(),
        progressStore: ProgressStore = FakeProgressStore(),
    ): DetailViewModel {
        val savedStateHandle = SavedStateHandle(mapOf("serverId" to "srv", "itemId" to "dGVzdA"))
        val lib = when {
            libraryNull -> null
            libraryProvider != null -> libraryProvider
            else -> object : MediaLibraryProvider {
                override suspend fun getLibraries() = emptyList<MediaLibrary>()
                override suspend fun getItems(libraryId: String, page: PageRequest): PagedResult<MediaItem> {
                    val items = libraryItems[libraryId] ?: emptyList()
                    return PagedResult(items = items, totalCount = items.size, hasMore = false, nextOffset = null)
                }
                override suspend fun getSeasons(seriesId: String) = error("legacy")
                override suspend fun getEpisodes(seasonId: String) = error("legacy")
            }
        }
        val detailProvider = object : MediaDetailProvider {
            override suspend fun getItemDetail(itemId: String) = detail
        }
        val registry = object : MediaProviderRegistry {
            override fun factoryFor(type: ServerType) = null
            override val supportedTypes = emptySet<ServerType>()
            override fun descriptors() = emptyList<ProviderDescriptor>()
            override fun create(server: MediaServer): ProviderHandle {
                return ProviderHandle(
                    provider = fakeProvider(),
                    detail = detailProvider,
                    library = lib,
                    identityLookup = identityLookup,
                )
            }
        }
        return DetailViewModel(
            savedStateHandle,
            fakeServerStore(),
            registry,
            CanonicalSourceResolver(fakeServerStore(), registry, FakeLogger()),
            FakeLogger(),
            preferences,
            progressStore,
        )
    }

    // ---- 条目 72：详情页回读本地进度（已缓存 / 本地内容） ----

    private fun storedProgress(
        itemId: String = "test",
        positionMs: Long = 120_000L,
        durationMs: Long = 600_000L,
    ) = PlaybackProgress(
        serverId = "srv",
        itemId = itemId,
        positionMs = positionMs,
        durationMs = durationMs,
        isPaused = true,
        updatedAtEpochMs = 1_000L,
    )

    @Test
    fun `local progress is surfaced after the detail loads`() = runTest(testDispatcher) {
        val progress = storedProgress()
        val store = FakeProgressStore(mutableMapOf("srv/test" to progress))

        val vm = createViewModel(
            MediaDetail(item = makeItem("m1", MediaType.MOVIE)),
            progressStore = store,
        )
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(
            "已缓存/本地内容没有远端进度，详情页必须显示本地快照的续播位置",
            progress,
            vm.localProgress.value,
        )
    }

    @Test
    fun `refreshLocalProgress picks up progress written while playing`() = runTest(testDispatcher) {
        val store = FakeProgressStore()
        val vm = createViewModel(
            MediaDetail(item = makeItem("m1", MediaType.MOVIE)),
            progressStore = store,
        )
        testDispatcher.scheduler.advanceUntilIdle()
        assertNull(vm.localProgress.value)

        // 模拟播放器回写本地快照后回到详情页。
        store.data["srv/test"] = storedProgress(positionMs = 300_000L)
        vm.refreshLocalProgress()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(300_000L, vm.localProgress.value?.positionMs)
    }

    @Test
    fun `finished playback is not offered as resume`() = runTest(testDispatcher) {
        val store = FakeProgressStore(
            mutableMapOf("srv/test" to storedProgress(positionMs = 600_000L, durationMs = 600_000L)),
        )
        val vm = createViewModel(
            MediaDetail(item = makeItem("m1", MediaType.MOVIE)),
            progressStore = store,
        )
        testDispatcher.scheduler.advanceUntilIdle()

        assertNull("看完的内容不应再显示继续播放", vm.localProgress.value)
    }

    @Test
    fun `progress read failure degrades to null and keeps the detail usable`() = runTest(testDispatcher) {
        val failing = object : ProgressStore by FakeProgressStore() {
            override suspend fun get(serverId: String, itemId: String): PlaybackProgress? =
                error("db unavailable")
        }

        val vm = createViewModel(
            MediaDetail(item = makeItem("m1", MediaType.MOVIE)),
            progressStore = failing,
        )
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value is DetailUiState.Content)
        assertNull(vm.localProgress.value)
    }

    @Test
    fun movieDetailDoesNotCallLibrary() = runTest(testDispatcher) {
        val movieItem = makeItem("m1", MediaType.MOVIE)
        val detail = MediaDetail(item = movieItem)
        val vm = createViewModel(detail)
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(vm.uiState.value is DetailUiState.Content)
        assertEquals(SeriesBrowseState(), vm.seriesState.value)
    }

    @Test
    fun sourceStateStaysIdleForItemWithoutExternalIds() = runTest(testDispatcher) {
        // 1F C1：无外部身份的 item 不发起 sibling 解析，sourceState 停在 Idle
        val vm = createViewModel(MediaDetail(item = makeItem("m1", MediaType.MOVIE)))
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(vm.uiState.value is DetailUiState.Content)
        assertEquals(SourceResolutionState.Idle, vm.sourceState.value)
    }

    // ---- 1G-C identity gate（ADR-039）：防单向 source switching ----

    /** 最小 IDENTITY_LOOKUP fake。 */
    private class FakeIdentityLookup : com.mediahub.provider.api.MediaIdentityLookupProvider {
        override suspend fun findByCanonicalKeys(
            keys: Set<com.mediahub.model.CanonicalKey>,
            page: PageRequest,
        ): PagedResult<MediaItem> = PagedResult(items = emptyList())
    }

    @Test
    fun `source resolution stays idle when active provider lacks identity lookup`() = runTest(testDispatcher) {
        // 1G-C guard：Handle 无 IDENTITY_LOOKUP（如 Jellyfin）——即使 item 携带外部身份，
        // 也不启动 resolver（防止 Jellyfin Detail → Emby 单向切源）
        val item = makeItem("m1", MediaType.MOVIE).copy(externalIds = ExternalIds(tmdb = "550"))
        val vm = createViewModel(MediaDetail(item = item), identityLookup = null)
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value is DetailUiState.Content)
        assertEquals(SourceResolutionState.Idle, vm.sourceState.value)
    }

    @Test
    fun `provider with identity lookup still starts source resolution`() = runTest(testDispatcher) {
        // Emby 路径回归：identityLookup != null → resolver 正常启动并完成（fakeServerStore
        // 无其他服务器 → Completed([seed])），guard 不误伤
        val item = makeItem("m1", MediaType.MOVIE).copy(externalIds = ExternalIds(tmdb = "550"))
        val vm = createViewModel(MediaDetail(item = item), identityLookup = FakeIdentityLookup())
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value is DetailUiState.Content)
        assertTrue(
            "identityLookup 存在时必须进入 Resolved（实际：${vm.sourceState.value}）",
            vm.sourceState.value is SourceResolutionState.Resolved,
        )
    }

    @Test
    fun seriesDetailLoadsSeasons() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-1", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val seasons = listOf(makeItem("s1", MediaType.SEASON, seasonNumber = 1), makeItem("s2", MediaType.SEASON, seasonNumber = 2))
        val vm = createViewModel(detail, libraryItems = mapOf("series-1" to seasons))
        testDispatcher.scheduler.advanceUntilIdle()
        val browse = vm.seriesState.value
        assertEquals(2, browse.seasons.size)
        assertEquals("s1", browse.selectedSeasonId)
        assertFalse(browse.seasonsLoading)
    }

    @Test
    fun mixedItemsOnlyKeepSeason() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-2", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val mixed = listOf(makeItem("s1", MediaType.SEASON, seasonNumber = 1), makeItem("mov", MediaType.MOVIE), makeItem("fold", MediaType.FOLDER))
        val vm = createViewModel(detail, libraryItems = mapOf("series-2" to mixed))
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, vm.seriesState.value.seasons.size)
        assertEquals("s1", vm.seriesState.value.seasons[0].id)
    }

    @Test
    fun seasonSortingNormalsFirstSpecialsLast() {
        val seasons = listOf(makeItem("s0", MediaType.SEASON, seasonNumber = 0), makeItem("s3", MediaType.SEASON, seasonNumber = 3), makeItem("snull", MediaType.SEASON, seasonNumber = null), makeItem("s1", MediaType.SEASON, seasonNumber = 1), makeItem("s2", MediaType.SEASON, seasonNumber = 2))
        val sorted = DetailViewModel.sortSeasons(seasons)
        assertEquals(listOf("s1", "s2", "s3", "s0", "snull"), sorted.map { it.id })
    }

    @Test
    fun defaultSelectsFirstNormalSeason() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-3", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val seasons = listOf(makeItem("s0", MediaType.SEASON, seasonNumber = 0), makeItem("s1", MediaType.SEASON, seasonNumber = 1))
        val vm = createViewModel(detail, libraryItems = mapOf("series-3" to seasons))
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals("s1", vm.seriesState.value.selectedSeasonId)
    }

    @Test
    fun onlySpecialsSelectsFirstSpecial() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-4", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val seasons = listOf(makeItem("s0", MediaType.SEASON, seasonNumber = 0))
        val vm = createViewModel(detail, libraryItems = mapOf("series-4" to seasons))
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals("s0", vm.seriesState.value.selectedSeasonId)
    }

    @Test
    fun noSeasonsEmptyState() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-5", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val vm = createViewModel(detail, libraryItems = mapOf("series-5" to emptyList()))
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(vm.seriesState.value.seasons.isEmpty())
        assertNull(vm.seriesState.value.selectedSeasonId)
    }

    @Test
    fun selectSeasonLoadsEpisodes() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-6", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val seasons = listOf(makeItem("s1", MediaType.SEASON, seasonNumber = 1))
        val episodes = listOf(makeItem("e1", MediaType.EPISODE, seasonNumber = 1, episodeNumber = 1, runtimeMs = 3600000L, playedPercentage = 72.0), makeItem("e2", MediaType.EPISODE, seasonNumber = 1, episodeNumber = 2, runtimeMs = 3000000L))
        val vm = createViewModel(detail, libraryItems = mapOf("series-6" to seasons, "s1" to episodes))
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(2, vm.seriesState.value.episodes.size)
        assertEquals(3600000L, vm.seriesState.value.episodes[0].runtimeMs)
        assertEquals(72.0, vm.seriesState.value.episodes[0].userData?.playedPercentage)
        assertFalse(vm.seriesState.value.episodesLoading)
    }

    @Test
    fun mixedEpisodesOnlyKeepEpisode() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-7", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val seasons = listOf(makeItem("s1", MediaType.SEASON, seasonNumber = 1))
        val mixed = listOf(makeItem("e1", MediaType.EPISODE, episodeNumber = 1), makeItem("mov", MediaType.MOVIE))
        val vm = createViewModel(detail, libraryItems = mapOf("series-7" to seasons, "s1" to mixed))
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, vm.seriesState.value.episodes.size)
        assertEquals("e1", vm.seriesState.value.episodes[0].id)
    }

    @Test
    fun seasonSwitchDoesNotReloadDetail() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-8", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val seasons = listOf(makeItem("s1", MediaType.SEASON, seasonNumber = 1), makeItem("s2", MediaType.SEASON, seasonNumber = 2))
        val episodes1 = listOf(makeItem("e1", MediaType.EPISODE, episodeNumber = 1))
        val episodes2 = listOf(makeItem("e2", MediaType.EPISODE, episodeNumber = 2))
        val vm = createViewModel(detail, libraryItems = mapOf("series-8" to seasons, "s1" to episodes1, "s2" to episodes2))
        testDispatcher.scheduler.advanceUntilIdle()
        vm.selectSeason("s2")
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(vm.uiState.value is DetailUiState.Content)
        assertEquals("s2", vm.seriesState.value.selectedSeasonId)
        assertEquals(1, vm.seriesState.value.episodes.size)
        assertEquals("e2", vm.seriesState.value.episodes[0].id)
    }

    @Test
    fun raceLateS1ResponseDoesNotOverwriteS2() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-race", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val seasons = listOf(makeItem("s1", MediaType.SEASON, seasonNumber = 1), makeItem("s2", MediaType.SEASON, seasonNumber = 2))
        val lib = object : MediaLibraryProvider {
            override suspend fun getLibraries() = emptyList<MediaLibrary>()
            override suspend fun getItems(libraryId: String, page: PageRequest): PagedResult<MediaItem> {
                val items = when (libraryId) {
                    "series-race" -> seasons
                    "s1" -> { delay(200); listOf(makeItem("e1", MediaType.EPISODE, episodeNumber = 1)) }
                    "s2" -> { delay(10); listOf(makeItem("e2", MediaType.EPISODE, episodeNumber = 2)) }
                    else -> emptyList()
                }
                return PagedResult(items = items, totalCount = items.size, hasMore = false, nextOffset = null)
            }
            override suspend fun getSeasons(seriesId: String) = error("legacy")
            override suspend fun getEpisodes(seasonId: String) = error("legacy")
        }
        val vm = createViewModel(detail, libraryProvider = lib)
        // Run only current tasks (detail+seasons load, S1 episode fetch starts and hits delay(200))
        testDispatcher.scheduler.runCurrent()
        assertEquals("s1", vm.seriesState.value.selectedSeasonId)
        // Switch to S2 BEFORE S1's delay(200) completes
        vm.selectSeason("s2")
        testDispatcher.scheduler.advanceTimeBy(50)
        testDispatcher.scheduler.runCurrent()
        // S2 should be selected with correct episodes
        assertEquals("s2", vm.seriesState.value.selectedSeasonId)
        assertEquals("e2", vm.seriesState.value.episodes[0].id)
        // Advance past S1's delay - verify it doesn't overwrite
        testDispatcher.scheduler.advanceTimeBy(300)
        testDispatcher.scheduler.runCurrent()
        assertEquals("s2", vm.seriesState.value.selectedSeasonId)
        assertEquals("e2", vm.seriesState.value.episodes[0].id)
        // CancellationException was rethrown, not stored as error
        assertNull(vm.seriesState.value.episodesError)
    }

    @Test
    fun raceNonCooperativeS1DoesNotOverwriteS2() = runTest(testDispatcher) {
        // Non-cooperative fake: S1 ignores cancellation and still returns late
        val seriesItem = makeItem("series-race-nc", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val seasons = listOf(makeItem("s1", MediaType.SEASON, seasonNumber = 1), makeItem("s2", MediaType.SEASON, seasonNumber = 2))
        val lib = object : MediaLibraryProvider {
            override suspend fun getLibraries() = emptyList<MediaLibrary>()
            override suspend fun getItems(libraryId: String, page: PageRequest): PagedResult<MediaItem> {
                when (libraryId) {
                    "series-race-nc" -> return PagedResult(items = seasons, totalCount = seasons.size, hasMore = false, nextOffset = null)
                    "s1" -> {
                        try { delay(200) } catch (_: CancellationException) { /* ignore cancellation, still return */ }
                        return PagedResult(items = listOf(makeItem("e1", MediaType.EPISODE, episodeNumber = 1)), totalCount = 1, hasMore = false, nextOffset = null)
                    }
                    "s2" -> {
                        delay(10)
                        return PagedResult(items = listOf(makeItem("e2", MediaType.EPISODE, episodeNumber = 2)), totalCount = 1, hasMore = false, nextOffset = null)
                    }
                    else -> return PagedResult(items = emptyList(), totalCount = 0, hasMore = false, nextOffset = null)
                }
            }
            override suspend fun getSeasons(seriesId: String) = error("legacy")
            override suspend fun getEpisodes(seasonId: String) = error("legacy")
        }
        val vm = createViewModel(detail, libraryProvider = lib)
        testDispatcher.scheduler.runCurrent()
        assertEquals("s1", vm.seriesState.value.selectedSeasonId)
        vm.selectSeason("s2")
        testDispatcher.scheduler.advanceTimeBy(50)
        testDispatcher.scheduler.runCurrent()
        assertEquals("s2", vm.seriesState.value.selectedSeasonId)
        assertEquals("e2", vm.seriesState.value.episodes[0].id)
        // S1's delay completes even after cancellation, but selectedSeasonId guard prevents overwrite
        testDispatcher.scheduler.advanceTimeBy(300)
        testDispatcher.scheduler.runCurrent()
        assertEquals("s2", vm.seriesState.value.selectedSeasonId)
        assertEquals("e2", vm.seriesState.value.episodes[0].id)
        assertNull(vm.seriesState.value.episodesError)
    }

    @Test
    fun seasonErrorKeepsDetailContent() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-err", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val lib = object : MediaLibraryProvider {
            override suspend fun getLibraries() = emptyList<MediaLibrary>()
            override suspend fun getItems(libraryId: String, page: PageRequest): PagedResult<MediaItem> { throw ProviderException.Network("srv", java.io.IOException("test")) }
            override suspend fun getSeasons(seriesId: String) = error("legacy")
            override suspend fun getEpisodes(seasonId: String) = error("legacy")
        }
        val vm = createViewModel(detail, libraryProvider = lib)
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(vm.uiState.value is DetailUiState.Content)
        assertNotNull(vm.seriesState.value.seasonsError)
    }

    @Test
    fun episodeErrorKeepsSeasonSelected() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-ep-err", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val seasons = listOf(makeItem("s1", MediaType.SEASON, seasonNumber = 1))
        val lib = object : MediaLibraryProvider {
            override suspend fun getLibraries() = emptyList<MediaLibrary>()
            override suspend fun getItems(libraryId: String, page: PageRequest): PagedResult<MediaItem> {
                if (libraryId == "s1") throw ProviderException.Http("srv", 500, "/items", "GET", "req-1")
                return PagedResult(items = seasons, totalCount = 1, hasMore = false, nextOffset = null)
            }
            override suspend fun getSeasons(seriesId: String) = error("legacy")
            override suspend fun getEpisodes(seasonId: String) = error("legacy")
        }
        val vm = createViewModel(detail, libraryProvider = lib)
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals("s1", vm.seriesState.value.selectedSeasonId)
        assertNotNull(vm.seriesState.value.episodesError)
    }

    @Test
    fun retryEpisodesReloadsCurrentSeason() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-retry", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val seasons = listOf(makeItem("s1", MediaType.SEASON, seasonNumber = 1))
        var callCount = 0
        val lib = object : MediaLibraryProvider {
            override suspend fun getLibraries() = emptyList<MediaLibrary>()
            override suspend fun getItems(libraryId: String, page: PageRequest): PagedResult<MediaItem> {
                if (libraryId == "s1") {
                    if (callCount++ == 0) throw ProviderException.Network("srv", java.io.IOException("first fail"))
                    return PagedResult(items = listOf(makeItem("e1", MediaType.EPISODE, episodeNumber = 1)), totalCount = 1, hasMore = false, nextOffset = null)
                }
                return PagedResult(items = seasons, totalCount = 1, hasMore = false, nextOffset = null)
            }
            override suspend fun getSeasons(seriesId: String) = error("legacy")
            override suspend fun getEpisodes(seasonId: String) = error("legacy")
        }
        val vm = createViewModel(detail, libraryProvider = lib)
        testDispatcher.scheduler.advanceUntilIdle()
        assertNotNull(vm.seriesState.value.episodesError)
        vm.retryEpisodes()
        testDispatcher.scheduler.advanceUntilIdle()
        assertNull(vm.seriesState.value.episodesError)
        assertEquals(1, vm.seriesState.value.episodes.size)
    }

    @Test
    fun defaultSeasonMarksCurrentEpisode() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-current-default", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val seasons = listOf(
            makeItem("s1", MediaType.SEASON, seasonNumber = 1),
            makeItem("s2", MediaType.SEASON, seasonNumber = 2),
        )
        val libraryItems = mapOf(
            "series-current-default" to seasons,
            "s1" to listOf(
                makeItem("e1", MediaType.EPISODE, seasonNumber = 1, episodeNumber = 1, playedPercentage = 42.0),
                makeItem("e2", MediaType.EPISODE, seasonNumber = 1, episodeNumber = 2, playedPercentage = 100.0),
            ),
            "s2" to listOf(
                makeItem("e3", MediaType.EPISODE, seasonNumber = 2, episodeNumber = 1, playedPercentage = 50.0),
            ),
        )
        val vm = createViewModel(detail, libraryItems = libraryItems)
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals("s1", vm.seriesState.value.selectedSeasonId)
        assertEquals("e1", vm.seriesState.value.currentEpisodeId)
    }

    @Test
    fun selectsSeasonContainingInProgressEpisode() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-resume", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val seasons = listOf(
            makeItem("s1", MediaType.SEASON, seasonNumber = 1),
            makeItem("s2", MediaType.SEASON, seasonNumber = 2),
        )
        val libraryItems = mapOf(
            "series-resume" to seasons,
            "s1" to listOf(
                makeItem("e1", MediaType.EPISODE, seasonNumber = 1, episodeNumber = 1, playedPercentage = 100.0),
            ),
            "s2" to listOf(
                makeItem("e3", MediaType.EPISODE, seasonNumber = 2, episodeNumber = 1, playedPercentage = 72.0),
                makeItem("e4", MediaType.EPISODE, seasonNumber = 2, episodeNumber = 2, playedPercentage = 10.0),
            ),
        )
        val vm = createViewModel(detail, libraryItems = libraryItems)
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals("s2", vm.seriesState.value.selectedSeasonId)
        assertEquals("e3", vm.seriesState.value.currentEpisodeId)
        assertEquals(2, vm.seriesState.value.episodes.size)
    }

    @Test
    fun libraryUnavailableState() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-no-lib", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val vm = createViewModel(detail, libraryNull = true)
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(vm.uiState.value is DetailUiState.Content)
        assertTrue(vm.seriesState.value.libraryUnavailable)
    }

    @Test
    fun cancellationExceptionIsNotSwallowed() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-cancel", MediaType.SERIES)
        val detail = MediaDetail(item = seriesItem)
        val seasons = listOf(makeItem("s1", MediaType.SEASON, seasonNumber = 1))
        val lib = object : MediaLibraryProvider {
            override suspend fun getLibraries() = emptyList<MediaLibrary>()
            override suspend fun getItems(libraryId: String, page: PageRequest): PagedResult<MediaItem> {
                if (libraryId == "s1") throw CancellationException("cancelled")
                return PagedResult(items = seasons, totalCount = 1, hasMore = false, nextOffset = null)
            }
            override suspend fun getSeasons(seriesId: String) = error("legacy")
            override suspend fun getEpisodes(seasonId: String) = error("legacy")
        }
        val vm = createViewModel(detail, libraryProvider = lib)
        testDispatcher.scheduler.advanceUntilIdle()
        assertNull(vm.seriesState.value.episodesError)
        assertTrue(vm.seriesState.value.episodes.isEmpty())
    }

    @Test
    fun `track language preferences default to unset`() = runTest(testDispatcher) {
        val vm = createViewModel(MediaDetail(item = makeItem("m1", MediaType.MOVIE)))
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(TrackLanguagePreferences(), vm.trackLanguagePreferences.value)
    }

    @Test
    fun `selecting preferred audio and subtitle languages persists both`() = runTest(testDispatcher) {
        val preferences = FakePreferences()
        val vm = createViewModel(
            MediaDetail(item = makeItem("m1", MediaType.MOVIE)),
            preferences = preferences,
        )
        testDispatcher.scheduler.advanceUntilIdle()

        vm.updatePreferredAudioLanguage("ja")
        vm.updatePreferredSubtitleLanguage("zh")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("ja", preferences.state.value.preferredAudioLanguage)
        assertEquals("zh", preferences.state.value.preferredSubtitleLanguage)
        assertEquals(TrackLanguagePreferences("ja", "zh"), vm.trackLanguagePreferences.value)
    }

    @Test
    fun `clearing preferred subtitle language persists no preference`() = runTest(testDispatcher) {
        val preferences = FakePreferences(
            MutableStateFlow(UserPreferences(preferredSubtitleLanguage = "zh")),
        )
        val vm = createViewModel(
            MediaDetail(item = makeItem("m1", MediaType.MOVIE)),
            preferences = preferences,
        )
        testDispatcher.scheduler.advanceUntilIdle()

        vm.updatePreferredSubtitleLanguage(null)
        testDispatcher.scheduler.advanceUntilIdle()

        assertNull(preferences.state.value.preferredSubtitleLanguage)
        assertNull(vm.trackLanguagePreferences.value?.preferredSubtitleLanguage)
    }

    // ---- 多版本闭环（A 组 27/39/55/65/145）：选择版本必须进入播放启动快照 ----

    private fun makeVersion(id: String, name: String = "版本$id"): MediaVersion =
        MediaVersion(id = id, name = name)

    @Test
    fun `selecting a version flows into playback launch snapshot`() = runTest(testDispatcher) {
        val item = makeItem("movie-mv", MediaType.MOVIE)
        val detail = MediaDetail(item = item, versions = listOf(makeVersion("v1"), makeVersion("v2")))
        val vm = createViewModel(detail)
        testDispatcher.scheduler.advanceUntilIdle()

        // 默认版本由服务端首项决定，VM 不预设 id
        assertNull(vm.selectedVersionId.value)
        vm.selectVersion("v2")
        assertEquals("v2", vm.selectedVersionId.value)
        assertEquals("v2", vm.launchSnapshot(detail.item).versionId)
    }

    @Test
    fun `unknown version selection is ignored`() = runTest(testDispatcher) {
        val item = makeItem("movie-mv-unknown", MediaType.MOVIE)
        val detail = MediaDetail(item = item, versions = listOf(makeVersion("v1"), makeVersion("v2")))
        val vm = createViewModel(detail)
        testDispatcher.scheduler.advanceUntilIdle()

        vm.selectVersion("missing")
        assertNull(vm.selectedVersionId.value)
        assertNull(vm.launchSnapshot(detail.item).versionId)
    }

    @Test
    fun `single version never reaches launch snapshot`() = runTest(testDispatcher) {
        val item = makeItem("movie-mv-single", MediaType.MOVIE)
        val detail = MediaDetail(item = item, versions = listOf(makeVersion("only")))
        val vm = createViewModel(detail)
        testDispatcher.scheduler.advanceUntilIdle()

        vm.selectVersion("only")
        assertNull(
            "只有一个版本时不应把版本塞进播放参数（直接走服务端默认源）",
            vm.launchSnapshot(detail.item).versionId,
        )
    }

    @Test
    fun `episode does not inherit detail item version`() = runTest(testDispatcher) {
        val movie = makeItem("movie-mv-ep", MediaType.MOVIE)
        val episode = makeItem("ep-1", MediaType.EPISODE, episodeNumber = 1)
        val detail = MediaDetail(item = movie, versions = listOf(makeVersion("v1"), makeVersion("v2")))
        val vm = createViewModel(detail)
        testDispatcher.scheduler.advanceUntilIdle()

        vm.selectVersion("v2")
        assertNull(vm.launchSnapshot(episode).versionId)
    }

    @Test
    fun `resume scan stops after the season cap on very long series`() = runTest(testDispatcher) {
        val seriesItem = makeItem("series-long", MediaType.SERIES)
        val seasons = (1..35).map { makeItem("s$it", MediaType.SEASON, seasonNumber = it) }
        val requested = mutableListOf<String>()
        val library = object : MediaLibraryProvider {
            override suspend fun getLibraries() = emptyList<MediaLibrary>()
            override suspend fun getItems(libraryId: String, page: PageRequest): PagedResult<MediaItem> {
                requested += libraryId
                val items = if (libraryId == "series-long") seasons else emptyList<MediaItem>()
                return PagedResult(items = items, totalCount = items.size, hasMore = false, nextOffset = null)
            }
            override suspend fun getSeasons(seriesId: String) = error("legacy")
            override suspend fun getEpisodes(seasonId: String) = error("legacy")
        }

        val vm = createViewModel(MediaDetail(item = seriesItem), libraryProvider = library)
        testDispatcher.scheduler.advanceUntilIdle()

        // 默认季 1 次 + 其余季最多 30 次；35 季里最后一季不应被请求，避免 N+1 风暴。
        val seasonCalls = requested.filter { it != "series-long" }
        assertEquals(31, seasonCalls.size)
        assertFalse(seasonCalls.contains("s35"))
    }
}
