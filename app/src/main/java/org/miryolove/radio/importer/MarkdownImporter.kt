package org.miryolove.radio.importer

import java.io.BufferedReader
import java.net.URI
import java.net.URISyntaxException

object MarkdownImporter {
    sealed interface Record {
        data class Station(val name: String, val streamUrl: String) : Record
        data object Skipped : Record
        data object Invalid : Record
    }

    private val plain = Regex("""^\[(\S+)]\s+-\s+(.+)$""")
    private val markdown = Regex("""^\[(.+?)]\((\S+)\)\s+-\s+(.+)$""")

    fun records(reader: BufferedReader): Sequence<Record> =
        reader.lineSequence().mapIndexedNotNull { index, line ->
            parseLine(if (index == 0) line.removePrefix("\uFEFF") else line)
        }

    fun parseLine(raw: String): Record? {
        val line = raw.trim()
        if (line.isEmpty()) return null

        val match = markdown.matchEntire(line)
        val (url, name) = if (match != null) {
            match.groupValues[2] to match.groupValues[3].trim()
        } else {
            val simple = plain.matchEntire(line)
                ?: return if (line.startsWith('[')) Record.Invalid else Record.Skipped
            simple.groupValues[1] to simple.groupValues[2].trim()
        }

        return if (name.isNotEmpty() && isStreamUrl(url)) Record.Station(name, url)
        else Record.Invalid
    }

    fun isStreamUrl(value: String): Boolean = try {
        val uri = URI(value).parseServerAuthority()
        (uri.scheme.equals("http", ignoreCase = true) ||
            uri.scheme.equals("https", ignoreCase = true)) &&
            uri.host != null && uri.rawAuthority?.endsWith(':') == false &&
            (uri.port == -1 || uri.port in 1..65535)
    } catch (_: URISyntaxException) {
        false
    }
}
