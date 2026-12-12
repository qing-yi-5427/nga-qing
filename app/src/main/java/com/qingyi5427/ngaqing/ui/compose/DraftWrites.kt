package com.qingyi5427.ngaqing.ui.compose

import com.qingyi5427.ngaqing.data.repository.NgaRepository
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A new editor for the same account and destination must see the previous editor's final write. */
internal object DraftWrites {
    data class Destination(val repo: NgaRepository, val owner: String, val key: String)

    private val pending = ConcurrentHashMap<Destination, Job>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    fun enqueue(destination: Destination, immediate: Boolean, write: suspend () -> Unit) {
        val job = scope.launch(start = CoroutineStart.LAZY) {
            if (!immediate) delay(300)
            val current = currentCoroutineContext().job
            mutex.withLock {
                if (pending[destination] === current) write()
            }
        }
        pending.put(destination, job)?.cancel()
        job.invokeOnCompletion { pending.remove(destination, job) }
        job.start()
    }

    suspend fun await(destination: Destination) {
        while (true) {
            val job = pending[destination] ?: return
            job.join()
            pending.remove(destination, job)
        }
    }
}
