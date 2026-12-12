package com.qingyi5427.ngaqing

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import coil.ImageLoader
import coil.decode.DataSource
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Size
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.qingyi5427.ngaqing.data.local.AppDatabase
import com.qingyi5427.ngaqing.data.local.DraftEntity
import com.qingyi5427.ngaqing.data.local.HistoryEntity
import com.qingyi5427.ngaqing.data.local.ResponseCacheEntity
import com.qingyi5427.ngaqing.data.local.UserPreferences
import com.qingyi5427.ngaqing.data.model.Board
import com.qingyi5427.ngaqing.data.model.BoardGroup
import com.qingyi5427.ngaqing.data.model.Post
import com.qingyi5427.ngaqing.data.model.ThreadItem
import com.qingyi5427.ngaqing.data.remote.GbkConverterFactory
import com.qingyi5427.ngaqing.data.remote.LoginHelper
import com.qingyi5427.ngaqing.data.remote.NgaApi
import com.qingyi5427.ngaqing.data.remote.NgaCredentialInterceptor
import com.qingyi5427.ngaqing.data.remote.NgaImageInterceptor
import com.qingyi5427.ngaqing.data.remote.NgaInterceptor
import com.qingyi5427.ngaqing.data.repository.NgaRepository
import com.qingyi5427.ngaqing.ui.Routes
import com.qingyi5427.ngaqing.ui.compose.DraftFeedback
import com.qingyi5427.ngaqing.ui.compose.NewTopicViewModel
import com.qingyi5427.ngaqing.ui.discover.DiscoverState
import com.qingyi5427.ngaqing.ui.discover.DiscoverViewModel
import com.qingyi5427.ngaqing.ui.post.PostUiState
import com.qingyi5427.ngaqing.ui.post.PostViewModel
import com.qingyi5427.ngaqing.ui.post.readingPageForVisibleIndex
import com.qingyi5427.ngaqing.ui.search.SearchUiState
import com.qingyi5427.ngaqing.ui.search.SearchViewModel
import com.qingyi5427.ngaqing.ui.search.matchBoards
import com.qingyi5427.ngaqing.ui.thread.ThreadListViewModel
import com.qingyi5427.ngaqing.ui.thread.ThreadSort
import com.qingyi5427.ngaqing.ui.thread.ThreadUiState
import java.io.File
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl
import okhttp3.CipherSuite
import okhttp3.Handshake
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.TlsVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Retrofit

/** Synthetic responses and isolated local stores. No network or existing user data. */
@RunWith(AndroidJUnit4::class)
class ReadingSearchDraftTest {
    @Test
    fun historyProjectionsMatchFullHistoryForLargeAccounts() = runBlocking {
        withFixture({ error("History must be local") }) { _, _, database ->
            val dao = database.historyDao()
            database.withTransaction {
                repeat(5000) { index ->
                    dao.insert(HistoryEntity("$index", "测试主题 $index", "作者", "1",
                        index.toLong(), index % 50, "A"))
                }
                dao.insert(HistoryEntity("other", "其他", "作者", "1", 6000, 0, "B"))
            }
            val reference = dao.all("A").first()
            assertEquals(5000, reference.size)
            assertEquals(reference.take(1), dao.latest("A").first())
            assertEquals(reference.map { it.tid }.toSet(), dao.visitedTids("A").first().toSet())
            // Diagnostic only. Alternate the order and avoid timing assertions on shared devices.
            val full = mutableListOf<Long>()
            val latest = mutableListOf<Long>()
            val ids = mutableListOf<Long>()
            repeat(12) { i ->
                suspend fun measure(samples: MutableList<Long>, read: suspend () -> Unit) {
                    val start = System.nanoTime()
                    read()
                    samples += (System.nanoTime() - start) / 1000
                }
                if (i % 2 == 0) measure(full) { dao.all("A").first() }
                measure(latest) { dao.latest("A").first() }
                measure(ids) { dao.visitedTids("A").first().toHashSet() }
                if (i % 2 != 0) measure(full) { dao.all("A").first() }
            }
            android.util.Log.i("NgaHistoryQa", "5000 rows, us, full=$full latest=$latest ids=$ids")
        }
    }

