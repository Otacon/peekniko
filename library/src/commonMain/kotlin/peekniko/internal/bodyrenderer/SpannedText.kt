package peekniko.internal.bodyrenderer

import kotlin.concurrent.Volatile

internal interface SpannedText

internal interface SpannedTextBuilder {
    fun append(text: String, color: Color? = null, isBold: Boolean = false)
    fun append(other: SpannedText)
    fun build(): SpannedText
}

internal fun interface SpannedTextBuilderFactory {
    fun create(): SpannedTextBuilder
}

internal object SpannedTextDefaults {
    @Volatile
    var factory: SpannedTextBuilderFactory = SpannedTextBuilderFactory { StyledTextBuilder() }
}

internal inline fun spannedText(block: SpannedTextBuilder.() -> Unit = {}): SpannedText =
    SpannedTextDefaults.factory.create().apply(block).build()

/** A text and its styles. Each platform turns it into its own styled text only when displaying it. */
internal class StyledText(val text: String, val runs: StyleRuns) : SpannedText

/**
 * Styled ranges of a text, in order and not overlapping, packed in one array rather than an object per range:
 * a large body has hundreds of thousands of them.
 */
internal class StyleRuns(private val values: IntArray) {
    val size: Int get() = values.size / FIELDS

    fun start(run: Int): Int = values[run * FIELDS]
    fun end(run: Int): Int = values[run * FIELDS + 1]

    /** The color as ARGB, as in [Color.argb]; only meaningful if [hasColor]. */
    fun color(run: Int): Int = values[run * FIELDS + 2]

    /** [HAS_COLOR] and [BOLD], combined. */
    fun flags(run: Int): Int = values[run * FIELDS + 3]

    fun hasColor(run: Int): Boolean = flags(run) and HAS_COLOR != 0
    fun isBold(run: Int): Boolean = flags(run) and BOLD != 0

    companion object {
        /** start, end, color, flags. */
        private const val FIELDS = 4
        const val HAS_COLOR = 1
        const val BOLD = 2
    }

    class Builder {
        private var values = IntArray(64)
        private var length = 0

        fun add(start: Int, end: Int, color: Int, flags: Int) {
            if (length + FIELDS > values.size) values = values.copyOf(maxOf(length + FIELDS, values.size * 2))
            values[length++] = start
            values[length++] = end
            values[length++] = color
            values[length++] = flags
        }

        fun build(): StyleRuns = StyleRuns(values.copyOf(length))
    }
}

internal class StyledTextBuilder : SpannedTextBuilder {
    private val text = StringBuilder()
    private val runs = StyleRuns.Builder()

    override fun append(text: String, color: Color?, isBold: Boolean) {
        if (text.isEmpty()) return
        val start = this.text.length
        this.text.append(text)
        val flags = (if (color != null) StyleRuns.HAS_COLOR else 0) or (if (isBold) StyleRuns.BOLD else 0)
        if (flags != 0) runs.add(start, this.text.length, color?.argb ?: 0, flags)
    }

    override fun append(other: SpannedText) {
        val styled = other as StyledText
        val offset = text.length
        for (run in 0 until styled.runs.size) {
            runs.add(
                styled.runs.start(run) + offset,
                styled.runs.end(run) + offset,
                styled.runs.color(run),
                styled.runs.flags(run),
            )
        }
        text.append(styled.text)
    }

    override fun build(): StyledText = StyledText(text.toString(), runs.build())
}
