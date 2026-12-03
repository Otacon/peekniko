package peekniko.internal.bodyrenderer

import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight

internal fun SpannedText.toAnnotatedString(): AnnotatedString {
    val styled = this as StyledText
    val runs = styled.runs
    return AnnotatedString.Builder(styled.text).apply {
        for (run in 0 until runs.size) {
            addStyle(
                SpanStyle(
                    color = if (runs.hasColor(run)) ComposeColor(runs.color(run)) else ComposeColor.Unspecified,
                    fontWeight = if (runs.isBold(run)) FontWeight.Bold else null,
                ),
                runs.start(run),
                runs.end(run),
            )
        }
    }.toAnnotatedString()
}