    @Test
    fun confirmedFixtureReplyAdvancesToNewLastPageWithoutLosingTitle() = runBlocking {
        val submitted = AtomicInteger(0)
        withFixture({ url ->
            check(url.host == "fixture.invalid")
            if (url.encodedPath == "/post.php") {
                submitted.incrementAndGet()
                FixtureResponse("""{"data":{"0":0,"1":"回复成功"}}""", mediaType = "application/json; charset=utf-8")
            } else {
                val page = checkNotNull(url.queryParameter("page")?.toIntOrNull())
                val count = if (submitted.get() == 0) 20 else 21
                val subject = if (page == 1) "Original" else ""
                val floor = if (page == 1) 0 else 20
                FixtureResponse("""{"data":{"__ROWS":$count,"__R__ROWS_PAGE":20,"__T":{"subject":"$subject","fid":"12"},"__R":[{"tid":"900","pid":"$floor","lou":$floor,"fid":"12","content":"Fixture"}]}}""")
            }
        }) { repo, prefs, _ ->
            val vm = onMain {
                PostViewModel(repo, LoginHelper(prefs), prefs, SavedStateHandle(mapOf("tid" to "900")))
            }
            withTimeout(8_000) { vm.uiState.first { it is PostUiState.Success } }
            onMain { vm.consumeTargetFloor(); vm.reply("Fixture"); vm.reply("Fixture") }
            withTimeout(8_000) { vm.uiState.first { it is PostUiState.Success && it.page == 2 } }
            assertEquals(1, submitted.get())
            assertEquals("Original", vm.subject.value)
            assertEquals(21, vm.totalRows.value)
            assertEquals(20, vm.targetFloor.value)
        }
    }

    @Test
    fun retryAfterConfirmedReplyOnlyReadsTheTail() = runBlocking {
        val submitted = AtomicInteger(0)
        val offline = AtomicBoolean(false)
        withFixture({ url ->
            check(url.host == "fixture.invalid")
            when {
                url.encodedPath == "/post.php" -> {
                    submitted.incrementAndGet()
                    offline.set(true)
                    FixtureResponse("""{"data":{"0":0,"1":"回复成功"}}""", mediaType = "application/json; charset=utf-8")
                }
                offline.get() -> FixtureResponse(SERVICE_ERROR, statusCode = 403)
                else -> FixtureResponse(pagedPosts(checkNotNull(url.queryParameter("page")).toInt(), 20))
            }
        }) { repo, prefs, _ ->
            val vm = onMain {
                PostViewModel(repo, LoginHelper(prefs), prefs, SavedStateHandle(mapOf("tid" to "900")))
            }
            val original = withTimeout(8_000) { vm.uiState.first { it is PostUiState.Success } }
            assertEquals("12", (original as PostUiState.Success).posts.first().fid)
            onMain { vm.consumeTargetFloor(); vm.reply("Fixture") }
            withTimeout(8_000) { vm.refreshError.first { it != null } }
            assertEquals("回复已发送，暂时无法更新末页", vm.refreshError.value)
            assertEquals(original, vm.uiState.value)
            onMain {
                vm.reply("Fixture") // A delayed second tap before the editor consumes the result.
                vm.consumeReplyResult()
                offline.set(false)
                vm.retryRefresh()
                vm.retryRefresh()
            }
            val tail = withTimeout(8_000) {
                vm.uiState.first { it is PostUiState.Success && it.page == it.totalPages }
            } as PostUiState.Success
            assertEquals(1, submitted.get())
            assertEquals(tail.posts.last().lou, vm.targetFloor.value)
            assertNull(vm.refreshError.value)
        }
    }

    @Test
    fun failedReaderRefreshKeepsAppendedFloorsAndWaitsForManualRetry() = runBlocking {
        val offline = AtomicBoolean(false)
        val requests = CopyOnWriteArrayList<Int>()
        withFixture({ url ->
            val page = checkNotNull(url.queryParameter("page")?.toIntOrNull())
            requests += page
            if (offline.get()) FixtureResponse(SERVICE_ERROR, statusCode = 403)
            else FixtureResponse(pagedPosts(page, 20))
        }) { repo, prefs, db ->
            val vm = onMain {
                PostViewModel(repo, LoginHelper(prefs), prefs, SavedStateHandle(mapOf("tid" to "900")))
            }
            withTimeout(8_000) { vm.uiState.first { it is PostUiState.Success } }
            onMain { vm.consumeTargetFloor(); vm.updateReadFloor(7); vm.loadMore() }
            val twoPages = withTimeout(8_000) {
                vm.uiState.first { it is PostUiState.Success && it.page == 2 }
            } as PostUiState.Success
            assertEquals(40, twoPages.posts.size)
            withTimeout(5_000) {
                while (db.responseCacheDao().get("__guest__", "posts:900:1:") == null) delay(10)
            }
            offline.set(true)
            onMain { vm.refresh(); vm.refresh() }
            withTimeout(8_000) { vm.refreshError.first { it != null } }
            assertEquals(twoPages, vm.uiState.value)
            assertEquals(listOf(1, 2, 1), requests.toList())
            onMain { vm.loadMore() }
            withTimeout(8_000) { vm.loadError.first { it != null } }
            onMain { vm.loadMore(); vm.loadMore() }
            offline.set(false)
            onMain { vm.retryMore() }
            val next = withTimeout(8_000) {
                vm.uiState.first { it is PostUiState.Success && it.page == 3 }
            } as PostUiState.Success
            assertEquals((0..59).toList(), next.posts.map { it.lou })
            assertEquals(listOf(1, 2, 1, 3, 3), requests.toList())
        }
    }

