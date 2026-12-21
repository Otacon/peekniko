package peekniko.ui

import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.readByteArray
import peekniko.Peekniko
import peekniko.fileSystemStore
import peekniko.internal.bodyrenderer.BodyRendererTheme
import peekniko.internal.bodyrenderer.SpannedText
import peekniko.internal.bodyrenderer.StreamingBodyReader
import peekniko.internal.bodyrenderer.toAnnotatedString
import peekniko.internal.coroutines.PeeknikoDispatchers
import peekniko.ui.details.SourceBodyController
import peekniko.ui.details.SourceBodyViewModel.Content

@Composable
internal fun SourceBodyText(content: Content.Source, darkTheme: Boolean, modifier: Modifier = Modifier) {
    val scrollState = remember(content) { ScrollState(initial = 0) }
    val text = remember(content, darkTheme) { StreamedText() }
    val controller = remember(text) {
        SourceBodyController(
            display = text,
            openReader = { source ->
                StreamingBodyReader(
                    fileStore = Peekniko.fileSystemStore,
                    filePath = source.filePath,
                    charset = source.charset,
                    syntax = source.syntax,
                    prettyPrint = source.prettyPrint,
                    theme = if (darkTheme) BodyRendererTheme.Dark else BodyRendererTheme.Light,
                )
            },
        )
    }

    LaunchedEffect(controller) {
        controller.attach(this)
        controller.stream(content)
        try {
            awaitCancellation()
        } finally {
            controller.detach()
        }
    }

    LaunchedEffect(controller, scrollState) {
        snapshotFlow {
            val viewport = scrollState.viewportSize
            // The append count makes every chunk a new value, so a chunk that adds no height still asks for more.
            text.appendCount to (viewport > 0 && scrollState.maxValue - scrollState.value <= viewport * PRELOAD_VIEWPORTS)
        }.collect { (_, nearEnd) ->
            if (nearEnd) controller.loadMore()
        }
    }

    ScrollableBody(scrollState, modifier) {
        val message = text.message
        if (message != null) {
            BodyMonospaceText(AnnotatedString(message))
        } else {
            for (block in text.blocks) BodyMonospaceText(block)
        }
    }
}

@Composable
internal fun BodyMessage(message: String, modifier: Modifier = Modifier) {
    ScrollableBody(rememberScrollState(), modifier) {
        BodyMonospaceText(AnnotatedString(message))
    }
}

@Composable
internal fun ScrollableBody(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        SelectionContainer(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(16.dp),
                content = content,
            )
        }
        // The default style draws a black thumb, which can't be seen on the dark theme.
        val thumb = MaterialTheme.colorScheme.onSurface
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(scrollState),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp),
            style = LocalScrollbarStyle.current.copy(
                unhoverColor = thumb.copy(alpha = 0.3f),
                hoverColor = thumb.copy(alpha = 0.6f),
            ),
        )
    }
}

@Composable
internal fun FileImage(filePath: String, contentDescription: String?, modifier: Modifier = Modifier) {
    val bytes by produceState<ByteArray?>(null, filePath) {
        value = withContext(PeeknikoDispatchers.Default) {
            runCatching { Peekniko.fileSystemStore.source(filePath).buffered().use { it.readByteArray() } }
                .getOrDefault(ByteArray(0))
        }
    }
    when (val loaded = bytes) {
        null -> Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        else -> ByteArrayImage(loaded, contentDescription = contentDescription, modifier = modifier)
    }
}

@Composable
private fun BodyMonospaceText(text: AnnotatedString) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth(),
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.bodyMedium,
    )
}

private class StreamedText : SourceBodyController.Display {

    val blocks = mutableStateListOf<AnnotatedString>()
    var message by mutableStateOf<String?>(null)
        private set
    var appendCount by mutableIntStateOf(0)
        private set

    private var pending = AnnotatedString("")

    override fun clear() {
        blocks.clear()
        message = null
        pending = AnnotatedString("")
    }

    override fun append(text: SpannedText) {
        pending += text.toAnnotatedString()
        val lineEnd = pending.text.lastIndexOf('\n')
        when {
            lineEnd >= 0 -> {
                blocks += pending.subSequence(0, lineEnd)
                pending = pending.subSequence(lineEnd + 1, pending.length)
            }

            // A body without line breaks (minified JSON, say) would otherwise never show until the end of the file.
            pending.length >= MAX_PENDING_CHARS -> flush()
        }
        appendCount++
    }

    override fun showReadError() {
        message = "Unable to read the body"
    }

    override fun onEndReached() {
        flush()
    }

    private fun flush() {
        if (pending.isNotEmpty()) blocks += pending
        pending = AnnotatedString("")
    }

    private companion object {
        const val MAX_PENDING_CHARS = 16 * 1024
    }
}

private const val PRELOAD_VIEWPORTS = 3
