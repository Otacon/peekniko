package peekniko

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import peekniko.internal.bodyrenderer.*
import peekniko.internal.clipboard.createClipboard
import peekniko.internal.export.ClipboardExporter
import peekniko.internal.export.CurlClipboardExporter
import peekniko.internal.export.TextClipboardExporter
import peekniko.internal.formatting.ReadableTimeFormatter
import peekniko.internal.notifications.Notifications
import peekniko.internal.notifications.RepositoryNotificationObserver
import peekniko.internal.notifications.createNotifications
import peekniko.internal.support.ViewModelFactory
import peekniko.internal.support.ViewModelStore
import peekniko.internal.support.initializer
import peekniko.internal.support.viewModelFactory
import peekniko.ui.details.BodyViewModel
import peekniko.ui.details.NetworkCallDetailViewModel
import peekniko.ui.details.SummaryViewModel
import peekniko.ui.networkcalls.PeeknikoViewModel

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
        public var storage: NetworkRepository = NetworkRepositoryInMemory()

        public fun inMemoryStorage(maxApiCalls: Int = 100) {
            require(maxApiCalls > 0) { "maxApiCalls must be positive" }
            storage = NetworkRepositoryInMemory(maxApiCalls)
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

    internal val peeknikoViewModel: ViewModelFactory by lazy {
        viewModelFactory {
            initializer { PeeknikoViewModel(networkRepository) }
        }
    }

    internal fun getPeeknikoViewModel(store: ViewModelStore): PeeknikoViewModel =
        store.getOrCreate(PeeknikoViewModel::class, peeknikoViewModel)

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

    private val bodyFileWriter: BodyFileWriter by lazy {
        PagedBodyFileWriter(createBodyFileStore())
    }

    internal fun createBodyViewModel(transactionId: String, isRequest: Boolean): BodyViewModel =
        BodyViewModel(
            repository = networkRepository,
            themeProvider = BodyRendererThemeProvider(),
            bodyRenderer = bodyRenderer,
            transactionId = transactionId,
            isRequest = isRequest,
            bodyFileWriter = bodyFileWriter,
        )
}
