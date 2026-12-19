package peekniko.ui.details

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import peekniko.Peekniko
import peekniko.internal.bodyrenderer.StreamingBodyReader
import peekniko.internal.bodyrenderer.bodyCharset
import peekniko.internal.bodyrenderer.platformText
import peekniko.internal.http.toBodySyntax

internal class SourceBodyController(private val display: Display) {

    internal interface Display {
        fun appendText(text: CharSequence)
        fun showBitmap(bitmap: Bitmap)
        fun showImageError()
    }

    private var scope = newScope()
    private val readerMutex = Mutex()

    private var reader: StreamingBodyReader? = null
    private var loadJob: Job? = null
    private var imageJob: Job? = null
    private var atEnd = false

    fun streamText(filePath: String, contentType: String?, prettyPrint: Boolean) {
        swapReader(buildReader(filePath, contentType, prettyPrint))
        loadMore()
    }

    fun decodeImage(filePath: String) {
        swapReader(null)
        imageJob?.cancel()
        imageJob = scope.launch {
            decodeBitmap(filePath)?.let { display.showBitmap(it) } ?: display.showImageError()
        }
    }

    private suspend fun decodeBitmap(filePath: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            BitmapFactory.decodeFile(filePath)
        } catch (_: Exception) {
            null
        }
    }

    fun stop() {
        imageJob?.cancel()
        imageJob = null
        swapReader(null)
    }

    fun onAttached() {
        if (!scope.isActive) scope = newScope()
    }

    fun onDetached() {
        stop()
        scope.cancel()
    }

    fun loadMore() {
        val current = reader ?: return
        if (atEnd || loadJob?.isActive == true) return
        loadJob = scope.launch {
            val chunk = withContext(Dispatchers.IO) {
                readerMutex.withLock { if (reader === current) current.next() else null }
            }
            if (reader !== current) return@launch
            if (chunk == null) {
                atEnd = true
                return@launch
            }
            display.appendText(chunk.platformText)
        }
    }

    private fun swapReader(next: StreamingBodyReader?) {
        loadJob?.cancel()
        loadJob = null
        atEnd = false
        val previous = reader
        reader = next
        if (previous != null && previous !== next) {
            // Close on a scope that outlives the view's own, so onDetached()'s scope.cancel() can't abort
            // releasing the file descriptor; the mutex still serialises it with any in-flight read.
            closeScope.launch { readerMutex.withLock { runCatching { previous.close() } } }
        }
    }

    private fun buildReader(filePath: String, contentType: String?, prettyPrint: Boolean) = StreamingBodyReader(
        filePath = filePath,
        charset = contentType.bodyCharset(),
        syntax = contentType.toBodySyntax(),
        prettyPrint = prettyPrint,
        theme = Peekniko.bodyRendererThemeProvider.theme,
        renderers = Peekniko.streamingBodyRendererFactory,
    )

    private companion object {
        // App-lifetime scope for the fire-and-forget reader closes; never tied to a single view's lifecycle.
        private val closeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

private fun newScope() = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
