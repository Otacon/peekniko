package peekniko.ui.details

import app.cash.turbine.test
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.matcher.any
import dev.mokkery.mock
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.MutableSharedFlow
import peekniko.NetworkCall
import peekniko.NetworkHeader
import peekniko.NetworkRepository
import peekniko.internal.http.BodySyntax
import peekniko.sampleCall
import peekniko.sampleError
import peekniko.sampleRequest
import peekniko.sampleResponse
import peekniko.withViewModel

internal class SourceBodyViewModelTest : FunSpec({

    suspend fun withFixture(
        isRequest: Boolean,
        requestPath: String? = null,
        responsePath: String? = null,
        block: suspend SourceBodyViewModel.(MutableSharedFlow<NetworkCall?>) -> Unit,
    ) {
        // replay = 1 keeps the emission for the eagerly started collector even if it subscribes late.
        val transaction = MutableSharedFlow<NetworkCall?>(replay = 1)
        val source = mock<NetworkRepository> {
            every { observeMetadata(any()) } returns transaction
            every { requestBodyFilePath(any()) } returns requestPath
            every { responseBodyFilePath(any()) } returns responsePath
        }
        withViewModel(
            createViewModel = { backgroundDispatcher ->
                SourceBodyViewModel(
                    source = source,
                    transactionId = "call-id",
                    isRequest = isRequest,
                    backgroundDispatcher = backgroundDispatcher,
                )
            },
        ) { viewModel -> viewModel.block(transaction) }
    }

    fun headers(contentType: String?) = listOfNotNull(contentType?.let { NetworkHeader("Content-Type", it) })

    fun responseCall(contentType: String?): NetworkCall =
        sampleCall(id = "call-id", response = sampleResponse(headers = headers(contentType)))

    fun requestCall(contentType: String?): NetworkCall =
        sampleCall(id = "call-id", request = sampleRequest(headers = headers(contentType)))

    suspend fun SourceBodyViewModel.loadedState(
        transaction: MutableSharedFlow<NetworkCall?>,
        call: NetworkCall?,
    ): SourceBodyViewModel.State {
        var loaded: SourceBodyViewModel.State? = null
        state.test {
            awaitItem()
            transaction.emit(call)
            loaded = awaitItem()
            cancelAndIgnoreRemainingEvents()
        }
        return checkNotNull(loaded)
    }

    test("starts loading") {
        withFixture(isRequest = false) { state.value.isLoading shouldBe true }
    }

    test("resolves to empty when the transaction is absent") {
        withFixture(isRequest = false) { transaction ->
            loadedState(transaction, null) shouldBe SourceBodyViewModel.State(isLoading = false)
        }
    }

    test("resolves to empty while the response is still pending") {
        withFixture(isRequest = false, responsePath = "/response") { transaction ->
            loadedState(transaction, sampleCall(id = "call-id")) shouldBe SourceBodyViewModel.State(isLoading = false)
        }
    }

    test("resolves to empty when there is no body") {
        withFixture(isRequest = false, responsePath = null) { transaction ->
            loadedState(transaction, responseCall("application/json")) shouldBe
                SourceBodyViewModel.State(isLoading = false)
        }
    }

    test("exposes an image body by its path") {
        withFixture(isRequest = false, responsePath = "/image") { transaction ->
            loadedState(transaction, responseCall("image/png")) shouldBe SourceBodyViewModel.State(
                isLoading = false,
                content = SourceBodyViewModel.Content.Image(filePath = "/image"),
            )
        }
    }

    test("exposes an unsupported body as plain source without pretty print") {
        withFixture(isRequest = false, responsePath = "/text") { transaction ->
            loadedState(transaction, responseCall("text/plain; charset=ISO-8859-1")) shouldBe SourceBodyViewModel.State(
                isLoading = false,
                content = SourceBodyViewModel.Content.Source(
                    filePath = "/text",
                    syntax = BodySyntax.None,
                    prettyPrint = false,
                    charset = "ISO-8859-1",
                ),
                prettyPrintState = PrettyPrintState.Unavailable,
            )
        }
    }

    test("exposes a body without a content type as plain source") {
        withFixture(isRequest = false, responsePath = "/raw") { transaction ->
            loadedState(transaction, responseCall(null)).content shouldBe SourceBodyViewModel.Content.Source(
                filePath = "/raw",
                syntax = BodySyntax.None,
                prettyPrint = false,
                charset = null,
            )
        }
    }

    test("exposes a supported body pretty printed and toggles pretty print on request") {
        withFixture(isRequest = false, responsePath = "/json") { transaction ->
            state.test {
                awaitItem()
                transaction.emit(responseCall("application/json"))
                awaitItem() shouldBe SourceBodyViewModel.State(
                    isLoading = false,
                    content = SourceBodyViewModel.Content.Source("/json", BodySyntax.Json, prettyPrint = true, charset = null),
                    prettyPrintState = PrettyPrintState.Enabled,
                )

                onPrettyPrintClick(false)
                awaitItem() shouldBe SourceBodyViewModel.State(
                    isLoading = false,
                    content = SourceBodyViewModel.Content.Source("/json", BodySyntax.Json, prettyPrint = false, charset = null),
                    prettyPrintState = PrettyPrintState.Disabled,
                )
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    test("does not emit again when the call changes but the shown body does not") {
        withFixture(isRequest = true, requestPath = "/request") { transaction ->
            state.test {
                awaitItem()
                transaction.emit(requestCall("application/xml"))
                awaitItem().content shouldBe
                    SourceBodyViewModel.Content.Source("/request", BodySyntax.Xml, prettyPrint = true, charset = null)

                transaction.emit(requestCall("application/xml").copy(response = sampleResponse()))
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    test("surfaces a response error as error content") {
        withFixture(isRequest = false) { transaction ->
            loadedState(
                transaction,
                sampleCall(id = "call-id", response = sampleError(message = "boom", stackTrace = "a\nb")),
            ) shouldBe SourceBodyViewModel.State(
                isLoading = false,
                content = SourceBodyViewModel.Content.Error("boom\na\nb"),
            )
        }
    }

    test("reads the request body and its content type for a request view") {
        withFixture(isRequest = true, requestPath = "/request", responsePath = "/response") { transaction ->
            loadedState(transaction, requestCall("application/xml")).content shouldBe
                SourceBodyViewModel.Content.Source("/request", BodySyntax.Xml, prettyPrint = true, charset = null)
        }
    }
})
