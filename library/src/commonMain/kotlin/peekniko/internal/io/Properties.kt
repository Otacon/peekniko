package peekniko.internal.io

internal class PropertiesWriter {
    private val text = StringBuilder()

    fun appendString(key: String, value: String?) {
        value?.let {
            appendKey(key)
            appendEscaped(it, isKey = false)
            text.append('\n')
        }
    }

    fun appendInt(key: String, value: Int?) {
        value?.let { appendKey(key).append(it).append('\n') }
    }

    fun appendLong(key: String, value: Long?) {
        value?.let { appendKey(key).append(it).append('\n') }
    }

    fun appendBoolean(key: String, value: Boolean?) {
        value?.let { appendKey(key).append(it).append('\n') }
    }

    override fun toString(): String = text.toString()

    private fun appendKey(key: String): StringBuilder {
        appendEscaped(key, isKey = true)
        return text.append('=')
    }

    private fun appendEscaped(value: String, isKey: Boolean) {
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

internal class PropertiesReader(bytes: ByteArray) {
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

    val size: Int get() = keys.size

    fun key(index: Int): String = keys[index]

    fun value(index: Int): String = values[index]

    fun getString(key: String): String? {
        val index = keys.lastIndexOf(key)
        return if (index < 0) null else values[index]
    }

    fun getInt(key: String): Int? = getString(key)?.let {
        requireNotNull(it.toIntOrNull()) { "Malformed number for $key" }
    }

    fun getLong(key: String): Long? = getString(key)?.let {
        requireNotNull(it.toLongOrNull()) { "Malformed number for $key" }
    }

    fun getBoolean(key: String): Boolean? = getString(key)?.let {
        requireNotNull(it.toBooleanStrictOrNull()) { "Malformed boolean for $key" }
    }

    private fun String.parse() = lineSequence().forEach(::parseLine)

    private fun parseLine(line: String) {
        val content = line.trimStart(' ', '\t', '\u000C')
        if (content.isEmpty() || content[0] == '#' || content[0] == '!') return
        val match = requireNotNull(LINE.matchEntire(content)) { "Line continuations are not supported" }
        val (key, value) = match.destructured
        keys.add(key.unescape())
        values.add(value.unescape())
    }

    private fun String.unescape(): String {
        val end = length
        var index = indexOf('\\')
        if (index < 0) return this
        val result = StringBuilder(end).appendRange(this, 0, index)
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
}

private val LINE = Regex("""((?:\\.|[^\\ \t\f=:])*)[ \t\f]*[=:]?[ \t\f]*((?:\\.|[^\\])*?)[ \t\f]*""")
