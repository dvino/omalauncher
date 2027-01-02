package dev.omalauncher.widgets.market

import dev.omalauncher.widgets.lang.OwlKind
import dev.omalauncher.widgets.lang.urlEncode

object Submit {
    fun slug(name: String): String =
        name
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(39)
            .trimEnd('-')
            .ifEmpty { "widget" }

    fun issueUrl(
        repo: String,
        name: String,
        description: String,
        pasteId: String,
        kind: OwlKind = OwlKind.Widget,
    ): String {
        val body =
            buildString {
                appendLine("Please add my ${kind.word} **$name** to the store.")
                if (description.isNotBlank()) appendLine().appendLine("> $description")
                appendLine()
                appendLine("- file: https://${Paste.HOST}/$pasteId.txt (gone after ${Paste.STORE_DAYS} days)")
                appendLine("- open in Omalauncher: ${Share.pasteLink(pasteId)}")
                appendLine()
                append("Sent from Omalauncher.")
            }
        return "https://github.com/$repo/issues/new?title=${urlEncode("Add ${kind.word}: $name")}&body=${urlEncode(body)}"
    }
}
