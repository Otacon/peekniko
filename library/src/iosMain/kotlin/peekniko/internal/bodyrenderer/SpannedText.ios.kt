package peekniko.internal.bodyrenderer

import kotlinx.cinterop.BetaInteropApi
import platform.Foundation.NSAttributedString
import platform.Foundation.NSMutableAttributedString
import platform.Foundation.appendAttributedString
import platform.Foundation.create
import platform.UIKit.NSFontAttributeName
import platform.UIKit.NSForegroundColorAttributeName
import platform.UIKit.UIFont

internal actual fun platformSpannedTextBuilderFactory(): SpannedTextBuilderFactory =
    SpannedTextBuilderFactory { IosSpannedTextBuilder() }

/**
 * Builds an [NSAttributedString] carrying only colors and a bold marker font. SwiftUI applies its own
 * (monospaced, Dynamic Type) font and reads the bold trait from these runs.
 */
@OptIn(BetaInteropApi::class)
internal class IosSpannedTextBuilder : SpannedTextBuilder {
    private val builder = NSMutableAttributedString()

    override fun append(text: String, color: Color?, isBold: Boolean) {
        if (text.isEmpty()) return
        val attributes = buildMap<Any?, Any?> {
            color?.let { put(NSForegroundColorAttributeName, it.platformColor) }
            if (isBold) put(NSFontAttributeName, UIFont.boldSystemFontOfSize(BOLD_MARKER_SIZE))
        }
        builder.appendAttributedString(NSAttributedString.create(string = text, attributes = attributes))
    }

    override fun append(other: SpannedText) {
        builder.appendAttributedString(other.attributedString)
    }

    override fun build(): SpannedText = IosSpannedText(NSAttributedString.create(attributedString = builder))
}

private const val BOLD_MARKER_SIZE = 17.0

internal class IosSpannedText(val attributedString: NSAttributedString) : SpannedText

internal val SpannedText.attributedString: NSAttributedString
    get() = (this as IosSpannedText).attributedString
