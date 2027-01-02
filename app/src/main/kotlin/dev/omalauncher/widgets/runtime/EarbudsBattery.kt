package dev.omalauncher.widgets.runtime

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.Build
import dev.omalauncher.system.hasPermission
import dev.omalauncher.widgets.lang.Null
import dev.omalauncher.widgets.lang.Num
import dev.omalauncher.widgets.lang.Obj
import dev.omalauncher.widgets.lang.Str
import dev.omalauncher.widgets.lang.Value
import dev.omalauncher.widgets.lang.bool
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class EarbudsBattery(
    private val context: Context,
) {
    private val adapter: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter

    private val granted: Boolean
        get() = Build.VERSION.SDK_INT < 31 || context.hasPermission(Manifest.permission.BLUETOOTH_CONNECT)

    @Volatile private var lastReading = EarbudReading()
    @Volatile private var lastUpdated = 0L

    suspend fun value(): Value = withContext(Dispatchers.IO) { read() }

    private suspend fun read(): Value {
        if (!granted) return snapshot(false, false, null, EarbudReading(), 0L)
        val bt = adapter ?: return snapshot(true, false, null, EarbudReading(), 0L)
        val device = findDevice(bt)
        if (device == null) return snapshot(true, false, null, EarbudReading(), lastUpdated)
        val name = safeName(device)
        if (isConnected(device) == false) return snapshot(true, false, name, EarbudReading(), lastUpdated)
        val read = poll(device)
        if (read != null && (read.left != null || read.right != null || read.case != null)) {
            val merged = EarbudReading(
                left = read.left ?: lastReading.left,
                right = read.right ?: lastReading.right,
                case = read.case ?: lastReading.case,
            )
            lastReading = merged
            lastUpdated = System.currentTimeMillis() / 1000
            return snapshot(true, true, name, merged, lastUpdated)
        }
        return snapshot(true, true, name, lastReading, lastUpdated)
    }

    private suspend fun poll(device: BluetoothDevice): EarbudReading? {
        val sdpUuids = try { device.uuids?.map { it.toString() }.orEmpty() } catch (_: SecurityException) { emptyList() }
        val vendor = sdpUuids.firstOrNull { it.startsWith(VENDOR_PREFIX, ignoreCase = true) } ?: VENDOR_UUID
        val sockets = listOf(
            { device.createRfcommSocketToServiceRecord(UUID.fromString(vendor)) },
            { device.createInsecureRfcommSocketToServiceRecord(UUID.fromString(vendor)) },
            { device.createRfcommSocketToServiceRecord(UUID.fromString(SPP_UUID)) },
        )
        for (make in sockets) {
            val socket = connectOne(make) ?: continue
            try {
                return readSession(socket)
            } catch (_: IOException) {
            } finally {
                closeQuietly(socket)
            }
        }
        return null
    }

    private suspend fun connectOne(make: () -> BluetoothSocket): BluetoothSocket? {
        val socket = try { make() } catch (_: Exception) { return null }
        val ok = withTimeoutOrNull(CONNECT_TIMEOUT_MS) {
            try {
                withContext(Dispatchers.IO) { socket.connect() }
                true
            } catch (_: IOException) {
                false
            } catch (_: SecurityException) {
                false
            }
        } ?: false
        if (!ok) closeQuietly(socket)
        return if (ok) socket else null
    }

    private suspend fun readSession(socket: BluetoothSocket): EarbudReading {
        delay(INITIAL_DELAY_MS)
        val input = socket.inputStream
        val output = socket.outputStream
        output.write(SoundcoreBatteryCodec.STATE_REQUEST)
        output.flush()
        var lastRequestAt = System.currentTimeMillis()
        var resent = false
        var gotState = false
        var reading = EarbudReading()
        val parser = SoundcoreBatteryCodec.Parser()
        val deadline = System.currentTimeMillis() + SESSION_MS
        while (System.currentTimeMillis() < deadline) {
            val avail = try { input.available() } catch (_: IOException) { break }
            if (avail > 0) {
                val buf = ByteArray(minOf(avail, 4096))
                val n = try { input.read(buf) } catch (_: IOException) { break }
                if (n > 0) {
                    for ((command, body) in parser.feed(buf.copyOf(n))) {
                        when (command) {
                            SoundcoreBatteryCodec.COMMAND_STATE -> {
                                reading = SoundcoreBatteryCodec.decodeState(reading, body)
                                gotState = true
                            }
                            SoundcoreBatteryCodec.COMMAND_BATTERY -> reading = SoundcoreBatteryCodec.decodeBatteryNotice(reading, body)
                        }
                    }
                }
            }
            if (gotState && reading.left != null && reading.right != null && reading.case != null) break
            val now = System.currentTimeMillis()
            if (!resent && now - lastRequestAt >= RESEND_MS) {
                try {
                    output.write(SoundcoreBatteryCodec.STATE_REQUEST)
                    output.flush()
                    lastRequestAt = now
                    resent = true
                } catch (_: IOException) {
                    break
                }
            }
            delay(25)
        }
        return reading
    }

    private fun findDevice(bt: BluetoothAdapter): BluetoothDevice? {
        val bonded = try { bt.bondedDevices.orEmpty() } catch (_: SecurityException) { emptySet() }
        val matches = bonded.filter { isSupported(it) }
        return matches.firstOrNull { isConnected(it) == true } ?: matches.firstOrNull()
    }

    private fun isSupported(device: BluetoothDevice): Boolean {
        val uuids = try { device.uuids?.map { it.toString() } } catch (_: SecurityException) { null }
        if (uuids?.any { it.equals(VENDOR_UUID, ignoreCase = true) } == true) return true
        val name = safeName(device)
        return NAME.equals(name, ignoreCase = true) || (name?.contains("Liberty 5 Pro", ignoreCase = true) == true && uuids.orEmpty().any { it.startsWith(VENDOR_PREFIX, ignoreCase = true) })
    }

    private fun safeName(device: BluetoothDevice): String? = try { device.name } catch (_: SecurityException) { null }

    private fun isConnected(device: BluetoothDevice): Boolean? =
        runCatching { connectedMethod?.invoke(device) as? Boolean }.getOrNull()

    private fun closeQuietly(socket: BluetoothSocket) {
        try { socket.close() } catch (_: Exception) {}
    }

    private fun snapshot(
        granted: Boolean,
        connected: Boolean,
        name: String?,
        reading: EarbudReading,
        updated: Long,
    ): Value =
        Obj(
            mapOf(
                "granted" to bool(granted),
                "connected" to bool(connected),
                "name" to (name?.let { Str(it) } ?: Null),
                "left" to batteryValue(reading.left),
                "right" to batteryValue(reading.right),
                "case" to batteryValue(reading.case),
                "updated" to (if (updated > 0) Num(updated.toDouble()) else Null),
            ),
        )

    private fun batteryValue(b: BudBattery?): Value =
        b?.let { Obj(mapOf("level" to Num(it.level.toDouble()), "charging" to bool(it.charging))) } ?: Null

    companion object {
        const val NAME = "soundcore Liberty 5 Pro"
        const val VENDOR_PREFIX = "0cf12d31-fac3-4553-bd80-d6832e7b"
        const val VENDOR_UUID = "0cf12d31-fac3-4553-bd80-d6832e7b3956"
        const val SPP_UUID = "00001101-0000-1000-8000-00805F9B34FB"
        const val CONNECT_TIMEOUT_MS = 3500L
        const val INITIAL_DELAY_MS = 150L
        const val SESSION_MS = 2500L
        const val RESEND_MS = 1200L

        private val connectedMethod by lazy { runCatching { BluetoothDevice::class.java.getMethod("isConnected") }.getOrNull() }
    }
}
