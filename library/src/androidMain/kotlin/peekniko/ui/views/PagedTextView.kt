package peekniko.ui.views

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.ViewTreeObserver
import androidx.appcompat.widget.AppCompatTextView
import peekniko.internal.bodyrenderer.PagedBodyFile
import peekniko.internal.bodyrenderer.toSpannable

/**
 * Shows a [PagedBodyFile], reading it a page at a time: starts with the first page and
 * appends the next one whenever the end of the text comes within a screen of being visible, e.g. while the
 * enclosing ScrollView scrolls. Shows nothing when there is no file or it cannot be read.
 */
internal class PagedTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.textViewStyle,
) : AppCompatTextView(context, attrs, defStyleAttr) {

    private var file: PagedBodyFile? = null
    private var loadedPages = 0
    private val visibleRect = Rect()
    private val scrollListener = ViewTreeObserver.OnScrollChangedListener { appendPageIfNearEnd() }

    /** Pages in the file; 0 when it is blank, missing or unreadable. */
    val pageCount: Int get() = file?.let { runCatching { it.pageCount }.getOrNull() } ?: 0

    /** Shows the first page of [file]. Does nothing if [file] is the one already shown. */
    fun setFile(file: PagedBodyFile?) {
        if (file == this.file) return
        this.file = file
        loadedPages = 0
        text = null
        appendPage()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnScrollChangedListener(scrollListener)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnScrollChangedListener(scrollListener)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        // A page shorter than the screen leaves the end visible without any scrolling.
        post { appendPageIfNearEnd() }
    }

    private fun appendPageIfNearEnd() {
        if (!getLocalVisibleRect(visibleRect)) return
        if (height - visibleRect.bottom <= visibleRect.height()) appendPage()
    }

    private fun appendPage() {
        val file = file ?: return
        if (loadedPages >= pageCount) return
        val page = runCatching { file.readPage(loadedPages).toSpannable() }.getOrNull() ?: return
        loadedPages++
        // An editable buffer lets each page be appended without laying out the pages before it again.
        if (loadedPages == 1) setText(page, BufferType.EDITABLE) else append(page)
    }
}
