package peekniko

import peekniko.ui.details.SourceBodyViewModel

internal fun Peekniko.createSourceBodyViewModel(transactionId: String, isRequest: Boolean): SourceBodyViewModel =
    SourceBodyViewModel(
        source = networkRepository,
        transactionId = transactionId,
        isRequest = isRequest,
    )
