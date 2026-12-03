package peekniko.internal.bodyrenderer

internal interface BodyFileWriter {
    fun write(name: String, text: SpannedText): PagedBodyFile
    fun delete(prefix: String)
}
