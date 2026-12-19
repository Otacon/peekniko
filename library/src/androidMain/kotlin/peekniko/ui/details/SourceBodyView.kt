package peekniko.ui.details

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.isVisible
import peekniko.library.R

internal class SourceBodyView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr), SourceBodyController.Display {

    private val progress: View
    private val emptyScreen: View
    private val scrollView: ScrollView
    private val textView: TextView
    private val imageView: ImageView

    private val controller = SourceBodyController(this)

    private val onScroll = ViewTreeObserver.OnScrollChangedListener { loadMoreIfNeeded() }
    private val onLayout = ViewTreeObserver.OnGlobalLayoutListener { loadMoreIfNeeded() }

    init {
        inflate(context, R.layout.view_source_body, this)
        progress = findViewById(R.id.bodyProgress)
        emptyScreen = findViewById(R.id.bodyEmptyScreen)
        scrollView = findViewById(R.id.bodyScrollView)
        textView = findViewById(R.id.bodyText)
        imageView = findViewById(R.id.bodyImage)
        textView.setTextIsSelectable(true)
        textView.typeface = Typeface.MONOSPACE
    }

    fun renderText(filePath: String, contentType: String?, prettyPrint: Boolean) {
        showScroll(text = true)
        textView.text = ""
        scrollView.scrollTo(0, 0)
        controller.streamText(filePath, contentType, prettyPrint)
    }

    fun renderImage(filePath: String) {
        controller.decodeImage(filePath)
    }

    fun renderMessage(message: CharSequence) {
        controller.stop()
        showScroll(text = true)
        textView.text = message
        scrollView.scrollTo(0, 0)
    }

    fun showLoading() {
        controller.stop()
        progress.isVisible = true
        scrollView.isVisible = false
        emptyScreen.isVisible = false
    }

    fun showEmpty() {
        controller.stop()
        progress.isVisible = false
        scrollView.isVisible = false
        emptyScreen.isVisible = true
    }

    override fun appendText(text: CharSequence) {
        textView.append(text)
    }

    override fun showBitmap(bitmap: Bitmap) {
        showScroll(text = false)
        imageView.setImageBitmap(bitmap)
        scrollView.scrollTo(0, 0)
    }

    override fun showImageError() {
        showScroll(text = true)
        textView.text = context.getString(R.string.peekniko_body_image_error)
        scrollView.scrollTo(0, 0)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        controller.onAttached()
        scrollView.viewTreeObserver.addOnScrollChangedListener(onScroll)
        scrollView.viewTreeObserver.addOnGlobalLayoutListener(onLayout)
    }

    override fun onDetachedFromWindow() {
        scrollView.viewTreeObserver.removeOnScrollChangedListener(onScroll)
        scrollView.viewTreeObserver.removeOnGlobalLayoutListener(onLayout)
        controller.onDetached()
        super.onDetachedFromWindow()
    }

    private fun showScroll(text: Boolean) {
        progress.isVisible = false
        emptyScreen.isVisible = false
        scrollView.isVisible = true
        textView.isVisible = text
        imageView.isVisible = !text
        if (text) imageView.setImageDrawable(null)
    }

    private fun loadMoreIfNeeded() {
        val child = scrollView.getChildAt(0) ?: return
        val viewport = scrollView.height
        if (viewport == 0) return
        val below = child.height - scrollView.scrollY - viewport
        if (below <= viewport * PRELOAD_VIEWPORTS) controller.loadMore()
    }

    private companion object {
        const val PRELOAD_VIEWPORTS = 3
    }
}
