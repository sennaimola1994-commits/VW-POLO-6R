package com.polo.obd

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private val elm = Elm()
    private lateinit var status: TextView
    private lateinit var volt: TextView
    private lateinit var cool: TextView
    private lateinit var oil: TextView
    @Volatile private var running = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
import android.view.WindowManager

    override fun 
onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }
        fun big(label: String): TextView {
            val t = TextView(this)
            t.setTextColor(Color.WHITE)
            t.textSize = 36f
            t.gravity = Gravity.CENTER
            t.text = "$label: --"
            root.addView(t)
            return t
        }
        status = TextView(this).apply {
            setTextColor(Color.GRAY)
            textSize = 16f
            gravity = Gravity.CENTER
            text = "Не подключено"
        }
        root.addView(status)
        volt = big("Напряжение")
        cool = big("Антифриз")
        oil = big("Масло")
        val btn = Button(this).apply { text = "Подключиться" }
        root.addView(btn)
        setContentView(root)

        btn.setOnClickListener { chooseDevice() }
    }

    @SuppressLint("MissingPermission")
    private fun chooseDevice() {
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1)
            return
        }
        val adapter: BluetoothAdapter? =
            (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter
        val devices = adapter?.bondedDevices?.toList() ?: emptyList()
        if (devices.isEmpty()) {
            status.text = "Нет спаренных устройств. Сначала спарь ELM327 в настройках."
            return
        }
        val names = devices.map { "${it.name} (${it.address})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Выбери адаптер")
            .setItems(names) { _, which -> start(devices[which]) }
            .show()
    }

    private fun start(device: android.bluetooth.BluetoothDevice) {
        running = false
        status.text = "Подключаюсь..."
        thread {
            try {
                elm.connect(device)
                runOnUiThread { status.text = "Подключено" }
                running = true
                while (running) {
                    val v = elm.voltage()
                    val c = elm.coolant()
                    val o = elm.oil()
                    runOnUiThread {
                        volt.text = "Напряжение: $v"
                        cool.text = "Антифриз: $c"
                        oil.text = "Масло: $o"
                    }
                    Thread.sleep(500)
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Ошибка: ${e.message}" }
            }
        }
    }

    override fun onDestroy() {
        running = false
        elm.close()
        super.onDestroy()
    }
}
