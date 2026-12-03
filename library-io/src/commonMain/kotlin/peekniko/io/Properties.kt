package peekniko.io

public class PropertiesWriter {
    private val text = StringBuilder()

    public fun appendString(key: String, value: String?) {
        if (value == null) return
        appendKey(key)
        appendEscaped(value, isKey = false)
        text.append('\n')
    }

    public fun appendInt(key: String, value: Int?) {
        if (value != null) appendKey(key).append(value).append('\n')
    }

    public fun appendLong(key: String, value: Long?) {
        if (value != null) appendKey(key).append(value).append('\n')
    }

    public fun appendBoolean(key: String, value: Boolean?) {
        if (value != null) appendKey(key).append(value).append('\n')
    }

    public fun toByteArray(): ByteArray = text.toString().encodeToByteArray()

    private fun appendKey(key: String): StringBuilder {
        appendEscaped(key, isKey = true)
        return text.append('=')
    }

    private fun appendEscaped(value: String, isKey: Boolean) {
        // The reader drops white space around a value, so spaces at either end of one are escaped to keep them.
        var trailingSpaces = value.length
        while (trailingSpaces > 0 && value[trailingSpaces - 1] == ' ') trailingSpaces--
        var index = 0
        while (index < value.length) {
            when (val char = value[index]) {
                '\\' -> text.append("\\\\")
                '\t' -> text.append("\\t")
                '\n' -> text.append("\\n")
                '\r' -> text.append("\\r")
                '\u000C' -> text.append("\\f")
                ' ' -> text.append(if (isKey || index == 0 || index >= trailingSpaces) "\\ " else " ")
                '=', ':', '#', '!' -> {
                    if (isKey) text.append('\\')
                    text.append(char)
                }
                else -> if (char.isSurrogate()) {
                    // UTF-8 can hold a surrogate only as half of a pair: write a lone one as an escape.
                    if (char.isHighSurrogate() && index + 1 < value.length && value[index + 1].isLowSurrogate()) {
                        text.append(char).append(value[++index])
                    } else {
                        appendUnicodeEscape(char)
                    }
                } else {
                    text.append(char)
                }
            }
            index++
        }
    }

    private fun appendUnicodeEscape(char: Char) {
        val code = char.code
        text.append("\\u")
            .append(HEX_DIGITS[code shr 12 and 0xF])
            .append(HEX_DIGITS[code shr 8 and 0xF])
            .append(HEX_DIGITS[code shr 4 and 0xF])
            .append(HEX_DIGITS[code and 0xF])
    }
}

private const val HEX_DIGITS = "0123456789ABCDEF"

public class PropertiesReader(bytes: ByteArray) {
    private val keys = ArrayList<String>()
    private val values = ArrayList<String>()

    init {
        val text = try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (e: CharacterCodingException) {
            throw IllegalArgumentException("Properties must be UTF-8 text", e)
        }
        text.parse()
    }

    public val size: Int get() = keys.size

    public fun key(index: Int): String = keys[index]

    public fun value(index: Int): String = values[index]

    public fun getString(key: String): String? {
        val index = keys.lastIndexOf(key)
        return if (index < 0) null else values[index]
    }

    public fun getInt(key: String): Int? = getString(key)?.let {
        requireNotNull(it.toIntOrNull()) { "Malformed number for $key" }
    }

    public fun getLong(key: String): Long? = getString(key)?.let {
        requireNotNull(it.toLongOrNull()) { "Malformed number for $key" }
    }

    public fun getBoolean(key: String): Boolean? = getString(key)?.let {
        requireNotNull(it.toBooleanStrictOrNull()) { "Malformed boolean for $key" }
    }

    private fun String.parse() {
        var start = 0
        while (start < length) {
            var end = start
            while (end < length && this[end] != '\n' && this[end] != '\r') end++
            parseLine(start, end)
            start = if (end + 1 < length && this[end] == '\r' && this[end + 1] == '\n') end + 2 else end + 1
        }
    }

    private fun String.parseLine(lineStart: Int, end: Int) {
        val start = skipWhitespace(lineStart, end)
        if (start == end || this[start] == '#' || this[start] == '!') return
        require(!isEscaped(start, end)) { "Line continuations are not supported" }
        var keyEnd = start
        while (keyEnd < end && !isKeyEnd(this[keyEnd])) keyEnd += if (this[keyEnd] == '\\') 2 else 1
        var valueStart = skipWhitespace(keyEnd, end)
        if (valueStart < end && (this[valueStart] == '=' || this[valueStart] == ':')) {
            valueStart = skipWhitespace(valueStart + 1, end)
        }
        var valueEnd = end
        while (valueEnd > valueStart && isWhitespace(this[valueEnd - 1]) && !isEscaped(valueStart, valueEnd - 1)) {
            valueEnd--
        }
        keys.add(unescape(start, keyEnd))
        values.add(unescape(valueStart, valueEnd))
    }

    private fun String.skipWhitespace(start: Int, end: Int): Int {
        var index = start
        while (index < end && isWhitespace(this[index])) index++
        return index
    }

    private fun String.isEscaped(start: Int, index: Int): Boolean {
        var backslashes = 0
        while (index - backslashes > start && this[index - backslashes - 1] == '\\') backslashes++
        return backslashes % 2 == 1
    }

    private fun String.unescape(start: Int, end: Int): String {
        var index = start
        while (index < end && this[index] != '\\') index++
        if (index == end) return substring(start, end)
        val result = StringBuilder(end - start).appendRange(this, start, index)
        while (index < end) {
            val char = this[index++]
            if (char != '\\') {
                result.append(char)
                continue
            }
            when (val escaped = this[index++]) {
                't' -> result.append('\t')
                'n' -> result.append('\n')
                'r' -> result.append('\r')
                'f' -> result.append('\u000C')
                'u' -> {
                    result.append(unicodeEscape(index, end))
                    index += 4
                }
                else -> result.append(escaped)
            }
        }
        return result.toString()
    }

    private fun String.unicodeEscape(start: Int, end: Int): Char {
        require(start + 4 <= end) { "Malformed \\uXXXX escape" }
        var code = 0
        for (index in start until start + 4) {
            val digit = when (val char = this[index]) {
                in '0'..'9' -> char - '0'
                in 'a'..'f' -> char - 'a' + 10
                in 'A'..'F' -> char - 'A' + 10
                else -> throw IllegalArgumentException("Malformed \\uXXXX escape")
            }
            code = code * 16 + digit
        }
        return code.toChar()
    }

    private fun isWhitespace(char: Char): Boolean = char == ' ' || char == '\t' || char == '\u000C'

    private fun isKeyEnd(char: Char): Boolean = char == '=' || char == ':' || isWhitespace(char)
}
