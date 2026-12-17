package com.glyphtv.launcher.data

import android.app.ActivityManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

data class SystemTelemetry(
    val ramUsedMb: Long,
    val ramTotalMb: Long,
    val ramFreeMb: Long,
    val storageUsedGb: Double,
    val storageTotalGb: Double,
    val storageFreeGb: Double,
    val wifiConnected: Boolean,
    val wifiBandLabel: String,
    val localIp: String,
    val bluetoothEnabled: Boolean,
    val uptimeLabel: String,
    val androidVersion: String
)

object SystemTools {

    fun getDeviceModelLabel(): String {
        val raw = Build.MODEL?.trim().orEmpty()
        return if (raw.isNotEmpty()) raw.uppercase(Locale.US) else "ANDROID TV"
    }

    fun getTelemetry(context: Context): SystemTelemetry {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mem)
        val totalMb = (mem.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val availMb = mem.availMem / (1024L * 1024L)
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)

        // Internal storage (crucial on Mi Stick 4K 8GB)
        val stat = StatFs(Environment.getDataDirectory().path)
        val blockSize = stat.blockSizeLong
        val totalBytes = stat.blockCountLong * blockSize
        val availBytes = stat.availableBlocksLong * blockSize
        val totalGb = totalBytes / (1024.0 * 1024.0 * 1024.0)
        val freeGb = availBytes / (1024.0 * 1024.0 * 1024.0)
        val usedGb = (totalGb - freeGb).coerceAtLeast(0.0)

        // Network & Wi-Fi band
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNet = cm.activeNetwork
        val caps = if (activeNet != null) cm.getNetworkCapabilities(activeNet) else null
        val wifiConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val ethConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true

        val bandLabel = when {
            ethConnected -> "ETH"
            wifiConnected -> readWifiBand(context)
            else -> "YOK"
        }

        val btEnabled = runCatching {
            val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter: BluetoothAdapter? = bm?.adapter
            adapter?.isEnabled == true
        }.getOrDefault(false)

        val uptimeSec = SystemClock.elapsedRealtime() / 1000L
        val hours = uptimeSec / 3600L
        val mins = (uptimeSec % 3600L) / 60L
        val uptimeStr = "${hours}sa ${mins}dk"

        return SystemTelemetry(
            ramUsedMb = usedMb,
            ramTotalMb = totalMb,
            ramFreeMb = availMb,
            storageUsedGb = usedGb,
            storageTotalGb = totalGb,
            storageFreeGb = freeGb,
            wifiConnected = wifiConnected || ethConnected,
            wifiBandLabel = bandLabel,
            localIp = getLocalIpAddress(),
            bluetoothEnabled = btEnabled,
            uptimeLabel = uptimeStr,
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        )
    }

    @Suppress("DEPRECATION")
    private fun readWifiBand(context: Context): String {
        return runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val freq = wm?.connectionInfo?.frequency ?: 0
            when {
                freq >= 4900 -> "5GHz"
                freq >= 2400 -> "2.4G"
                else -> "WI-FI"
            }
        }.getOrDefault("WI-FI")
    }

    fun getLocalIpAddress(): String {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in intf.inetAddresses.toList()) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val ip = addr.hostAddress
                        if (!ip.isNullOrBlank()) return ip
                    }
                }
            }
            "BAĞLI DEĞİL"
        }.getOrDefault("BAĞLI DEĞİL")
    }

    /**
     * Safely trims background processes and returns estimated freed RAM in MB.
     */
    fun cleanBackgroundRam(context: Context): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val before = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem

        val pm = context.packageManager
        val selfPkg = context.packageName
        runCatching {
            val pkgs = pm.getInstalledApplications(0)
            for (app in pkgs) {
                if (app.packageName != selfPkg) {
                    am.killBackgroundProcesses(app.packageName)
                }
            }
        }
        System.gc()

        val after = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
        return ((after - before) / (1024L * 1024L)).coerceAtLeast(0L)
    }

    fun openAndroidSettings(context: Context, action: String) {
        val primary = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        val fallback = Intent(Settings.ACTION_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { context.startActivity(primary) }
            .onFailure { runCatching { context.startActivity(fallback) } }
    }

    fun formatGb(gb: Double): String = String.format(Locale.US, "%.1f GB", gb)
}

/**
 * Ultra-lightweight Nothing OS tactile click synthesizer (zero audio asset files).
 */
class GlyphSoundEngine {
    private val sampleRate = 22050
    private val moveSamples: ShortArray = synthTick(freqStart = 520.0, freqEnd = 210.0, ms = 22, amp = 0.22)
    private val selectSamples: ShortArray = synthTick(freqStart = 760.0, freqEnd = 420.0, ms = 36, amp = 0.28)
    private val backSamples: ShortArray = synthTick(freqStart = 320.0, freqEnd = 170.0, ms = 36, amp = 0.24)

    fun playMove() = playAsync(moveSamples)
    fun playSelect() = playAsync(selectSamples)
    fun playBack() = playAsync(backSamples)

    private fun synthTick(freqStart: Double, freqEnd: Double, ms: Int, amp: Double): ShortArray {
        val count = (sampleRate * ms) / 1000
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val freq = freqStart + (freqEnd - freqStart) * t
            phase += 2.0 * PI * freq / sampleRate
            val env = exp(-t * 5.2)
            out[i] = (sin(phase) * env * amp * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun playAsync(pcm: ShortArray) {
        Thread {
            runCatching {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(60)
                track.stop()
                track.release()
            }
        }.start()
    }
}
