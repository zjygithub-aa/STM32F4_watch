package com.ovwatch.app.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import kotlin.concurrent.thread
import java.util.UUID

class BleSppClient(
    private val onState: (String) -> Unit,
    private val onLine: (String) -> Unit,
    private val onError: (String) -> Unit
) {
    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private val DEFAULT_NAME_HINTS = listOf("KT6368A", "KT6368", "KT6328", "TD5322A", "SPP")
    }

    @Volatile
    private var running = false

    @Volatile
    private var socket: BluetoothSocket? = null

    @Volatile
    private var readerThread: Thread? = null

    fun isConnected(): Boolean = socket?.isConnected == true

    @SuppressLint("MissingPermission")
    fun connect(customHint: String? = null) {
        disconnect(notify = false)
        thread(name = "ov-spp-connect") {
            try {
                val adapter = BluetoothAdapter.getDefaultAdapter()
                if (adapter == null) {
                    onError("Bluetooth adapter is not available on this phone.")
                    return@thread
                }
                if (!adapter.isEnabled) {
                    onError("Bluetooth is disabled. Enable Bluetooth first.")
                    return@thread
                }

                val bondedDevices = adapter.bondedDevices?.toList().orEmpty()
                if (bondedDevices.isEmpty()) {
                    onError("No paired Bluetooth device found.")
                    return@thread
                }

                val candidateHints = mutableListOf<String>()
                if (!customHint.isNullOrBlank()) {
                    candidateHints += customHint
                }
                candidateHints += DEFAULT_NAME_HINTS

                val target = bondedDevices.firstOrNull { device ->
                    val name = (device.name ?: "").uppercase()
                    candidateHints.any { hint -> name.contains(hint.uppercase()) }
                } ?: bondedDevices.first()

                val targetName = target.name ?: target.address
                onState("Connecting to $targetName ...")
                adapter.cancelDiscovery()

                val btSocket = target.createRfcommSocketToServiceRecord(SPP_UUID)
                btSocket.connect()

                socket = btSocket
                running = true
                onState("Connected: $targetName")
                startReader(btSocket)
            } catch (e: SecurityException) {
                onError("Bluetooth permission denied: ${e.message}")
            } catch (e: Exception) {
                onError("Connect failed: ${e.message}")
                disconnect(notify = false)
            }
        }
    }

    fun sendLine(command: String) {
        val cmd = command.trim()
        if (cmd.isEmpty()) {
            return
        }

        val targetSocket = socket
        if (targetSocket == null || !targetSocket.isConnected) {
            onError("Not connected.")
            return
        }

        thread(name = "ov-spp-send") {
            try {
                val payload = "$cmd\r\n".toByteArray(Charsets.UTF_8)
                targetSocket.outputStream.write(payload)
                targetSocket.outputStream.flush()
            } catch (e: Exception) {
                onError("Send failed: ${e.message}")
                disconnect()
            }
        }
    }

    fun disconnect(notify: Boolean = true) {
        running = false
        try {
            socket?.close()
        } catch (_: Exception) {
        }
        socket = null
        readerThread = null
        if (notify) {
            onState("Disconnected")
        }
    }

    private fun startReader(btSocket: BluetoothSocket) {
        val thread = thread(name = "ov-spp-reader") {
            val buffer = ByteArray(256)
            val builder = StringBuilder()
            try {
                while (running && btSocket.isConnected) {
                    val count = btSocket.inputStream.read(buffer)
                    if (count <= 0) {
                        break
                    }
                    val chunk = String(buffer, 0, count, Charsets.UTF_8)
                    for (ch in chunk) {
                        if (ch == '\n') {
                            val line = builder.toString().trimEnd('\r')
                            builder.clear()
                            if (line.isNotEmpty()) {
                                onLine(line)
                            }
                        } else {
                            builder.append(ch)
                        }
                    }
                }
            } catch (e: Exception) {
                if (running) {
                    onError("Connection closed: ${e.message}")
                }
            } finally {
                disconnect()
            }
        }
        readerThread = thread
    }
}
