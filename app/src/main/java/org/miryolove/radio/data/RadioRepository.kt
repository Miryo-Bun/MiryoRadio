package org.miryolove.radio.data

import androidx.room.withTransaction
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.miryolove.radio.importer.MarkdownImporter
import java.io.BufferedReader

data class ImportReport(val added: Int, val skipped: Int, val errors: Int)

class RadioRepository(private val database: RadioDatabase) {
    private val dao = database.radioDao()
    val stations = dao.observeAll()

    suspend fun delete(station: RadioStation) = dao.delete(station)

    suspend fun import(reader: BufferedReader): ImportReport = database.withTransaction {
        var added = 0
        var skipped = 0
        var errors = 0
        for (batch in MarkdownImporter.records(reader).chunked(256)) {
            currentCoroutineContext().ensureActive()
            val candidates = batch.mapNotNull { record ->
                when (record) {
                    is MarkdownImporter.Record.Station -> RadioStation(
                        name = record.name, streamUrl = record.streamUrl,
                    )
                    MarkdownImporter.Record.Invalid -> { errors++; null }
                    MarkdownImporter.Record.Skipped -> { skipped++; null }
                }
            }
            if (candidates.isNotEmpty()) {
                val inserted = dao.insert(candidates).count { it != -1L }
                added += inserted
                skipped += candidates.size - inserted
            }
        }
        ImportReport(added, skipped, errors)
    }
}
