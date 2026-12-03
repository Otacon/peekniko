package peekniko.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import peekniko.Peekniko
import peekniko.internal.bodyrenderer.PagedBodyFile
import peekniko.internal.bodyrenderer.toAnnotatedString
import peekniko.ui.details.BodyViewModel

@Composable
internal fun BodyTab(callId: String, isRequest: Boolean, modifier: Modifier = Modifier) {
    val viewModel = retainedViewModel(BodyViewModel::class, key = if (isRequest) "request" else "response") {
        Peekniko.createBodyViewModel(callId, isRequest = isRequest)
    }
    val state by viewModel.state.collectAsState()
    TopBarActionsEffect {
        PrettyPrintAction(
            prettyPrintState = state.prettyPrintState,
            onPrettyPrintClick = viewModel::onPrettyPrintClick,
        )
    }
    if (state.isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    when (val body = state.body) {
        is BodyViewModel.Body.Image -> ByteArrayImage(body.bytes, contentDescription = "Body image", modifier = modifier)
        is BodyViewModel.Body.File -> BodyFile(body.file, modifier)
        // Bodies are only text when the ViewModel has no BodyFileWriter.
        is BodyViewModel.Body.Text, null -> BodyEmpty(modifier)
    }
}

/** Shows [file] a page per item, so only the pages on screen are read and laid out. */
@Composable
private fun BodyFile(file: PagedBodyFile, modifier: Modifier) {
    val pageCount = remember(file) { runCatching { file.pageCount }.getOrDefault(0) }
    if (pageCount == 0) {
        BodyEmpty(modifier)
        return
    }
    SelectionContainer {
        LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            items(pageCount) { page ->
                val text = remember(file, page) {
                    runCatching { file.readPage(page).toAnnotatedString() }.getOrNull()
                }
                // A page ends with the line break before the next page, which starts a line of its own anyway.
                text?.let {
                    Text(
                        text = if (it.endsWith("\n")) it.subSequence(0, it.length - 1) else it,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun BodyEmpty(modifier: Modifier) {
    Text("Empty body", modifier = modifier.fillMaxSize().padding(16.dp))
}
