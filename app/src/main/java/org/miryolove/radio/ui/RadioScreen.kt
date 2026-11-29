package org.miryolove.radio.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.miryolove.radio.R
import org.miryolove.radio.RadioViewModel
import org.miryolove.radio.adjacentStation

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadioScreen(model: RadioViewModel, onImport: () -> Unit) {
    val stations by model.stations.collectAsStateWithLifecycle()
    val playback by model.player.state.collectAsStateWithLifecycle()
    val importing by model.importing.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var deleteId by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(
                context.getString(it.resource, *it.args.toTypedArray()),
                duration = SnackbarDuration.Long,
            )
            model.dismissMessage(it)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_radio), null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp),
                    )
                    Text(stringResource(R.string.app_name), fontWeight = FontWeight.SemiBold)
                }
            })
        },
        bottomBar = {
            PlayerControls(
                playback = playback,
                canGoPrevious = adjacentStation(stations, playback.stationId, -1) != null,
                canGoNext = adjacentStation(stations, playback.stationId, 1) != null,
                onPrevious = { model.selectAdjacent(-1) },
                onNext = { model.selectAdjacent(1) },
                onToggle = model.player::toggle,
                onStop = model.player::stop,
                onConnect = model.player::connect,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (stations.isNotEmpty()) {
                    item("import") { ImportButton(importing, onImport, Modifier.padding(bottom = 8.dp)) }
                }
                item("heading") {
                    Text(
                        stringResource(R.string.stations),
                        modifier = Modifier.semantics { heading() }.padding(vertical = 4.dp),
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    )
                }
                if (stations.isEmpty()) {
                    item("empty") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    stringResource(R.string.empty_description),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                ImportButton(importing, onImport, Modifier.padding(top = 8.dp))
                            }
                        }
                    }
                }
                items(stations, key = { it.id }) { station ->
                    StationItem(
                        station = station,
                        active = playback.stationId == station.id,
                        playback = playback,
                        onPlay = { model.player.playStation(station) },
                        onToggle = model.player::toggle,
                        onDelete = { deleteId = station.id },
                    )
                }
            }
        }
    }

    stations.firstOrNull { it.id == deleteId }?.let { station ->
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_station_prompt, station.name)) },
            confirmButton = {
                TextButton(onClick = { deleteId = null; model.delete(station) }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteId = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun ImportButton(importing: Boolean, onImport: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalButton(
        onClick = onImport, enabled = !importing, modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(12.dp),
    ) {
        if (importing) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            Icon(painterResource(R.drawable.ic_add), null, modifier = Modifier.size(20.dp))
        }
        Text(
            stringResource(if (importing) R.string.importing else R.string.import_md),
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}
