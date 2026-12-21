package peekniko.ui.details

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import peekniko.internal.bodyrenderer.ChunkReader
import peekniko.internal.bodyrenderer.SpannedText
import peekniko.internal.coroutines.PeeknikoDispatchers
import peekniko.ui.details.SourceBodyViewModel.Content

internal class SourceBodyController(
    private val display: Display,
    private val openReader: (Content.Source) -> ChunkReader,
    private val ioDispatcher: CoroutineDispatcher = PeeknikoDispatchers.IO,
) {

    internal interface Display {
        fun clear()
        fun append(text: SpannedText)
        fun showReadError()
        fun onEndReached()
    }

    private var scope: CoroutineScope? = null
    private var content: Content.Source? = null
    private var completed = false
    private var stream: Job? = null
    private var requests: Channel<Unit>? = null

    val isBound: Boolean get() = content != null

    fun attach(scope: CoroutineScope) {
        this.scope = scope
        if (content != null && !completed) start()
    }

    fun detach() {
        cancelStream()
        scope = null
    }

    fun stream(content: Content.Source) {
        this.content = content
        start()
    }

    fun stop() {
        content = null
        cancelStream()
    }

    fun loadMore() {
        requests?.trySend(Unit)
    }

    private fun start() {
        cancelStream()
        completed = false
        display.clear()
        val content = content ?: return
        val scope = scope ?: return
        val requests = Channel<Unit>(Channel.CONFLATED)
        this.requests = requests
        stream = scope.launch { read(content, requests) }
        loadMore()
    }

    private fun cancelStream() {
        stream?.cancel()
        stream = null
        requests = null
    }

    private suspend fun read(content: Content.Source, requests: ReceiveChannel<Unit>) {
        val reader = openReader(content)
        try {
            for (request in requests) {
                val chunk = withContext(ioDispatcher + NonCancellable) { reader.next() }
                currentCoroutineContext().ensureActive()
                if (chunk == null) {
                    completed = true
                    display.onEndReached()
                    break
                }
                display.append(chunk)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A read can fail because the stream was replaced or stopped under it: that's no read error to show.
            currentCoroutineContext().ensureActive()
            completed = true
            display.showReadError()
        } finally {
            withContext(ioDispatcher + NonCancellable) { reader.close() }
        }
    }
}
