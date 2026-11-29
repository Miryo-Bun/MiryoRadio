package org.miryolove.radio.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.miryolove.radio.R
import org.miryolove.radio.player.PlaybackStatus
import org.miryolove.radio.player.PlaybackUiState

internal data class PlayAction(@DrawableRes val icon: Int, @StringRes val label: Int)

internal fun PlaybackUiState.toggleAction(): PlayAction = when {
    status == PlaybackStatus.FAILED || status == PlaybackStatus.ENDED ->
        PlayAction(R.drawable.ic_retry, R.string.retry)
    playRequested -> PlayAction(R.drawable.ic_pause, R.string.pause)
    else -> PlayAction(R.drawable.ic_play, R.string.play)
}

@Composable
fun PlayerControls(
    playback: PlaybackUiState,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggle: () -> Unit,
    onStop: () -> Unit,
    onConnect: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val hasStation = playback.stationId != null
    val statusLabel = when (playback.status) {
        PlaybackStatus.PREPARING -> R.string.buffering
        PlaybackStatus.PLAYING -> R.string.playing
        PlaybackStatus.PAUSED -> R.string.paused
        PlaybackStatus.FAILED -> R.string.stream_error
        PlaybackStatus.ENDED -> R.string.stream_ended
        PlaybackStatus.EMPTY -> null
    }
    Surface(color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            ),
        ) {
            HorizontalDivider(color = colors.outlineVariant)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        stringResource(R.string.now_playing),
                        color = colors.primary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        playback.stationName ?: stringResource(R.string.no_station_selected),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    if (statusLabel != null) {
                        Row(
                            modifier = Modifier.padding(top = 2.dp).semantics {
                                liveRegion = LiveRegionMode.Polite
                            },
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (playback.status == PlaybackStatus.PREPARING) {
                                CircularProgressIndicator(Modifier.size(13.dp), strokeWidth = 2.dp)
                            }
                            Text(
                                stringResource(statusLabel),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (playback.status == PlaybackStatus.FAILED) colors.error
                                else colors.onSurfaceVariant,
                            )
                        }
                    }
                    if (playback.connectionError) {
                        TextButton(onClick = onConnect) { Text(stringResource(R.string.player_retry)) }
                    } else {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PlayerButton(R.drawable.ic_previous, R.string.previous, playback.connected && canGoPrevious, onPrevious)
                            PlayerButton(R.drawable.ic_stop, R.string.stop, playback.connected && hasStation, onStop)
                            val action = playback.toggleAction()
                            FilledIconButton(
                                onClick = onToggle, enabled = playback.connected && hasStation,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(painterResource(action.icon), stringResource(action.label))
                            }
                            PlayerButton(R.drawable.ic_next, R.string.next, playback.connected && canGoNext, onNext)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerButton(@DrawableRes icon: Int, @StringRes name: Int, enabled: Boolean, action: () -> Unit) {
    IconButton(onClick = action, enabled = enabled) {
        Icon(painterResource(icon), stringResource(name))
    }
}
