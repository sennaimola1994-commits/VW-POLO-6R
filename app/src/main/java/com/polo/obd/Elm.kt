package com.polo.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

class Elm {
    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice) {
        val uuid = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        val s = device.createRfcommSocketToServiceRecord(uuid)
        s.connect()
        socket = s
        input = s.inputStream
        output = s.outputStream
        send("ATZ")
        Thread.sleep(1000)
        send("ATE0")
        send("ATL0")
        send("ATS0")
        send("ATSP0")
    }

    fun send(cmd: String): String {
        val out = output ?: return ""
        val inp = input ?: return ""
        out.write((cmd + "\r").toByteArray())
        out.flush()
        val sb = StringBuilder()
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < 3000) {
            if (inp.available() > 0) {
                val c = inp.read().toChar()
                if (c == '>') break
                sb.append(c)
            } else {
                Thread.sleep(20)
            }
        }
        return sb.toString().replace("\r", " ").replace("\n", " ").trim()
    }

    private fun bytes(resp: String): List<Int> =
        resp.split(" ").filter { it.length == 2 }
            .mapNotNull { it.toIntOrNull(16) }

    fun voltage(): String {
        val r = send("ATRV")
        return if (r.isBlank()) "--" else r
    }

    fun coolant(): String {
        val b = bytes(send("0105"))
        val i = b.indexOf(0x41)
        return if (i >= 0 && b.size > i + 2) "${b[i + 2] - 40} °C" else "--"
    }

    // Температура масла: стандартный PID 015C. На многих дизелях VW не отвечает.
    fun oil(): String {
        val b = bytes(send("015C"))
        val i = b.indexOf(0x41)
        return if (i >= 0 && b.size > i + 2) "${b[i + 2] - 40} °C" else "нет данных"
    }

    fun close() {
        try { socket?.close() } catch (_: Exception) {}
    }
}
