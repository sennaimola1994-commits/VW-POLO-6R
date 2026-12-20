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
        send("ATH0")
        send("ATAT1")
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

    // ELM может вернуть "41 05 61", "410561" или добавить SEARCHING/CAN-заголовок.
    // Ищем ответный маркер 41+PID, не отбрасывая полезные байты из смешанной строки.
    private fun dataByte(resp: String, pid: String): Int? {
        val compact = resp.uppercase().replace(Regex("[^0-9A-F]"), "")
        val key = "41$pid"
        val index = compact.indexOf(key)
        if (index < 0 || index + 6 > compact.length) return null
        return compact.substring(index + 4, index + 6).toIntOrNull(16)
    }

    // Напряжение, В (ATRV отвечает строкой вида "12.6V")
    fun voltageV(): Double? =
        Regex("""\d+(\.\d+)?""").find(send("ATRV"))?.value?.toDoubleOrNull()

    // Охлаждающая жидкость: PID 0105, значение A - 40
    fun coolantC(): Int? = dataByte(send("0105"), "05")?.let { it - 40 }

    // Температура масла: стандартный PID 015C. На многих дизелях VW не отвечает (тогда null).
    fun oilC(): Int? = dataByte(send("015C"), "5C")?.let { it - 40 }

    fun close() {
        try { socket?.close() } catch (_: Exception) {}
        socket = null
        input = null
        output = null
    }
}