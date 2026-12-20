package peekniko.ui.details

import app.cash.turbine.test
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.matcher.any
import dev.mokkery.mock
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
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
import java.io.File

internal class SourceBodyViewModelTest : FunSpec({

    fun bodyFile(content: String): String =
        File.createTempFile("peekniko-vm", ".bin").apply { deleteOnExit(); writeText(content) }.path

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

    fun call(isRequest: Boolean, contentType: String?): NetworkCall {
        val headers = listOfNotNull(contentType?.let { NetworkHeader("Content-Type", it) })
        return if (isRequest) {
            sampleCall(id = "call-id", request = sampleRequest(headers = headers))
        } else {
            sampleCall(id = "call-id", response = sampleResponse(headers = headers))
        }
    }

    test("starts loading") {
        withFixture(isRequest = false) { state.value.isLoading shouldBe true }
    }

    test("resolves to empty when the transaction is absent") {
        withFixture(isRequest = false) { transaction ->
            state.test {
                awaitItem()
                transaction.emit(null)
                val loaded = awaitItem()
                loaded.isLoading shouldBe false
                loaded.content shouldBe null
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    test("resolves to empty when there is no body file on disk") {
        withFixture(isRequest = false, responsePath = null) { transaction ->
            state.test {
                awaitItem()
                transaction.emit(call(isRequest = false, contentType = "application/json"))
                val loaded = awaitItem()
                loaded.isLoading shouldBe false
                loaded.content shouldBe null
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    test("resolves to empty when the body file is empty") {
        withFixture(isRequest = false, responsePath = bodyFile("")) { transaction ->
            state.test {
                awaitItem()
                transaction.emit(call(isRequest = false, contentType = "application/json"))
                val loaded = awaitItem()
                loaded.isLoading shouldBe false
                loaded.content shouldBe null
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    test("exposes an image body as a path and content type, without bytes") {
        val path = bodyFile("fake-png-bytes")
        withFixture(isRequest = false, responsePath = path) { transaction ->
            state.test {
                awaitItem()
                transaction.emit(call(isRequest = false, contentType = "image/png"))
                val loaded = awaitItem()
                val image = loaded.content.shouldBeInstanceOf<SourceBodyViewModel.Content.Image>()
                image.filePath shouldBe path
                image.contentType shouldBe "image/png"
                loaded.prettyPrintState shouldBe PrettyPrintState.Unavailable
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    test("exposes an unsupported body as a plain source with highlighting and pretty print off") {
        val path = bodyFile("just some plain text")
        withFixture(isRequest = false, responsePath = path) { transaction ->
            state.test {
                awaitItem()
                transaction.emit(call(isRequest = false, contentType = "text/plain"))
                val loaded = awaitItem()
                val source = loaded.content.shouldBeInstanceOf<SourceBodyViewModel.Content.Source>()
                source.filePath shouldBe path
                source.syntax shouldBe BodySyntax.None
                source.syntaxHighlightEnabled shouldBe false
                source.prettyPrintEnabled shouldBe false
                loaded.prettyPrintState shouldBe PrettyPrintState.Unavailable
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    test("exposes a supported body and toggles pretty print on request") {
        val path = bodyFile("""{"name":"Ada"}""")
        withFixture(isRequest = false, responsePath = path) { transaction ->
            state.test {
                awaitItem()
                transaction.emit(call(isRequest = false, contentType = "application/json"))
                val enabled = awaitItem()
                val enabledSource = enabled.content.shouldBeInstanceOf<SourceBodyViewModel.Content.Source>()
                enabledSource.syntax shouldBe BodySyntax.Json
                enabledSource.syntaxHighlightEnabled shouldBe true
                enabledSource.prettyPrintEnabled shouldBe true
                enabled.prettyPrintState shouldBe PrettyPrintState.Enabled

                onPrettyPrintClick(false)
                var disabled = awaitItem()
                while (disabled.isLoading) disabled = awaitItem()
                val disabledSource = disabled.content.shouldBeInstanceOf<SourceBodyViewModel.Content.Source>()
                disabledSource.prettyPrintEnabled shouldBe false
                disabled.prettyPrintState shouldBe PrettyPrintState.Disabled
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    test("surfaces a response error as error content") {
        withFixture(isRequest = false) { transaction ->
            state.test {
                awaitItem()
                transaction.emit(
                    sampleCall(id = "call-id", response = sampleError(message = "boom", stackTrace = "a\nb")),
                )
                val loaded = awaitItem()
                val error = loaded.content.shouldBeInstanceOf<SourceBodyViewModel.Content.Error>()
                error.text shouldBe "boom\na\nb"
                loaded.prettyPrintState shouldBe PrettyPrintState.Unavailable
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    test("reads the request body and its content type for a request view") {
        val path = bodyFile("<note/>")
        withFixture(isRequest = true, requestPath = path, responsePath = bodyFile("{}")) { transaction ->
            state.test {
                awaitItem()
                transaction.emit(call(isRequest = true, contentType = "application/xml"))
                val loaded = awaitItem()
                val source = loaded.content.shouldBeInstanceOf<SourceBodyViewModel.Content.Source>()
                source.filePath shouldBe path
                source.syntax shouldBe BodySyntax.Xml
                cancelAndIgnoreRemainingEvents()
            }
        }
    }
})
