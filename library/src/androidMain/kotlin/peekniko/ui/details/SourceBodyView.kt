package peekniko.ui.details

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.Parcelable
import android.util.AttributeSet
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.os.BundleCompat
import androidx.core.view.isVisible
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.io.asInputStream
import kotlinx.io.buffered
import peekniko.Peekniko
import peekniko.fileSystemStore
import peekniko.internal.bodyrenderer.BodyRendererTheme
import peekniko.internal.bodyrenderer.ChunkReader
import peekniko.internal.bodyrenderer.SpannedText
import peekniko.internal.bodyrenderer.StreamingBodyReader
import peekniko.internal.bodyrenderer.platformText
import peekniko.internal.coroutines.PeeknikoDispatchers
import peekniko.library.R
import peekniko.ui.details.SourceBodyViewModel.Content

internal class SourceBodyView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr), SourceBodyController.Display {

    private val progress: View
    private val emptyScreen: View
    private val scrollView: SourceScrollView
    private val textView: SourceTextView
    private val imageView: ImageView

    private val controller = SourceBodyController(display = this, openReader = ::openReader)

    private var scope: CoroutineScope? = null
    private var imageJob: Job? = null
    private var pendingImagePath: String? = null
    private var restoreOffset = NO_OFFSET

    private val onScroll = ViewTreeObserver.OnScrollChangedListener { onViewportChanged() }
    private val onLayout = ViewTreeObserver.OnGlobalLayoutListener { onViewportChanged() }

    init {
        inflate(context, R.layout.view_source_body, this)
        progress = findViewById(R.id.bodyProgress)
        emptyScreen = findViewById(R.id.bodyEmptyScreen)
        scrollView = findViewById(R.id.bodyScrollView)
        textView = findViewById(R.id.bodyText)
        imageView = findViewById(R.id.bodyImage)
    }

    fun renderText(content: Content.Source) {
        cancelImage()
        showScroll(text = true)
        jumpTo(0)
        controller.stream(content)
    }

    fun renderImage(filePath: String) {
        controller.stop()
        pendingImagePath = filePath
        decodePendingImage()
    }

    fun renderMessage(message: CharSequence) {
        stopRendering()
        showScroll(text = true)
        textView.text = message
        jumpTo(0)
    }

    fun showLoading() {
        stopRendering()
        progress.isVisible = true
        scrollView.isVisible = false
        emptyScreen.isVisible = false
    }

    fun showEmpty() {
        stopRendering()
        progress.isVisible = false
        scrollView.isVisible = false
        emptyScreen.isVisible = true
    }

    override fun clear() {
        textView.text = ""
    }

    override fun append(text: SpannedText) {
        textView.appendChunk(text.platformText)
    }

    override fun showReadError() {
        restoreOffset = NO_OFFSET
        textView.text = context.getString(R.string.peekniko_body_read_error)
        jumpTo(0)
    }

    override fun onEndReached() {
        if (restoreOffset == NO_OFFSET) return
        restoreOffset = restoreOffset.coerceAtMost(textView.length() - 1)
        if (restoreOffset != NO_OFFSET) restoreScroll()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val scope = CoroutineScope(SupervisorJob() + PeeknikoDispatchers.Main.immediate).also { scope = it }
        if (controller.isBound) restoreOffset = maxOf(restoreOffset, firstVisibleOffset())
        controller.attach(scope)
        decodePendingImage()
        scrollView.viewTreeObserver.addOnScrollChangedListener(onScroll)
        scrollView.viewTreeObserver.addOnGlobalLayoutListener(onLayout)
    }

    override fun onDetachedFromWindow() {
        scrollView.viewTreeObserver.removeOnScrollChangedListener(onScroll)
        scrollView.viewTreeObserver.removeOnGlobalLayoutListener(onLayout)
        controller.detach()
        scope?.cancel()
        scope = null
        super.onDetachedFromWindow()
    }

