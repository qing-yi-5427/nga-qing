package com.qingyi5427.ngaqing.data.repository

import com.qingyi5427.ngaqing.data.local.testUserPreferences
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.qingyi5427.ngaqing.data.local.AppDatabase
import com.qingyi5427.ngaqing.data.local.DraftEntity
import com.qingyi5427.ngaqing.data.local.HistoryEntity
import com.qingyi5427.ngaqing.data.local.ResponseCacheEntity
import com.qingyi5427.ngaqing.data.local.UserPreferences
import com.qingyi5427.ngaqing.data.remote.NgaApi
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = android.app.Application::class)
class AccountRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries().build()
    private val prefs = testUserPreferences(context)
    private val api = mockk<NgaApi>()
    private val repo = NgaRepository(api, prefs, db, context)

    @Test fun identicalDiscoveryResponsesShareDecodingButNeverSkipOwnerOrPayloadChecks() = runBlocking {
        prefs.saveAuth("A", "token", "A")
        val dao = db.responseCacheDao()
        val raw = """{"data":{"1":{"groups":{"1":{"forums":{"1":{"fid":"10","name":"原目录"}}}}}}}"""
        dao.put(ResponseCacheEntity("category", raw, ownerUid = "A"))
        val groups = repo.cachedCategory()
        val board = groups.single().children.single()
        assertEquals("原目录", board.name)
        assertSame(groups, repo.cachedCategory())
        dao.put(ResponseCacheEntity("category", raw.replace("原目录", "新目录"), ownerUid = "A"))
        assertEquals("新目录", repo.cachedCategory().single().children.single().name)

        val key = "threads:10::1::false:false"
        val payload = threadPage("7", "讨论")
        dao.put(ResponseCacheEntity(key, payload, 10, "A"))
        val original = requireNotNull(repo.cachedDiscussions(board))
        dao.put(ResponseCacheEntity(key, payload, 20, "A"))
        val updated = requireNotNull(repo.cachedDiscussions(board))
        assertSame(original.threads, updated.threads)
        assertEquals(20L, updated.cachedAt)
        prefs.saveAuth("B", "token", "B")
        assertNull(repo.cachedDiscussions(board))
        assertTrue(repo.cachedCategory().isEmpty())
        dao.put(ResponseCacheEntity(key, payload, 30, "B"))
        assertNotSame(updated.threads, requireNotNull(repo.cachedDiscussions(board)).threads)
        repo.clearResponseCache()
        assertNull(repo.cachedDiscussions(board))
        db.close()
    }

    @Test fun compactQueriesReturnOnlyTheActiveOwnersData() = runBlocking {
        prefs.saveAuth("A", "test", "A")
        val h = db.historyDao()
        h.insert(HistoryEntity("old", "旧", "用户", "1", 10, 1, "A"))
        h.insert(HistoryEntity("recent", "新", "用户", "2", 20, 7, "A"))
        h.insert(HistoryEntity("other", "其他", "用户", "3", 30, 3, "B"))
        assertEquals("recent", repo.latestHistory().first().single().tid)
        assertEquals(setOf("old", "recent"), repo.visitedTids().first())
        repo.saveDraft(DraftEntity("new:1:", "new", content = "正文"))
        assertTrue(repo.hasDrafts("A").first())
        assertFalse(repo.hasDrafts("B").first())
        val dao = db.responseCacheDao()
        listOf("posts:1", "notification:2", "category", "search:3").forEach {
            dao.put(ResponseCacheEntity(it, "汉字", ownerUid = "A"))
        }
        dao.put(ResponseCacheEntity("notification:2", "other", ownerUid = "B"))
        assertEquals(mapOf("主题正文" to 1L, "浏览历史" to 2L, "消息提醒" to 1L,
            "列表与搜索" to 2L, "响应数据" to 24L), repo.cacheUsage("A"))
        assertTrue(repo.cacheUsage("").values.all { it == 0L })
        prefs.saveAuth("B", "test", "B")
        assertEquals(setOf("other"), repo.visitedTids().first())
        assertEquals("other", repo.latestHistory().first().single().tid)
        db.close()
    }

    @Test fun notificationsMergeAcrossRefreshAndClearOnlySelectedOwner() = runBlocking {
        prefs.saveAuth("A", "token", "A")
        val raw = """{"data":{"0":{"0":[{"2":"user","5":"topic","6":"10","7":"12","8":"13","9":123}]}}}"""
        coEvery { api.notifications(session = any()) } returns raw
        val item = repo.notifications().getOrThrow().single()
        assertEquals("topic", item.title)
        db.responseCacheDao().put(ResponseCacheEntity("notification:bad", "{", ownerUid = "A"))
        repo.markNotificationRead(item.id, repo.captureSession())
        assertFalse(repo.notifications().getOrThrow().single().unread)
        db.responseCacheDao().clearGroup("A", "notification:bad")
        prefs.saveAuth("B", "token", "B")
        repo.notifications().getOrThrow()
        repo.clearGroup("B", "消息提醒")
        assertEquals(0L, repo.cacheUsage("B")["消息提醒"])
        assertEquals(1L, repo.cacheUsage("A")["消息提醒"])
        assertTrue(repo.getCachedPosts("uncached", 2, null).error!!.contains("2"))
        io.mockk.coVerify(exactly = 0) { api.read(any(), any(), authorId = any(), session = any()) }
        db.close()
    }

    @Test fun sameLocalKeysRemainIndependentAcrossAccounts() = runBlocking {
        prefs.saveAuth("account-a", "cid-a", "A")
        coEvery { api.threadList(fid = "10", page = 1, session = any()) } returns threadPage("1", "A")
        repo.saveDraft(DraftEntity(key = "reply:1", kind = "reply", content = "A draft"))
        repo.addLocalFavorite("1", "A favorite")
        repo.getThreads(fid = "10")
        val cacheKey = "threads:10::1::false:false"
        withTimeout(3_000) {
            while (db.responseCacheDao().get("account-a", cacheKey) == null) delay(10)
        }

        prefs.saveAuth("account-b", "cid-b", "B")
        assertNull(repo.draft("reply:1"))
        assertFalse(repo.isFavorite("1"))
        assertNull(db.responseCacheDao().get("account-b", cacheKey))
        repo.saveDraft(DraftEntity(key = "reply:1", kind = "reply", content = "B draft"))
        repo.addLocalFavorite("1", "B favorite")
        coEvery { api.threadList(fid = "10", page = 1, session = any()) } returns threadPage("1", "B")
        repo.getThreads(fid = "10")
        withTimeout(3_000) {
            while (db.responseCacheDao().get("account-b", cacheKey) == null) delay(10)
        }
        assertEquals("B draft", repo.draft("reply:1")?.content)
        assertEquals("B favorite", repo.favorites().first().single().title)

        assertTrue(prefs.switchAccount("account-a"))
        assertEquals("A draft", repo.draft("reply:1")?.content)
        assertEquals("A favorite", repo.favorites().first().single().title)
        assertTrue(db.responseCacheDao().get("account-a", cacheKey)!!.payload.contains("A"))
        assertTrue(db.responseCacheDao().get("account-b", cacheKey)!!.payload.contains("B"))
        db.close()
    }

    @Test fun stalePublishAfterRoundTripCannotConfirmOrDeleteDraft() = runBlocking {
        prefs.saveAuth("account-a", "cid-a", "A")
        val session = repo.captureSession()
        repo.saveDraft(DraftEntity(key = "reply:1", kind = "reply", content = "keep me"), session)
        val requestStarted = CompletableDeferred<Unit>()
        val response = CompletableDeferred<String>()
        coEvery { api.publish(action = "reply", fid = "10", tid = "1", content = "text", session = any()) } coAnswers {
            requestStarted.complete(Unit)
            response.await()
        }
        val pending = async {
            runCatching { repo.publish(action = "reply", fid = "10", tid = "1", content = "text", session = session) }
        }
        requestStarted.await()
        prefs.saveAuth("account-b", "cid-b", "B")
        assertTrue(prefs.switchAccount("account-a"))
        response.complete("""{"data":{"0":0,"1":"回复成功"}}""")
        val result = pending.await()
        assertTrue(result.exceptionOrNull() is CancellationException)
        assertEquals("keep me", repo.draft("reply:1")?.content)
        db.close()
    }

    @Test fun failedSecondFavoritePageDoesNotPartiallyImport() = runBlocking {
        prefs.saveAuth("account-a", "cid-a", "A")
        coEvery { api.listServerFavoriteFolders(session = any()) } returns
            Response.success("""{"data":{"0":{"1":{"id":"1","name":"默认","length":"2","default":1}}}}""")
        coEvery { api.threadList(page = 1, favor = 1, session = any()) } returns threadPage("1", "one", total = 2)
        coEvery { api.threadList(page = 2, favor = 1, session = any()) } returns
            """{"error":{"0":"2:服务端失败"}}"""
        val result = repo.syncServerFavorites()
        assertTrue(result.isFailure)
        assertTrue(repo.favorites().first().isEmpty())
        db.close()
    }

    @Test fun ownProfileUsesCapturedSessionAndDecodesAvatar() = runBlocking {
        prefs.saveAuth("profile-fixture-401", "fixture-cid-401", "")
        val session = repo.captureSession()
        coEvery { api.userInfo(uid = session.uid, session = session) } returns
            """{"data":{"0":{"uid":"profile-fixture-401","username":"示例昵称","avatar":"//img.nga.cn/example.png"}}}"""

        val profile = repo.userProfile(session.uid, session).getOrThrow()
        assertEquals(session.uid, profile.uid)
        assertEquals("示例昵称", profile.username)
        assertEquals("https://img.nga.cn/example.png", profile.avatar)
        db.close()
    }

    private fun threadPage(tid: String, title: String, total: Int = 1): String =
        """{"data":{"__ROWS":$total,"__T":{"0":{"tid":"$tid","subject":"$title","author":"author","authorid":"42","postdate":1,"replies":0}}}}"""
}
