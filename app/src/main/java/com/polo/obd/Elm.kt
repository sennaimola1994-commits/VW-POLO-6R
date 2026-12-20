package com.polo.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

class Elm {
    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    private val sppUuid = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    @SuppressLint("MissingPermission")
    @Synchronized
    fun connect(device: BluetoothDevice) {
        close()
        var connectedSocket: BluetoothSocket? = null
        var firstError: Exception? = null
        try {
            val secure = device.createRfcommSocketToServiceRecord(sppUuid)
            try {
                secure.connect()
                connectedSocket = secure
            } catch (e: Exception) {
                firstError = e
                runCatching { secure.close() }
            }
        } catch (e: Exception) {
            firstError = e
        }

        if (connectedSocket == null) {
            try {
                val insecure = device.createInsecureRfcommSocketToServiceRecord(sppUuid)
                insecure.connect()
                connectedSocket = insecure
            } catch (e: Exception) {
                throw IOException(
                    "Не удалось открыть Bluetooth SPP (защищённый и обычный режим). " +
                        "Проверь, что V-LINK не занят Car Scanner. " +
                        "Причина: " + (e.message ?: firstError?.message ?: "Bluetooth error"),
                    e
                )
            }
        }

        val s = connectedSocket ?: throw IOException("Bluetooth-соединение не создано")
        socket = s
        input = s.inputStream
        output = s.outputStream

        send("ATZ", 5000)
        send("ATE0")
        send("ATL0")
        send("ATS0")
        send("ATH0")
        send("ATAT1")
        send("ATST64")
        send("ATSP0")
        send("0100", 4000)
    }

    @Synchronized
    fun send(cmd: String, timeoutMs: Long = 4000): String {
        val out = output ?: return ""
        val inp = input ?: return ""
        out.write((cmd.trim() + "\r").toByteArray(Charsets.US_ASCII))
        out.flush()
        val sb = StringBuilder()
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            if (inp.available() > 0) {
                val next = inp.read()
                if (next < 0) break
                val ch = next.toChar()
                if (ch == '>') break
                if (ch != '\r' && ch != '\n') sb.append(ch)
            } else {
                Thread.sleep(15)
            }
        }
        return sb.toString().trim()
    }

    private fun dataByte(resp: String, pid: String): Int? {
        val compact = resp.uppercase().replace(Regex("[^0-9A-F]"), "")
        val key = "41$pid"
        val index = compact.indexOf(key)
        if (index < 0 || index + 6 > compact.length) return null
        return compact.substring(index + 4, index + 6).toIntOrNull(16)
    }

    fun voltageV(): Double? =
        Regex("""\d+(\.\d+)?""").find(send("ATRV"))?.value?.toDoubleOrNull()

    fun coolantC(): Int? = dataByte(send("0105"), "05")?.let { it - 40 }

    fun oilC(): Int? = dataByte(send("015C"), "5C")?.let { it - 40 }

    fun close() {
        runCatching { socket?.close() }
        socket = null
        input = null
        output = null
    }
}