    @Test
    fun boardRefreshKeepsLoadedPagesAndReconcilesBoundaryOnNextLoad() = runBlocking {
        val phase = AtomicInteger(0)
        val requestedPages = CopyOnWriteArrayList<Int>()
        withFixture({ url ->
            val requested = url.queryParameter("page")?.toInt() ?: error("Missing page")
            requestedPages += requested
            fun page(first: String, second: String) =
                FixtureResponse(threads(first, second).replace("\"__ROWS\":4", "\"__ROWS\":6"))
            when (phase.get()) {
                0 -> if (requested == 1) page("1", "2") else page("3", "4")
                1 -> page("2", "8")
                2 -> FixtureResponse(SERVICE_ERROR, statusCode = 403)
                3 -> if (requested == 2) page("4", "5") else page("6", "7")
                else -> page("10", "11")
            }
        }) { repo, _, _ ->
            val vm = onMain { ThreadListViewModel(repo, SavedStateHandle(mapOf("fid" to "12"))) }
            suspend fun success(predicate: (ThreadUiState.Success) -> Boolean) =
                withTimeout(8_000) {
                    vm.uiState.first { it is ThreadUiState.Success && predicate(it) }
                } as ThreadUiState.Success
            val initial = success { it.page == 1 }
            assertEquals(3, initial.totalPages)
            onMain { vm.loadMore() }
            assertEquals(listOf("1", "2", "3", "4"), success { it.page == 2 }.threads.map { it.tid })

            phase.set(1)
            onMain { vm.refresh() }
            val refreshed = success { state -> state.threads.any { it.tid == "8" } }
            assertEquals(listOf("2", "8", "1", "3", "4"), refreshed.threads.map { it.tid })
            assertEquals(2, refreshed.page)
            assertEquals(listOf(1, 2, 1), requestedPages.toList())

            phase.set(2)
            onMain { vm.refresh() }
            val offline = success { it.refreshError != null }
            assertEquals(refreshed.threads, offline.threads)
            assertEquals(2, offline.page)
            assertFalse(offline.fromCache)

            phase.set(3)
            onMain { vm.dismissRefreshError(); vm.loadMore() }
            val appended = success { it.page == 3 }
            assertEquals(listOf("2", "8", "1", "3", "4", "5", "6", "7"), appended.threads.map { it.tid })
            assertEquals(listOf(2, 3), requestedPages.takeLast(2))

            phase.set(4)
            onMain { vm.setRecommendedOnly(true) }
            assertEquals(listOf("10", "11"), success { it.recommendedOnly && it.page == 1 }.threads.map { it.tid })

            val beforeSort = requestedPages.size
            onMain { vm.setSort(ThreadSort.POST_DATE) }
            success { !it.recommendedOnly && it.page == 1 }
            assertEquals(ThreadSort.POST_DATE, vm.sort.value)
            assertEquals(listOf(1), requestedPages.drop(beforeSort))
            onMain { vm.setRecommendedOnly(true) }
            success { it.recommendedOnly }
            onMain { vm.setSort(ThreadSort.POST_DATE) }
            success { !it.recommendedOnly }
            assertEquals(listOf(1, 1, 1), requestedPages.drop(beforeSort))
        }
    }

    @Test
    fun searchScopePaginationAndLocalBoardMatches() = runBlocking {
        val failed = AtomicBoolean(true)
        val requests = CopyOnWriteArrayList<HttpUrl>()
        withFixture({ url ->
            requests += url
            if (url.queryParameter("key") == "board keyword" && url.queryParameter("fid") == null) {
                FixtureResponse(SERVICE_ERROR, statusCode = 410)
            } else {
                when (url.queryParameter("page")) {
                    "1" -> FixtureResponse(searchTopics("1", "2"))
                    "2" -> if (failed.getAndSet(false)) FixtureResponse(SERVICE_ERROR, statusCode = 503)
                        else FixtureResponse(searchTopics("2", "3"))
                    else -> error("Unexpected search page")
                }
            }
        }) { repo, _, _ ->
            val vm = onMain { SearchViewModel(repo).also { it.search("sample") } }
            val first = withTimeout(8_000) { vm.uiState.first { it is SearchUiState.Success } } as SearchUiState.Success
            assertTrue(first.hasMore)
            assertEquals("/thread.php", requests.first().encodedPath)
            assertEquals("1", requests.first().queryParameter("content"))
            assertEquals("xml", requests.first().queryParameter("lite"))
            assertEquals(null, requests.first().queryParameter("fid"))
            onMain { vm.loadMore() }
            val afterFailure = withTimeout(8_000) {
                vm.uiState.first { it is SearchUiState.Success && it.moreError != null }
            } as SearchUiState.Success
            assertEquals(first.threads, afterFailure.threads)
            onMain { vm.loadMore() }
            val final = withTimeout(8_000) {
                vm.uiState.first { it is SearchUiState.Success && it.page == 2 }
            } as SearchUiState.Success
            assertEquals(listOf("1", "2", "3"), final.threads.map(ThreadItem::tid))
            assertFalse(final.hasMore)
            onMain { vm.search("sample", fid = "12", stid = "34") }
            withTimeout(8_000) { vm.uiState.first { it is SearchUiState.Success && it.page == 1 } }
            assertEquals("34", requests.last().queryParameter("stid"))
            assertEquals(null, requests.last().queryParameter("fid"))
            assertEquals(null, requests.last().queryParameter("content"))
            val unavailable = repo.search("board keyword")
            assertEquals("NGA 的全站主题搜索当前不可用，可在匹配版块中搜索。", unavailable.error)
            assertEquals("search?fid=12&name=Hardware&query=board%20keyword",
                Routes.searchRoute("12", name = "Hardware", query = "board keyword"))
            assertEquals(2, repo.search("board keyword", fid = "12").threads.size)
            assertEquals("board keyword", requests.last().queryParameter("key"))
        }
        val board = Board("12", "Hardware")
        val collection = Board("12", "Hardware Archive", stid = "34")
        val group = BoardGroup("Technology", "Hardware", board, listOf(board, collection))
        assertEquals(listOf(board, collection), matchBoards(listOf(group), "hardware"))
        assertEquals(listOf(collection), matchBoards(listOf(group), "34"))
    }

