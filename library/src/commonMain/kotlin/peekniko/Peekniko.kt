package peekniko

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.io.RawSource
import peekniko.internal.bodyrenderer.*
import peekniko.internal.clipboard.createClipboard
import peekniko.internal.export.ClipboardExporter
import peekniko.internal.export.CurlClipboardExporter
import peekniko.internal.export.TextClipboardExporter
import peekniko.internal.formatting.ReadableTimeFormatter
import peekniko.internal.io.FileStore
import peekniko.internal.notifications.Notifications
import peekniko.internal.notifications.RepositoryNotificationObserver
import peekniko.internal.notifications.createNotifications
import peekniko.ui.details.BodyViewModel
import peekniko.ui.details.NetworkCallDetailViewModel
import peekniko.ui.details.SourceBodyViewModel
import peekniko.ui.details.SummaryViewModel

public object Peekniko {
    private val initializationLock = SynchronizedObject()
    private lateinit var repository: NetworkRepository
    private lateinit var notificationObserver: RepositoryNotificationObserver
    private lateinit var notificationService: Notifications

    public val networkRepository: NetworkRepository
        get() = synchronized(initializationLock) { repository }

    internal val notifications: Notifications
        get() = synchronized(initializationLock) { notificationService }

    public fun configure(configure: Configuration.() -> Unit) {
        val configuration = Configuration().apply(configure)
        synchronized(initializationLock) {
            if (::notificationObserver.isInitialized) return
            repository = configuration.storage
            notificationService = createNotifications()
            notificationObserver = RepositoryNotificationObserver(repository, notificationService)
        }
    }

    public class Configuration internal constructor() {
        private var configuredStorage: NetworkRepository? = null

        public var storage: NetworkRepository
            get() = configuredStorage ?: defaultStorage().also { configuredStorage = it }
            set(value) {
                configuredStorage = value
            }
    }

    internal val bodyRenderer: BodyRenderer by lazy {
        BodyRendererComposite(
            renderers = listOf(
                BodyRendererJson(),
                BodyRendererXml(),
                BodyRendererHtml(),
                BodyRendererFormUrlEncoded(),
            ),
        )
    }

    private val clipboard by lazy {
        createClipboard()
    }

    private val curlExporter: ClipboardExporter by lazy {
        CurlClipboardExporter(clipboard)
    }

    private val textExporter: ClipboardExporter by lazy {
        TextClipboardExporter(
            clipboard = clipboard,
            bodyRenderer = bodyRenderer,
            timeFormatter = ReadableTimeFormatter(includeMillis = true),
        )
    }

    internal fun createNetworkCallDetailViewModel(transactionId: String?): NetworkCallDetailViewModel =
        NetworkCallDetailViewModel(
            transactionId = transactionId,
            networkRepository = networkRepository
        )

    internal fun createSummaryViewModel(transactionId: String): SummaryViewModel =
        SummaryViewModel(
            transactionId = transactionId,
            repository = networkRepository,
            timeFormatter = ReadableTimeFormatter(includeMillis = true),
            curlExporter = curlExporter,
            textExporter = textExporter,
        )

    internal fun createBodyViewModel(transactionId: String, isRequest: Boolean): BodyViewModel =
        BodyViewModel(
            repository = networkRepository,
            themeProvider = BodyRendererThemeProvider(),
            bodyRenderer = bodyRenderer,
            transactionId = transactionId,
            isRequest = isRequest,
        )

    internal fun createSourceBodyViewModel(transactionId: String, isRequest: Boolean): SourceBodyViewModel =
        SourceBodyViewModel(
            source = networkRepository,
            transactionId = transactionId,
            isRequest = isRequest,
        )

    internal fun createBodyReader(content: SourceBodyViewModel.Content.Source, darkTheme: Boolean): ChunkReader =
        StreamingBodyReader(
            openSource = { fileStore.source(content.path) },
            charset = content.charset,
            syntax = content.syntax,
            prettyPrint = content.prettyPrint,
            theme = if (darkTheme) BodyRendererTheme.Dark else BodyRendererTheme.Light,
        )

    internal fun openBody(path: String): RawSource = fileStore.source(path)
}

// A single instance: the views open the body file paths from it, and another MemoryFileStore would be empty.
internal expect val Peekniko.fileStore: FileStore
