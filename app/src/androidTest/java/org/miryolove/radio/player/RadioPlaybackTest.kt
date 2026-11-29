package org.miryolove.radio.player

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.miryolove.radio.MainActivity
import org.miryolove.radio.R
import org.miryolove.radio.data.RadioStation
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class RadioPlaybackTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val notifications = requireNotNull(context.getSystemService(NotificationManager::class.java))

    @Test fun playsPausesSwitchesAndStopsWithMediaNotification() {
        WaveServer().use { server ->
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val controller = RadioPlayerController(context)
                try {
                    onMain { controller.connect() }
                    await("session connection") { controller.state.value.connected }
                    val first = RadioStation(1, "Тест 1", server.url("one.wav"))
                    val second = RadioStation(2, "Тест 2", server.url("two.wav"))
                    val missing = RadioStation(3, "Недоступная станция", server.url("missing"))

                    onMain { controller.playStation(first) }
                    await("first stream: ${first.name}") {
                        controller.state.value.status == PlaybackStatus.PLAYING &&
                            controller.state.value.stationId == first.id
                    }
                    await("active media notification") { mediaNotificationExists() }

                    onMain { controller.toggle() }
                    await("pause") { controller.state.value.status == PlaybackStatus.PAUSED }
                    onMain { controller.toggle() }
                    await("resume") { controller.state.value.status == PlaybackStatus.PLAYING }

                    onMain { controller.playStation(second) }
                    await("switch to second stream") {
                        controller.state.value.stationId == second.id &&
                            controller.state.value.status == PlaybackStatus.PLAYING
                    }

                    onMain { controller.playStation(missing) }
                    await("report missing stream") { controller.state.value.status == PlaybackStatus.FAILED }
                    val beforeRetry = server.missingRequests
                    onMain { controller.toggle() }
                    await("reconnect on user request") {
                        server.missingRequests > beforeRetry && controller.state.value.status == PlaybackStatus.FAILED
                    }
                    onMain { controller.playStation(second) }
                    await("recover by switching stations") {
                        controller.state.value.stationId == second.id &&
                            controller.state.value.status == PlaybackStatus.PLAYING
                    }

                    scenario.onActivity { assertTrue(it.moveTaskToBack(true)) }
                    shell("input keyevent KEYCODE_SLEEP")
                    val power = requireNotNull(context.getSystemService(PowerManager::class.java))
                    await("screen off") { !power.isInteractive }
                    val until = SystemClock.elapsedRealtime() + 1_500
                    while (SystemClock.elapsedRealtime() < until) {
                        assertTrue(controller.state.value.status == PlaybackStatus.PLAYING)
                        assertTrue(mediaNotificationExists())
                        SystemClock.sleep(100)
                    }

                    shell("cmd media_session dispatch pause")
                    await("pause via system MediaSession") { controller.state.value.status == PlaybackStatus.PAUSED }
                    shell("cmd media_session dispatch play")
                    await("play via system MediaSession") { controller.state.value.status == PlaybackStatus.PLAYING }

                    val stopAction = mediaNotification()?.actions?.firstOrNull {
                        it.title.toString() == context.getString(R.string.stop)
                    }
                    if (stopAction != null) stopAction.actionIntent.send() else onMain { controller.stop() }
                    await("full stop") { controller.state.value.status == PlaybackStatus.EMPTY }
                    await("notification removed after stop") { !mediaNotificationExists() }
                } finally {
                    shell("input keyevent KEYCODE_WAKEUP")
                    shell("wm dismiss-keyguard")
                    onMain { controller.close() }
                }
            }
        }
    }

    private fun mediaNotificationExists(): Boolean =
        mediaNotification() != null

    private fun mediaNotification(): Notification? = notifications.activeNotifications
        .firstOrNull { it.notification.channelId == "radio_playback" }?.notification

    private fun onMain(block: () -> Unit) {
        instrumentation.runOnMainSync(block)
    }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand(command),
        ).use { it.readBytes() }
    }

    private fun await(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 45_000
        do {
            if (condition()) return
            SystemClock.sleep(100)
        } while (SystemClock.elapsedRealtime() < deadline)
        fail("Timed out waiting for $description")
    }
}

/** A deterministic, in-process HTTP source. No public radio station is required. */
private class WaveServer : AutoCloseable {
    private val listener = ServerSocket(0, 4, java.net.InetAddress.getByName("127.0.0.1"))
    private val wav = makeWave()
    @Volatile var missingRequests = 0
        private set

    private val worker = thread(name = "test-radio-http", isDaemon = true) {
        while (!listener.isClosed) {
            runCatching {
                listener.accept().use { socket ->
                    socket.soTimeout = 3_000
                    val request = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
                    val path = request.readLine()?.split(' ')?.getOrNull(1)
                    while (!request.readLine().isNullOrEmpty()) Unit
                    val output = socket.getOutputStream()
                    if (path == "/one.wav" || path == "/two.wav") {
                        output.write(
                            ("HTTP/1.1 200 OK\r\nContent-Type: audio/wav\r\n" +
                                "Content-Length: ${wav.size}\r\nConnection: close\r\n\r\n")
                                .toByteArray(Charsets.US_ASCII),
                        )
                        output.write(wav)
                    } else {
                        missingRequests++
                        output.write(
                            "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                                .toByteArray(Charsets.US_ASCII),
                        )
                    }
                }
            }
        }
    }

    fun url(path: String): String = "http://127.0.0.1:${listener.localPort}/$path"

    override fun close() {
        listener.close()
        worker.join(4_000)
    }

    private fun makeWave(): ByteArray {
        val sampleRate = 16_000
        val sampleCount = sampleRate * 90
        val dataSize = sampleCount * 2
        return ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII)); putInt(dataSize + 36)
            put("WAVEfmt ".toByteArray(Charsets.US_ASCII)); putInt(16)
            putShort(1); putShort(1); putInt(sampleRate); putInt(sampleRate * 2)
            putShort(2); putShort(16)
            put("data".toByteArray(Charsets.US_ASCII)); putInt(dataSize)
            // Quiet square wave for an actual PCM track.
            repeat(sampleCount) { putShort(if (it % 80 < 40) 400 else -400) }
        }.array()
    }
}
