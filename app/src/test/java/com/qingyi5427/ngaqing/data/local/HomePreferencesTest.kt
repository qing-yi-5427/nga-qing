package com.qingyi5427.ngaqing.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = android.app.Application::class)
class HomePreferencesTest {
    @Test fun sessionAndAppearanceShareOneUiObserverAcrossAccountChanges() = runBlocking {
        val reads = AtomicInteger()
        val subscribed = CompletableDeferred<Unit>()
        val store = object : DataStore<Preferences> {
            private val current = MutableStateFlow(emptyPreferences())
            override val data = current.onStart {
                if (reads.incrementAndGet() == 2) subscribed.complete(Unit)
            }
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                transform(current.value).also { current.value = it }
        }
        val prefs = UserPreferences(store)
        val scope = CoroutineScope(Dispatchers.Default)
        try {
            withTimeout(5_000) {
                val snapshots = prefs.home.stateIn(scope)
                val initial = snapshots.first()
                assertEquals("system", initial.theme)
                prefs.setTheme("dark")
                prefs.setReadingTextScale(1.27f)
                prefs.setReadingLineSpacing(1.08f)
                prefs.setShowSignatures(false)
                prefs.saveAuth("100", "first", "A")
                val loggedIn = snapshots.first { it.session.uid == "100" }
                assertEquals("first", loggedIn.session.cid)
                assertEquals(HomePreferences(loggedIn.session, "dark", 1.27f, 1.08f, false), loggedIn)
                prefs.saveAuth("100", "renewed", "A")
                val next = snapshots.first { it.session.revision > loggedIn.session.revision }
                assertEquals("renewed", next.session.cid)
                prefs.clearAuth()
                val guest = snapshots.first { it.session.uid.isEmpty() }
                assertEquals("", guest.session.cid)
                assertEquals(next.copy(session = guest.session), guest)
                // The HTTP credential observer remains active alongside the UI.
                subscribed.await()
                assertEquals(2, reads.get())
            }
        } finally {
            scope.cancel()
        }
    }
}
