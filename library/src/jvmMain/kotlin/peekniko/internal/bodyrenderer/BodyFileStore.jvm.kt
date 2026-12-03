package peekniko.internal.bodyrenderer

import java.io.File

internal actual fun createBodyFileStore(): BodyFileStore =
    DirectoryBodyFileStore(File(System.getProperty("java.io.tmpdir"), "peekniko-bodies"))
