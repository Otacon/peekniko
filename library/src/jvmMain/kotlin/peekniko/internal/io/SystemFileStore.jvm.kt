package peekniko.internal.io

import kotlinx.io.RawSource
import kotlinx.io.asSource
import kotlinx.io.files.FileNotFoundException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Paths

internal actual fun Path.replace(target: Path) {
    SystemFileSystem.atomicMove(this, target)
}

// Unlike a FileInputStream, an NIO stream lets Windows delete the file while a body tab still has it open.
internal actual fun Path.openSource(): RawSource = try {
    Files.newInputStream(Paths.get(toString())).asSource()
} catch (e: NoSuchFileException) {
    throw FileNotFoundException(e.message)
}
