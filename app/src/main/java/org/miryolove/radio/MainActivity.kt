package org.miryolove.radio

import android.app.Application
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.miryolove.radio.data.RadioDatabase
import org.miryolove.radio.data.RadioRepository
import org.miryolove.radio.data.RadioStation
import org.miryolove.radio.player.RadioPlayerController
import org.miryolove.radio.ui.MiryoTheme
import org.miryolove.radio.ui.RadioScreen
import java.io.IOException
import java.io.InputStreamReader
import java.nio.charset.CodingErrorAction

class MainActivity : ComponentActivity() {
    private val model: RadioViewModel by viewModels()
    private val openMarkdown = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.importMarkdown(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MiryoTheme {
                RadioScreen(model) {
                    // Providers often label Markdown as text/plain or application/octet-stream.
                    openMarkdown.launch(arrayOf("*/*"))
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        model.player.connect()
    }
}

class RadioViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = RadioRepository(RadioDatabase.get(application))
    val stations = repository.stations.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val player = RadioPlayerController(application)

    private val importingState = MutableStateFlow(false)
    val importing = importingState.asStateFlow()
    private val messageState = MutableStateFlow<UiMessage?>(null)
    val message = messageState.asStateFlow()

    fun importMarkdown(uri: Uri) {
        if (importingState.value) return
        importingState.value = true
        viewModelScope.launch {
            try {
                messageState.value = withContext(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    val fileName = resolver.query(
                        uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null,
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    } ?: uri.lastPathSegment.orEmpty()
                    if (!fileName.endsWith(".md", ignoreCase = true)) {
                        return@withContext UiMessage(R.string.invalid_file_extension)
                    }
                    val stream = resolver.openInputStream(uri) ?: throw IOException()
                    val decoder = Charsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                    val result = InputStreamReader(stream, decoder).buffered().use { repository.import(it) }
                    UiMessage(R.string.import_result, listOf(result.added, result.skipped, result.errors))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                messageState.value = UiMessage(R.string.import_failed)
            } finally {
                importingState.value = false
            }
        }
    }

    fun delete(station: RadioStation) {
        viewModelScope.launch {
            // Stop before suspending so a late delete result cannot stop another station.
            player.stopIfSelected(station.id)
            try {
                repository.delete(station)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                messageState.value = UiMessage(R.string.delete_failed)
            }
        }
    }

    fun selectAdjacent(offset: Int) {
        adjacentStation(stations.value, player.state.value.stationId, offset)?.let(player::playStation)
    }

    fun dismissMessage(message: UiMessage) {
        messageState.compareAndSet(message, null)
    }

    override fun onCleared() {
        player.close()
    }
}

class UiMessage(@StringRes val resource: Int, val args: List<Any> = emptyList())

internal fun adjacentStation(
    stations: List<RadioStation>, selectedId: Long?, direction: Int,
): RadioStation? {
    if (stations.isEmpty()) return null
    val selected = stations.indexOfFirst { it.id == selectedId }
    if (selected == -1) return if (direction > 0) stations.first() else stations.last()
    if (stations.size == 1) return null
    return stations[Math.floorMod(selected + direction, stations.size)]
}