    @Test
    fun notificationUsesReplyPidRetriesRequestedPageAndPreservesHistory() = runBlocking {
        val requestedPages = CopyOnWriteArrayList<String>()
        val fail = AtomicBoolean(true)
        withFixture({ url ->
            when {
                url.encodedPath == "/nuke.php" -> FixtureResponse(
                    """{"data":{"0":{"0":"2","2":"fixture","5":"Thread","6":"900","7":"771","8":"442","9":"1700000000","10":"2"}}}"""
                )
                url.queryParameter("pid") == "771" -> if (fail.get()) FixtureResponse(SERVICE_ERROR)
                    else FixtureResponse("{}", "/read.php?tid=900&page=3")
                else -> {
                    val page = checkNotNull(url.queryParameter("page"))
                    requestedPages += page
                    if (fail.get()) FixtureResponse(SERVICE_ERROR)
                    else if (page == "3") FixtureResponse(posts("771", 48))
                    else FixtureResponse(posts("442", 31))
                }
            }
        }) { repo, prefs, _ ->
            val notice = repo.notifications().getOrThrow().single()
            assertEquals("771", notice.pid)
            assertEquals(2, notice.page)
            assertEquals("posts/900?pid=771&notificationPage=2", Routes.postRoute(notice.tid, notice.pid, notice.page))
            repo.recordHistory("900", "Thread", "fixture", "12")
            repo.updateHistoryFloor("900", 5)
            val vm = onMain {
                PostViewModel(repo, LoginHelper(prefs), prefs,
                    SavedStateHandle(mapOf("tid" to notice.tid, "pid" to notice.pid, "notificationPage" to notice.page)))
            }
            withTimeout(8_000) { vm.uiState.first { it is PostUiState.Error } }
            fail.set(false)
            onMain { vm.retryPage() }
            val loaded = withTimeout(8_000) { vm.uiState.first { it is PostUiState.Success } } as PostUiState.Success
            assertEquals(listOf("2", "2", "3"), requestedPages)
            assertEquals(3, loaded.page)
            assertEquals(48, vm.targetFloor.value)
            onMain {
                vm.consumeTargetFloor()
                vm.updateReadFloor(48)
            }
            assertEquals(5, repo.history("900")?.lastFloor)
        }
    }

    @Test
    fun draftFeedbackReflectsStorageAndRestoresTitleAndBody() = runBlocking {
        withFixture({ error("The draft test must not make a network request") }) { repo, prefs, _ ->
            val args = mapOf("fid" to "12", "stid" to "34")
            val first = onMain { NewTopicViewModel(repo, prefs, SavedStateHandle(args)) }
            withTimeout(8_000) { first.draftLoaded.first { it } }
            onMain { first.saveDraft("Fixture title", "Fixture content") }
            withTimeout(8_000) { first.draftFeedback.first { it == DraftFeedback.Saved } }
            val reopened = onMain { NewTopicViewModel(repo, prefs, SavedStateHandle(args)) }
            withTimeout(8_000) { reopened.draftLoaded.first { it } }
            assertEquals("Fixture title", reopened.draft.value?.subject)
            assertEquals("Fixture content", reopened.draft.value?.content)
            assertEquals(DraftFeedback.Restored, reopened.draftFeedback.value)
        }
    }

