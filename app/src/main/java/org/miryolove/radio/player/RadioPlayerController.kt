package org.miryolove.radio.player

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.miryolove.radio.data.RadioStation

enum class PlaybackStatus { EMPTY, PREPARING, PLAYING, PAUSED, FAILED, ENDED }

data class PlaybackUiState(
    val connected: Boolean = false,
    val connectionError: Boolean = false,
    val stationId: Long? = null,
    val stationName: String? = null,
    val status: PlaybackStatus = PlaybackStatus.EMPTY,
    val playRequested: Boolean = false,
)

/** All operations are called on the main thread, like MediaController itself. */
class RadioPlayerController(context: Context) : AutoCloseable {
    private val appContext = context.applicationContext
    private val stateFlow = MutableStateFlow(PlaybackUiState())
    val state = stateFlow.asStateFlow()
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var closed = false

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)
    }

    fun connect() {
        if (closed || future != null) return
        stateFlow.value = PlaybackUiState()
        val token = SessionToken(appContext, ComponentName(appContext, RadioPlayerService::class.java))
        val pending = MediaController.Builder(appContext, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    if (this@RadioPlayerController.controller !== controller) return
                    controller.removeListener(listener)
                    this@RadioPlayerController.controller = null
                    future = null
                    stateFlow.value = PlaybackUiState(connectionError = !closed)
                }
            })
            .buildAsync()
        future = pending
        pending.addListener({
            if (future === pending && !closed) {
                try {
                    val connected = pending.get()
                    controller = connected
                    connected.addListener(listener)
                    publish(connected)
                } catch (_: Exception) {
                    future = null
                    stateFlow.value = PlaybackUiState(connectionError = true)
                }
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    fun playStation(station: RadioStation) {
        val player = controller ?: return
        if (player.currentMediaItem?.mediaId == station.id.toString()) {
            resume(player)
            return
        }
        val uri = station.streamUrl.toUri()
        player.setMediaItem(
            MediaItem.Builder()
                .setMediaId(station.id.toString())
                .setUri(uri)
                .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(station.name)
                        .setDisplayTitle(station.name)
                        .setIsPlayable(true)
                        .build(),
                )
                .build(),
        )
        player.prepare()
        player.play()
    }

    fun toggle() {
        val player = controller ?: return
        if (player.currentMediaItem == null) return
        val status = stateFlow.value.status
        if (player.playWhenReady && status != PlaybackStatus.FAILED && status != PlaybackStatus.ENDED) {
            player.pause()
        } else {
            resume(player)
        }
    }

    fun stop() {
        controller?.sendCustomCommand(stopRadioCommand, Bundle.EMPTY)
    }

    fun stopIfSelected(id: Long) {
        if (controller?.currentMediaItem?.mediaId == id.toString()) stop()
    }

    private fun resume(player: Player) {
        val item = player.currentMediaItem ?: return
        if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
            player.setMediaItem(item)
            player.prepare()
        }
        player.play()
    }

    private fun publish(player: Player) {
        val item = player.currentMediaItem
        val status = when {
            item == null -> PlaybackStatus.EMPTY
            player.playerError != null -> PlaybackStatus.FAILED
            player.playbackState == Player.STATE_ENDED -> PlaybackStatus.ENDED
            player.isPlaying -> PlaybackStatus.PLAYING
            player.playWhenReady && player.playbackState == Player.STATE_BUFFERING ->
                PlaybackStatus.PREPARING
            else -> PlaybackStatus.PAUSED
        }
        stateFlow.value = PlaybackUiState(
            connected = true,
            stationId = item?.mediaId?.toLongOrNull(),
            stationName = item?.mediaMetadata?.title?.toString(),
            status = status,
            playRequested = player.playWhenReady,
        )
    }

    override fun close() {
        if (closed) return
        closed = true
        controller?.removeListener(listener)
        controller = null
        future?.let(MediaController::releaseFuture)
        future = null
    }
}
