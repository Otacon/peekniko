package peekniko.internal.bodyrenderer

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

internal class DirectoryBodyFileStore(private val directory: File) : BodyFileStore {
    override fun write(name: String, bytes: ByteArray) {
        directory.mkdirs()
        val temporary = File.createTempFile(name, null, directory)
        try {
            temporary.writeBytes(bytes)
            if (!temporary.renameTo(File(directory, name))) throw IOException("Cannot write $name")
        } finally {
            temporary.delete()
        }
    }

    override fun read(name: String, position: Int, count: Int): ByteArray =
        RandomAccessFile(File(directory, name), "r").use { file ->
            file.seek(position.toLong())
            ByteArray(count).also(file::readFully)
        }

    override fun size(name: String): Int = File(directory, name).length().toInt()

    override fun delete(prefix: String) {
        directory.listFiles { _, name -> name.startsWith(prefix) }?.forEach(File::delete)
    }
}
