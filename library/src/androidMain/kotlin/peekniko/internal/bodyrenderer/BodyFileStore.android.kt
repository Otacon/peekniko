package peekniko.internal.bodyrenderer

import peekniko.Peekniko
import peekniko.context
import java.io.File

internal actual fun createBodyFileStore(): BodyFileStore =
    DirectoryBodyFileStore(File(Peekniko.context.cacheDir, "peekniko-bodies"))
