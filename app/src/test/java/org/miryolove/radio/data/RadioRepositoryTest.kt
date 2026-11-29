package org.miryolove.radio.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import java.io.BufferedReader
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class RadioRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun savesRoomDatabaseAndDeduplicatesByExactUrlAcrossImports() = runBlocking {
        val databaseName = "stations-test.db"
        context.deleteDatabase(databaseName)
        fun open() = Room.databaseBuilder(context, RadioDatabase::class.java, databaseName).build()
        try {
            open().useDatabase { database ->
                val repository = RadioRepository(database)
                val input = """
                    # Список
                    [http://example.com/stream] - Первая
                    [другая](http://example.com/stream) - Дубликат
                    [https://example.com/stream] - Вторая
                    [invalid] - Ошибка
                """.trimIndent()
                assertEquals(ImportReport(2, 2, 1), input.reader().buffered().use { repository.import(it) })
                assertEquals(ImportReport(0, 4, 1), input.reader().buffered().use { repository.import(it) })
            }
            open().useDatabase { database ->
                val repository = RadioRepository(database)
                val stored = repository.stations.first()
                assertEquals(listOf("Первая", "Вторая"), stored.map { it.name })
                assertEquals(listOf("http://example.com/stream", "https://example.com/stream"), stored.map { it.streamUrl })
                repository.delete(stored.first())
                assertEquals(listOf("Вторая"), repository.stations.first().map { it.name })
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test fun rollsBackEarlierBatchesOnReadFailure() = runBlocking {
        Room.inMemoryDatabaseBuilder(context, RadioDatabase::class.java).build().useDatabase { database ->
            val repository = RadioRepository(database)
            val reader = object : BufferedReader("".reader()) {
                private var line = 0
                override fun readLine(): String {
                    if (line == 300) throw IOException("Test provider disconnected")
                    line++
                    return "[https://example.com/$line] - Radio $line"
                }
            }
            try {
                reader.use { repository.import(it) }
                fail("Expected IOException")
            } catch (_: IOException) {
                assertEquals(emptyList<RadioStation>(), repository.stations.first())
            }
        }
    }

    private inline fun <T> RadioDatabase.useDatabase(block: (RadioDatabase) -> T): T =
        try { block(this) } finally { close() }
}