    @Test
    fun replyDraftsStayWithTheirFloorAndOperationAcrossSwitchesAndReopen() = runBlocking {
        withFixture({ url ->
            check(url.encodedPath == "/read.php") { "Draft test must never publish content" }
            FixtureResponse(posts("771", 8))
        }) { repo, prefs, _ ->
            val floorA = Post("900", "771", "Author A", "1", "", 0L, 8, "A")
            val floorB = Post("900", "772", "Author B", "2", "", 0L, 9, "B")
            repo.saveDraft(DraftEntity(key = "reply:900", kind = "quote", tid = "900",
                targetPid = floorA.pid, targetAuthor = floorA.author, targetFloor = floorA.lou,
                content = "Legacy quote for A"))
            val first = onMain {
                PostViewModel(repo, LoginHelper(prefs), prefs, SavedStateHandle(mapOf("tid" to "900")))
            }
            onMain { first.prepareReplyDraft() }
            awaitReplyDraft(first, DraftFeedback.Idle, "")
            onMain { first.setReplyTarget(floorA) }
            awaitReplyDraft(first, DraftFeedback.Idle, "")
            onMain { first.setReplyTarget(floorA, quote = true) }
            awaitReplyDraft(first, DraftFeedback.Restored, "Legacy quote for A")
            assertEquals(null, repo.draft("reply:900"))

            onMain {
                first.saveDraft("Quote for A")
                first.setReplyTarget(floorB)
            }
            awaitReplyDraft(first, DraftFeedback.Idle, "")
            onMain {
                first.saveDraft("Intermediate reply to B")
                first.saveDraft("Final reply to B")
                first.setReplyTarget(floorA, quote = true)
            }
            awaitReplyDraft(first, DraftFeedback.Restored, "Quote for A")
            onMain { first.setReplyTarget(floorA) }
            awaitReplyDraft(first, DraftFeedback.Idle, "")
            onMain {
                first.saveDraft("Separate reply to A")
                first.flushReplyDraft()
            }
            awaitReplyDraft(first, DraftFeedback.Saved, "Separate reply to A")

            val reopened = onMain {
                PostViewModel(repo, LoginHelper(prefs), prefs, SavedStateHandle(mapOf("tid" to "900")))
            }
            onMain { reopened.setReplyTarget(floorB) }
            awaitReplyDraft(reopened, DraftFeedback.Restored, "Final reply to B")
            onMain {
                reopened.discardDraft()
                reopened.setReplyTarget(floorA, quote = true)
            }
            awaitReplyDraft(reopened, DraftFeedback.Restored, "Quote for A")
            onMain { reopened.setReplyTarget(floorB) }
            awaitReplyDraft(reopened, DraftFeedback.Idle, "")
            onMain { reopened.setReplyTarget(floorA) }
            awaitReplyDraft(reopened, DraftFeedback.Restored, "Separate reply to A")
        }
    }

    private suspend fun awaitReplyDraft(vm: PostViewModel, feedback: DraftFeedback, content: String) {
        withTimeout(8_000) { vm.draftFeedback.first { it == feedback } }
        assertEquals(content, vm.draftContent.value)
    }

    @Test
    fun oneResponseWritePrunesExpiredTransientRowsAcrossAccountsOnly() = runBlocking {
        withFixture({ FixtureResponse(threads("1", "2")) }) { repo, prefs, database ->
            prefs.saveAuth("101", "fixture-a", "Fixture A")
            val dao = database.responseCacheDao()
            val now = System.currentTimeMillis()
            val expired = now - 15L * 24 * 60 * 60 * 1000
            for (owner in listOf("101", "202", "__guest__")) {
                dao.put(ResponseCacheEntity("search-page:2:old", "old", expired, owner))
                dao.put(ResponseCacheEntity("category", "fresh", now, owner))
                dao.put(ResponseCacheEntity("posts:1:1:", "post", expired, owner))
                dao.put(ResponseCacheEntity("notification:old", "notice", expired, owner))
            }
            assertEquals(2, repo.getThreads("12").threads.size)
            withTimeout(8_000) {
                while (dao.get("101", "search-page:2:old") != null) delay(10)
            }
            for (owner in listOf("101", "202", "__guest__")) {
                assertEquals(null, dao.get(owner, "search-page:2:old"))
                assertEquals("fresh", dao.get(owner, "category")?.payload)
                assertEquals("post", dao.get(owner, "posts:1:1:")?.payload)
                assertEquals("notice", dao.get(owner, "notification:old")?.payload)
            }
        }
    }

