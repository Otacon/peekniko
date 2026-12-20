package peekniko.ui.details

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import peekniko.NetworkCall
import peekniko.NetworkRepository
import peekniko.NetworkResponse
import peekniko.internal.http.BodySyntax
import peekniko.internal.http.contentType
import peekniko.internal.http.isRasterImageContentType
import peekniko.internal.http.toBodySyntax
import peekniko.internal.support.ViewModel
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
internal class SourceBodyViewModel(
    private val source: NetworkRepository,
    private val transactionId: String,
    private val isRequest: Boolean,
    backgroundDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val isPrettyPrintEnabled = MutableStateFlow(true)

    val state: StateFlow<State> = combine(
        source.observeMetadata(transactionId),
        isPrettyPrintEnabled,
    ) { call, prettyPrintEnabled ->
        call to prettyPrintEnabled
    }.transformLatest { (call, prettyPrintEnabled) ->
        emit(State(isLoading = true))
        emit(resolve(call, prettyPrintEnabled))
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

        val path = if (isRequest) source.requestBodyFilePath(transactionId) else source.responseBodyFilePath(transactionId)
        val size = path?.let { runCatching { File(it).length() }.getOrDefault(0L) } ?: 0L
        if (path == null || size == 0L) return State(isLoading = false)

        if (contentType != null && contentType.isRasterImageContentType()) {
            return State(
                isLoading = false,
                content = Content.Image(filePath = path, contentType = contentType),
                prettyPrintState = PrettyPrintState.Unavailable,
            )
        }

        val syntax = contentType.toBodySyntax()
        val supported = syntax != BodySyntax.None
        return State(
            isLoading = false,
            content = Content.Source(
                filePath = path,
                contentType = contentType,
                syntax = syntax,
                prettyPrintEnabled = supported && prettyPrintEnabled,
                syntaxHighlightEnabled = supported,
            ),
            prettyPrintState = when {
                !supported -> PrettyPrintState.Unavailable
                prettyPrintEnabled -> PrettyPrintState.Enabled
                else -> PrettyPrintState.Disabled
            },
        )
    }

    private fun errorState(error: NetworkResponse.Error): State = State(
        isLoading = false,
        content = Content.Error("${error.exceptionMessage}\n${error.stackTrace}"),
        prettyPrintState = PrettyPrintState.Unavailable,
    )

    internal data class State(
        val isLoading: Boolean = true,
        val content: Content? = null,
        val prettyPrintState: PrettyPrintState = PrettyPrintState.Unavailable,
    )

    internal sealed interface Content {
        data class Source(
            val filePath: String,
            val contentType: String?,
            val syntax: BodySyntax,
            val prettyPrintEnabled: Boolean,
            val syntaxHighlightEnabled: Boolean,
        ) : Content

        data class Error(val text: String) : Content

        data class Image(val filePath: String, val contentType: String?) : Content
    }
}
