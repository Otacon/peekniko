package peekniko.ui.details

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import peekniko.NetworkCall
import peekniko.NetworkRepository
import peekniko.NetworkResponse
import peekniko.internal.coroutines.PeeknikoDispatchers
import peekniko.internal.http.BodySyntax
import peekniko.internal.http.charset
import peekniko.internal.http.contentType
import peekniko.internal.http.isRasterImageContentType
import peekniko.internal.http.toBodySyntax
import peekniko.internal.support.ViewModel

internal class SourceBodyViewModel(
    private val source: NetworkRepository,
    private val transactionId: String,
    private val isRequest: Boolean,
    backgroundDispatcher: CoroutineDispatcher = PeeknikoDispatchers.Default,
) : ViewModel() {

    private val isPrettyPrintEnabled = MutableStateFlow(true)

    val state: StateFlow<State> = combine(
        source.observeMetadata(transactionId),
        isPrettyPrintEnabled,
    ) { call, prettyPrintEnabled ->
        resolve(call, prettyPrintEnabled)
    }.flowOn(backgroundDispatcher)
        .stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = State())

    fun onPrettyPrintClick(enabled: Boolean) {
        isPrettyPrintEnabled.value = enabled
    }

    private fun resolve(call: NetworkCall?, prettyPrintEnabled: Boolean): State {
        call ?: return State(isLoading = false)

        val contentType = when {
            isRequest -> call.request.headers.contentType()
            else -> when (val response = call.response) {
                is NetworkResponse.Response -> response.headers.contentType()
                is NetworkResponse.Error -> return errorState(response)
                null -> return State(isLoading = false)
            }
        }

        val path = when {
            isRequest -> source.requestBodyFilePath(transactionId)
            else -> source.responseBodyFilePath(transactionId)
        } ?: return State(isLoading = false)

        if (contentType != null && contentType.isRasterImageContentType()) {
            return State(isLoading = false, content = Content.Image(filePath = path))
        }

        val syntax = contentType.toBodySyntax()
        val prettyPrintState = when {
            syntax == BodySyntax.None -> PrettyPrintState.Unavailable
            prettyPrintEnabled -> PrettyPrintState.Enabled
            else -> PrettyPrintState.Disabled
        }
        return State(
            isLoading = false,
            content = Content.Source(
                filePath = path,
                syntax = syntax,
                prettyPrint = prettyPrintState == PrettyPrintState.Enabled,
                charset = contentType.charset(),
            ),
            prettyPrintState = prettyPrintState,
        )
    }

    private fun errorState(error: NetworkResponse.Error): State = State(
        isLoading = false,
        content = Content.Error("${error.exceptionMessage}\n${error.stackTrace}"),
    )

    internal data class State(
        val isLoading: Boolean = true,
        val content: Content? = null,
        val prettyPrintState: PrettyPrintState = PrettyPrintState.Unavailable,
    )

    internal sealed interface Content {
        data class Source(
            val filePath: String,
            val syntax: BodySyntax,
            val prettyPrint: Boolean,
            val charset: String?,
        ) : Content

        data class Error(val text: String) : Content

        data class Image(val filePath: String) : Content
    }
}