    @Test
    fun coilPartitionsAuthenticatedImagesAndReusesAnonymousIcons() = runBlocking {
        withFixture({ error("Image fixture uses its own intercepted client") }) { _, prefs, _ ->
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val cacheFolder = File(context.cacheDir, "image-scope-${UUID.randomUUID()}")
            val cache = DiskCache.Builder().directory(cacheFolder).build()
            val memory = MemoryCache.Builder(context).build()
            val observed = CopyOnWriteArrayList<Pair<String, String?>>()
            val heldImage = CompletableDeferred<Unit>()
            val releaseHeldImage = CountDownLatch(1)
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    if (chain.request().url.encodedPath.endsWith("/race.png")) {
                        heldImage.complete(Unit)
                        check(releaseHeldImage.await(8, TimeUnit.SECONDS))
                    }
                    chain.proceed(chain.request())
                }
                // Run the same auth policy before terminating in the local fixture.
                .addInterceptor(NgaInterceptor(prefs))
                .addInterceptor(NgaCredentialInterceptor(prefs))
                .addInterceptor { chain ->
                    val request = chain.request()
                    val cookie = request.header("Cookie")
                    observed += request.url.toString() to cookie
                    val color = when {
                        cookie?.contains("ngaPassportUid=101;") == true -> Color.RED
                        cookie?.contains("ngaPassportUid=202;") == true -> Color.BLUE
                        else -> Color.GREEN
                    }
                    val now = System.currentTimeMillis()
                    Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .handshake(Handshake.get(TlsVersion.TLS_1_3, CipherSuite.TLS_AES_128_GCM_SHA256,
                            emptyList(), emptyList()))
                        .header("Content-Type", "image/png").header("Cache-Control", "public, max-age=86400")
                        .sentRequestAtMillis(now).receivedResponseAtMillis(now)
                        .body(png(color).toResponseBody("image/png".toMediaType())).build()
                }.build()
            val legacy = ImageLoader.Builder(context).okHttpClient(client).diskCache(cache).memoryCache(memory).build()
            val fixed = ImageLoader.Builder(context).okHttpClient(client).diskCache(cache).memoryCache(memory)
                .components { add(NgaImageInterceptor(prefs)) }.build()
            val base = "https://img.nga.cn/attachments/mon_202611/"
            val full = base + "fixture.png"
            val thumb = base + "fixture.png.thumb.jpg"
            val icon = "https://img4.nga.cn/ngabbs/nga_classic/f/app/12.png"
            val external = "https://external.invalid/fixture.png"
            var phase = "legacy A initial load"
            fun request(url: String) =
                ImageRequest.Builder(context).data(url).size(Size.ORIGINAL).allowHardware(false).build()
            suspend fun load(loader: ImageLoader, url: String, expectedColor: Int): SuccessResult {
                val result = loader.execute(request(url)) as SuccessResult
                val bitmap = (result.drawable as BitmapDrawable).bitmap
                assertEquals("$phase fixture color from ${result.dataSource} for ${url.substringAfterLast('/')}",
                    expectedColor, bitmap.getPixel(0, 0))
                return result
            }
            try {
                prefs.saveAuth("101", "fixture-a", "Fixture A")
                assertTrue(load(legacy, full, Color.RED).memoryCacheKey != null)
                prefs.saveAuth("202", "fixture-b", "Fixture B")
                phase = "legacy B memory"
                val legacyRead = load(legacy, full, Color.RED)
                assertEquals(DataSource.MEMORY_CACHE, legacyRead.dataSource)
                legacy.memoryCache?.clear()
                phase = "legacy B disk"
                assertEquals(DataSource.DISK, load(legacy, full, Color.RED).dataSource)

                phase = "fixed B network"
                assertEquals(DataSource.NETWORK, load(fixed, full, Color.BLUE).dataSource)
                load(fixed, thumb, Color.BLUE)
                load(fixed, icon, Color.GREEN)
                load(fixed, external, Color.GREEN)
                assertTrue(prefs.switchAccount("101"))
                phase = "fixed A network"
                load(fixed, full, Color.RED)
                load(fixed, thumb, Color.RED)
                fixed.memoryCache?.clear()
                assertEquals(DataSource.DISK, load(fixed, icon, Color.GREEN).dataSource)
                assertEquals(DataSource.DISK, load(fixed, external, Color.GREEN).dataSource)
                assertEquals(listOf(null), observed.filter { it.first == icon }.map { it.second })
                assertEquals(listOf(null), observed.filter { it.first == external }.map { it.second })
                assertTrue(prefs.switchAccount("202"))
                phase = "fixed B disk"
                assertEquals(DataSource.DISK, load(fixed, full, Color.BLUE).dataSource)
                assertEquals(DataSource.DISK, load(fixed, thumb, Color.BLUE).dataSource)

                val inFlight = async { fixed.execute(request(base + "race.png")) }
                withTimeout(8_000) { heldImage.await() }
                assertTrue(prefs.switchAccount("101"))
                phase = "fixed A after race"
                releaseHeldImage.countDown()
                assertTrue(inFlight.await() is ErrorResult)
                assertFalse(observed.any { it.first.endsWith("/race.png") })
                load(fixed, base + "race.png", Color.RED)
            } finally {
                releaseHeldImage.countDown()
                fixed.shutdown()
                legacy.shutdown()
                cacheFolder.deleteRecursively()
            }
        }
    }

    private fun png(color: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().use { buffer ->
            bitmap.eraseColor(color)
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, buffer)
            buffer.toByteArray().also { bitmap.recycle() }
        }
    }

    @Test
    fun privateMessageUsesReadEndpointAndParsesConversation() = runBlocking {
        withFixture({ url ->
            assertEquals("read", url.queryParameter("act"))
            assertEquals("71", url.queryParameter("mid"))
            FixtureResponse(
                """{"data":{"0":{"allmsgs":{"0":{"id":"3","from":"7","content":"Fixture message","time":"1700000000"}},"userInfo":{"7":{"username":"fixture"}},"nextPage":"2"}}}"""
            )
        }) { repo, _, _ ->
            val page = repo.privateMessage("71", 1).getOrThrow()
            assertTrue(page.hasNext)
            assertEquals("fixture", page.items.single().actor)
            assertEquals("Fixture message", page.items.single().summary)
        }
    }

    @Test
    fun discoveryKeepsLocalEntriesAndCachedDiscussionsDuringHttp403() = runBlocking {
        val allowDirectoryRequest = CountDownLatch(1)
        withFixture({ url ->
            if (url.encodedPath == "/app_api.php") {
                check(allowDirectoryRequest.await(8, TimeUnit.SECONDS))
            }
            FixtureResponse(SERVICE_ERROR, statusCode = 403)
        }) { repo, _, database ->
            val dao = database.responseCacheDao()
            dao.put(ResponseCacheEntity("category", DIRECTORY, ownerUid = "__guest__"))
            dao.put(ResponseCacheEntity("threads:12::1::false:false", threads("1", "2"), ownerUid = "__guest__"))
            dao.put(ResponseCacheEntity("threads:99::1::false:false", threads("9", "10"), ownerUid = "other-account"))
            repo.recordHistory("1", "Recent history", "fixture", "12")
            val vm = onMain { DiscoverViewModel(repo) }
            try {
                val local = withTimeout(8_000) {
                    vm.state.first { it is DiscoverState.Ready && it.boards.isNotEmpty() }
                } as DiscoverState.Ready
                assertTrue(local.discussionLoading)
                assertEquals("12", local.boards.single().fid)
                val preview = withTimeout(5_000) {
                    vm.state.first { it is DiscoverState.Ready && it.fromCache && it.discussionLoading }
                } as DiscoverState.Ready
                assertEquals(listOf("1", "2"), preview.discussions.map(ThreadItem::tid))
                val history = withTimeout(8_000) { vm.history.first { it.isNotEmpty() } }
                assertEquals("Recent history", history.single().title)
            } finally {
                allowDirectoryRequest.countDown()
            }
            val cached = withTimeout(8_000) {
                vm.state.first { it is DiscoverState.Ready && it.fromCache && !it.discussionLoading }
            } as DiscoverState.Ready
            assertEquals(listOf("1", "2"), cached.discussions.map(ThreadItem::tid))
            assertTrue(repo.getThreads("99").error.orEmpty().contains("403"))

            dao.clearGroup("__guest__", "threads:%")
            onMain { vm.refresh() }
            val failedRefresh = withTimeout(8_000) {
                vm.state.first { it is DiscoverState.Ready && it.discussionError != null }
            } as DiscoverState.Ready
            assertEquals(cached.discussions, failedRefresh.discussions)
            assertEquals(cached.boards, failedRefresh.boards)
        }
    }

    @Test
    fun readerUsesOfficialXmlAndKeepsMalformedPayloadOutOfErrors() = runBlocking {
        val formats = CopyOnWriteArrayList<String>()
        val fixtureTag = "合成内容 /*error fill content"
        withFixture({ url ->
            val format = url.queryParameter("__output") ?: checkNotNull(url.queryParameter("lite"))
            formats += format
            when {
                url.queryParameter("tid") == "900" && format == "xml" -> FixtureResponse(
                    "<root><__ROWS>90</__ROWS><__R__ROWS_PAGE>20</__R__ROWS_PAGE><__T><subject>Thread</subject></__T>" +
                        "<__R><item><pid>771</pid><lou>48</lou><content><![CDATA[$fixtureTag]]></content></item></__R></root>",
                    mediaType = "application/xml; charset=utf-8"
                )
                url.queryParameter("tid") == "902" -> FixtureResponse(
                    "\uFEFF/*\$js\$*/window.script_muti_get_var_store=" +
                        """{"__ROWS":90,"__R":[{"pid":"772","lou":68,"content":"$fixtureTag"}]};"""
                )
                else -> FixtureResponse(
                    """{"data":{"__CU":{"synthetic":"PRIVATE-FIXTURE"},"__R":{"0":{"content":"unterminated"""
                )
            }
        }) { repo, _, _ ->
            val recovered = repo.getPosts("900", page = 3)
            assertEquals(listOf("8", "xml"), formats)
            assertEquals(fixtureTag, recovered.posts.single().content)
            assertEquals(20, recovered.pageSize)
            assertEquals(fixtureTag, repo.getPosts("902").posts.single().content)
            val failed = repo.getPosts("901", page = 1)
            assertEquals("NGA 返回的主题正文格式无法读取", failed.error)
            assertTrue(failed.raw.isEmpty())
        }
    }

    @Test
    fun readerResumesAndJumpsAcross20And30FloorBoundaries() = runBlocking {
        for (size in listOf(20, 30)) {
            val requests = CopyOnWriteArrayList<Int>()
            withFixture({ url ->
                val page = checkNotNull(url.queryParameter("page")?.toIntOrNull())
                requests += page
                FixtureResponse(pagedPosts(page, size))
            }) { repo, prefs, database ->
                database.responseCacheDao().put(
                    ResponseCacheEntity("posts:legacy:1:", posts("1", 0), ownerUid = "__guest__")
                )
                assertEquals(30, repo.getCachedPosts("legacy", 1, null).pageSize)

                val oldFloor = size + 1
                repo.recordHistory("900", "Thread", "fixture", "12")
                repo.updateHistoryFloor("900", oldFloor)
                val vm = onMain {
                    PostViewModel(repo, LoginHelper(prefs), prefs, SavedStateHandle(mapOf("tid" to "900")))
                }
                val restored = withTimeout(8_000) { vm.uiState.first { it is PostUiState.Success } } as PostUiState.Success
                assertEquals(if (size == 20) listOf(1, 2) else listOf(2), requests)
                assertEquals(2, restored.page)
                assertEquals(size, restored.pageSize)
                assertEquals(if (size == 20) 4 else 3, restored.totalPages)
                assertEquals(oldFloor, vm.targetFloor.value)
                assertEquals(2, readingPageForVisibleIndex(restored.posts, 1, false, 1,
                    restored.totalPages, restored.pageSize))
                onMain {
                    vm.consumeTargetFloor()
                    vm.jumpToFloor(size - 1)
                }
                withTimeout(8_000) { vm.uiState.first { it is PostUiState.Success && it.page == 1 } }
                assertEquals(size - 1, vm.targetFloor.value)
                onMain { vm.jumpToFloor(size) }
                withTimeout(8_000) { vm.uiState.first { it is PostUiState.Success && it.page == 2 } }
                assertEquals(size, vm.targetFloor.value)
                onMain {
                    vm.consumeTargetFloor()
                    vm.loadMore()
                }
                val appended = withTimeout(8_000) {
                    vm.uiState.first { it is PostUiState.Success && it.page == 3 }
                } as PostUiState.Success
                assertEquals(size, appended.posts.first().lou)
                assertEquals((size * 3 - 1).coerceAtMost(60), appended.posts.last().lou)
            }
        }
    }

    private suspend fun withFixture(
        fixture: (HttpUrl) -> FixtureResponse,
        test: suspend (NgaRepository, UserPreferences, AppDatabase) -> Unit
    ) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val dataStoreJob = SupervisorJob()
        val file = File(context.cacheDir, "${UUID.randomUUID()}.preferences_pb")
        val prefs = UserPreferences(PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + dataStoreJob), produceFile = { file }
        ))
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val result = fixture(request.url)
            val responseRequest = result.redirectPath?.let { request.newBuilder()
                .url(checkNotNull(request.url.resolve(it))).build() } ?: request
            Response.Builder().request(responseRequest).protocol(Protocol.HTTP_1_1).code(result.statusCode)
                .message("OK").body(result.body.toResponseBody(result.mediaType.toMediaType())).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://fixture.invalid/").client(client)
            .addConverterFactory(GbkConverterFactory()).build().create(NgaApi::class.java)
        try {
            test(NgaRepository(api, prefs, database, context), prefs, database)
        } finally {
            dataStoreJob.cancelAndJoin()
            database.close()
            file.delete()
        }
    }

    private suspend fun <T> onMain(block: () -> T): T = withContext(Dispatchers.Main) { block() }

    private fun threads(first: String, second: String) =
        """{"data":{"__ROWS":4,"__T__ROWS_PAGE":2,"__T":{"0":{"tid":"$first","subject":"One"},"1":{"tid":"$second","subject":"Two"}}}}"""

    private fun searchTopics(first: String, second: String) =
        "<root><__ROWS>4</__ROWS><__T__ROWS_PAGE>2</__T__ROWS_PAGE><__T>" +
            "<item><tid>$first</tid><subject>One</subject></item>" +
            "<item><tid>$second</tid><subject>Two</subject></item></__T></root>"

    private fun posts(pid: String, floor: Int) =
        """{"data":{"__ROWS":90,"__T":{"subject":"Thread","fid":"12"},"__R":{"0":{"tid":"900","pid":"$pid","lou":$floor,"content":"Fixture post"}}}}"""

    private fun pagedPosts(page: Int, size: Int): String {
        val firstFloor = (page - 1) * size
        val rows = (firstFloor until minOf(firstFloor + size, 61)).joinToString(",") { floor ->
            """{"tid":"900","pid":"$floor","lou":$floor,"content":"Fixture post"}"""
        }
        return """{"data":{"__ROWS":61,"__R__ROWS_PAGE":$size,"__T":{"subject":"Thread","fid":"12"},"__R":[$rows]}}"""
    }

    private data class FixtureResponse(
        val body: String,
        val redirectPath: String? = null,
        val statusCode: Int = 200,
        val mediaType: String = "application/json"
    )

    private companion object {
        const val SERVICE_ERROR = """{"error":{"0":"Unavailable"}}"""
        const val DIRECTORY = """{"data":{"0":{"name":"Fixture category","groups":{"0":{"name":"Fixture","forums":{"0":{"name":"Fixture","fid":"12"}}}}}}}"""
    }
}
