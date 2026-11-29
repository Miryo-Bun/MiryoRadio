package org.miryolove.radio.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.miryolove.radio.importer.MarkdownImporter.Record

class MarkdownImporterTest {
    @Test fun parsesPlainRecordAndStationNameWithDashes() {
        val url = "http://example.com/stream.mp3"
        assertEquals(Record.Station("Radio Example - 2", url), MarkdownImporter.parseLine("[$url] - Radio Example - 2"))
    }

    @Test fun parsesMarkdownAndChoosesDestinationWithoutRewritingIt() {
        val url = "HTTPS://EXAMPLE.com:8443/Audio_(live)?q=%2f&b=a+b#t"
        assertEquals(
            Record.Station("Восток-FM", url),
            MarkdownImporter.parseLine("  [http://example.com/wrong]($url)  -  Восток-FM  "),
        )
    }

    @Test fun allowsAnIpv6HostAndAReadableLinkLabel() {
        val url = "http://[::1]:8000/live.aac"
        assertEquals(Record.Station("IPv6", url), MarkdownImporter.parseLine("[$url] - IPv6"))
        assertEquals(Record.Station("IPv6", url), MarkdownImporter.parseLine("[Audio]($url) - IPv6"))
    }

    @Test fun readsMultipleLinesWithBomBlankLinesAndMixedRecords() {
        val input = "\uFEFF[https://example.com/a] - A\r\n\r\n# Станции\n" +
            "[Link](http://example.com/b) - Б\n[ftp://example.com/c] - C\n"
        val records = input.reader().buffered().use { MarkdownImporter.records(it).toList() }
        assertEquals(
            listOf(
                Record.Station("A", "https://example.com/a"), Record.Skipped,
                Record.Station("Б", "http://example.com/b"), Record.Invalid,
            ),
            records,
        )
    }

    @Test fun rejectsInvalidUrlsAndDoesNotFallBackToMarkdownLabel() {
        val invalid = listOf(
            "https://", "https:///live", "https://example.com:", "https://example.com:65536/a",
            "https://example.com/a b", "https://example.com/%zz", "//example.com/live",
            "https://-example.com", "file:///tmp/f", "ftp://example.com/live",
        )
        invalid.forEach { url ->
            assertFalse(url, MarkdownImporter.isStreamUrl(url))
            assertEquals(Record.Invalid, MarkdownImporter.parseLine("[$url] - Станция"))
        }
        assertEquals(
            Record.Invalid,
            MarkdownImporter.parseLine("[https://example.com/valid](not-a-url) - Станция"),
        )
        assertTrue(MarkdownImporter.isStreamUrl("http://microit.n340.com:9000/live"))
    }

    @Test fun ignoresProseAndBareUrlsAndRejectsEmptyNames() {
        assertNull(MarkdownImporter.parseLine(" \t "))
        assertEquals(Record.Skipped, MarkdownImporter.parseLine("See https://example.com"))
        assertEquals(Record.Skipped, MarkdownImporter.parseLine("https://example.com - Bare URL"))
        assertEquals(Record.Invalid, MarkdownImporter.parseLine("[https://example.com/live] -   "))
        assertEquals(Record.Invalid, MarkdownImporter.parseLine("[site](https://example.com/)"))
    }

    @Test fun imposesNoFixedRecordCount() {
        val input = (1..10_000).joinToString("\n") { "[https://example.com/$it] - Radio $it" }
        val count = input.reader().buffered().use { MarkdownImporter.records(it).count() }
        assertEquals(10_000, count)
    }
}
