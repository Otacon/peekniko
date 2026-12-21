package peekniko.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import peekniko.Peekniko
import peekniko.ui.details.SourceBodyViewModel

@Composable
internal fun BodyTab(callId: String, isRequest: Boolean, modifier: Modifier = Modifier) {
    val viewModel = retainedViewModel(SourceBodyViewModel::class, key = if (isRequest) "request" else "response") {
        Peekniko.createSourceBodyViewModel(callId, isRequest = isRequest)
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
    when (val content = state.content) {
        is SourceBodyViewModel.Content.Source -> SourceBodyText(content, darkTheme = isSystemInDarkTheme(), modifier)
        is SourceBodyViewModel.Content.Image -> FileImage(content.filePath, contentDescription = "Body image", modifier)
        is SourceBodyViewModel.Content.Error -> BodyMessage(content.text, modifier)
        null -> Text("Empty body", modifier = modifier.fillMaxSize().padding(16.dp))
    }
}
