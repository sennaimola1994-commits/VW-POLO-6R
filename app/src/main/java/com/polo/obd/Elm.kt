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
        try {
            s.connect()
        } catch (e: Exception) {
            try { s.close() } catch (_: Exception) {}
            throw e
        }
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
        // Выбрасываем «хвост» предыдущего ответа, чтобы он не попал в этот
        while (inp.available() > 0) inp.read()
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

    // После ATS0 пробелов в ответе нет: "410561", а не "41 05 61".
    // Оставляем только «шестнадцатеричные» слова (отсекает SEARCHING..., NO DATA и т.п.)
    // и склеиваем их в одну строку.
    private fun hexPayload(resp: String): String =
        resp.uppercase().split(" ")
            .filter { w -> w.isNotEmpty() && w.all { it in '0'..'9' || it in 'A'..'F' } }
            .joinToString("")

    // Для запроса "01xx" ищет в ответе "41xx" и возвращает первый байт данных (A)
    private fun dataByte(resp: String, pid: String): Int? {
        val h = hexPayload(resp)
        val key = "41$pid"
        var i = 0
        while (i + 6 <= h.length) {
            if (h.substring(i, i + 4) == key) return h.substring(i + 4, i + 6).toIntOrNull(16)
            i += 2
        }
        return null
    }

    fun voltage(): String {
        val r = send("ATRV")
        return if (r.isBlank()) "--" else r
    }

    fun coolant(): String {
        val a = dataByte(send("0105"), "05")
        return if (a != null) "${a - 40} °C" else "--"
    }

    // Температура масла: стандартный PID 015C. На многих дизелях VW не отвечает.
    fun oil(): String {
        val a = dataByte(send("015C"), "5C")
        return if (a != null) "${a - 40} °C" else "нет данных"
    }

    fun close() {
        try { socket?.close() } catch (_: Exception) {}
        socket = null
        input = null
        output = null
    }
}