    override fun onSaveInstanceState(): Parcelable = Bundle().apply {
        putParcelable(KEY_SUPER_STATE, super.onSaveInstanceState())
        if (controller.isBound) putInt(KEY_FIRST_VISIBLE_OFFSET, maxOf(restoreOffset, firstVisibleOffset()))
    }

    override fun onRestoreInstanceState(state: Parcelable?) {
        val bundle = state as? Bundle ?: return super.onRestoreInstanceState(state)
        super.onRestoreInstanceState(BundleCompat.getParcelable(bundle, KEY_SUPER_STATE, Parcelable::class.java))
        restoreOffset = bundle.getInt(KEY_FIRST_VISIBLE_OFFSET, NO_OFFSET)
    }

    private fun stopRendering() {
        controller.stop()
        cancelImage()
    }

    private fun cancelImage() {
        imageJob?.cancel()
        imageJob = null
        pendingImagePath = null
    }

    private fun decodePendingImage() {
        val path = pendingImagePath ?: return
        val scope = scope ?: return
        imageJob?.cancel()
        imageJob = scope.launch {
            val bitmap = withContext(PeeknikoDispatchers.IO) { decodeBitmap(path) }
            pendingImagePath = null
            if (bitmap != null) showBitmap(bitmap) else showImageError()
        }
    }

    private fun showBitmap(bitmap: Bitmap) {
        showScroll(text = false)
        textView.text = ""
        imageView.setImageBitmap(bitmap)
        jumpTo(0)
    }

    private fun showImageError() {
        showScroll(text = true)
        textView.text = context.getString(R.string.peekniko_body_image_error)
        jumpTo(0)
    }

    private fun showScroll(text: Boolean) {
        progress.isVisible = false
        emptyScreen.isVisible = false
        scrollView.isVisible = true
        textView.isVisible = text
        imageView.isVisible = !text
        if (text) imageView.setImageDrawable(null)
    }

    private fun onViewportChanged() {
        if (restoreOffset != NO_OFFSET && controller.isBound) restoreScroll() else loadMoreIfNeeded()
    }

    private fun restoreScroll() {
        val layout = textView.layout
        if (layout == null || textView.length() <= restoreOffset) {
            controller.loadMore()
            return
        }
        jumpTo(textView.top + layout.getLineTop(layout.getLineForOffset(restoreOffset)))
        restoreOffset = NO_OFFSET
    }

    private fun jumpTo(scrollY: Int) {
        scrollView.stopFling()
        scrollView.scrollTo(0, scrollY)
    }

    private fun loadMoreIfNeeded() {
        val child = scrollView.getChildAt(0) ?: return
        val viewport = scrollView.height
        if (viewport == 0) return
        val below = child.height - scrollView.scrollY - viewport
        if (below <= viewport * PRELOAD_VIEWPORTS) controller.loadMore()
    }

    private fun firstVisibleOffset(): Int {
        val layout = textView.layout ?: return NO_OFFSET
        if (textView.length() == 0) return NO_OFFSET
        return layout.getLineStart(layout.getLineForVertical(scrollView.scrollY - textView.top))
    }

    private fun openReader(content: Content.Source): ChunkReader = StreamingBodyReader(
        fileStore = Peekniko.fileSystemStore,
        filePath = content.filePath,
        charset = content.charset,
        syntax = content.syntax,
        prettyPrint = content.prettyPrint,
        theme = theme(),
    )

    private fun theme(): BodyRendererTheme {
        val nightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return if (nightMode == Configuration.UI_MODE_NIGHT_YES) BodyRendererTheme.Dark else BodyRendererTheme.Light
    }

    private companion object {
        const val PRELOAD_VIEWPORTS = 3
        const val NO_OFFSET = -1
        const val KEY_SUPER_STATE = "superState"
        const val KEY_FIRST_VISIBLE_OFFSET = "firstVisibleOffset"
    }
}

private fun decodeBitmap(filePath: String): Bitmap? = try {
    Peekniko.fileSystemStore.source(filePath).buffered().asInputStream().use(BitmapFactory::decodeStream)
} catch (_: Exception) {
    null
}
