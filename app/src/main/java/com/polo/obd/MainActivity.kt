package com.polo.obd

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.ImageView
import androidx.appcompat.app.AlertDialog
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import java.util.Locale
import kotlin.concurrent.thread

private val BG = 0xFF0A0B0D.toInt()
private val RED = 0xFFFF3B30.toInt()
private val RED_TEXT = 0xFFFF6B5E.toInt()
private val WHITE = 0xFFF4F5F6.toInt()
private val SOFT = 0xFFC4C9CF.toInt()
private val MUTED = 0xFF9AA3AD.toInt()
private val ORANGE = 0xFFFFA24A.toInt()
private val DARK_TEXT = 0xFF1A0F05.toInt()

class MainActivity : AppCompatActivity() {

    private class Sensor(val view: View, val value: TextView, val status: TextView, val bar: BarView)

    @Volatile private var elm = Elm()
    @Volatile private var session = 0 // новый start()/disconnect()/onDestroy() останавливают старый опрос
    private var connected = false
    private var inChooser = false
    private var picked: BluetoothDevice? = null
    private var discoveryReceiver: BroadcastReceiver? = null
    private var currentSkin = AppSkin.RED
    private var lastVoltage: Double? = null
    private var lastCoolant: Int? = null
    private var lastOil: Int? = null

    private lateinit var mainView: View
    private lateinit var gauge: GaugeView
    private lateinit var oilChip: TextView
    private lateinit var volt: Sensor
    private lateinit var cool: Sensor
    private lateinit var pill: LinearLayout
    private lateinit var pillText: TextView
    private lateinit var pillDot: View
    private lateinit var errorText: TextView
    private lateinit var mainBtn: LinearLayout

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) // экран не гаснет
        currentSkin = runCatching {
            AppSkin.valueOf(getSharedPreferences("polo_obd", MODE_PRIVATE).getString("skin", AppSkin.RED.name) ?: AppSkin.RED.name)
        }.getOrDefault(AppSkin.RED)
        mainView = buildMain()
        showMain()
    }

    // ---------- вспомогательные ----------

    /** Ставит фон-«скин» и отступы (с запасом под свечение). */
    private fun <T : View> T.skin(kind: Kind, padX: Int, padY: Int = padX, radius: Float = 20f, strong: Boolean = false): T {
        val inset = if (SkinDrawable.glows(kind)) dp(6) else 0
        background = SkinDrawable(resources.displayMetrics.density, kind, radius, strong)
        setPadding(dp(padX) + inset, dp(padY) + inset, dp(padX) + inset, dp(padY) + inset)
        return this
    }

    private fun tv(text: String, sp: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = sp.toFloat()
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun lp(w: Int, h: Int, top: Int = 0, weight: Float = 0f) =
        LinearLayout.LayoutParams(w, h, weight).apply { topMargin = dp(top) }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun icon(kind: Int, color: Int, size: Int = 20) = IconView(this, kind, color)
        .apply { layoutParams = LinearLayout.LayoutParams(dp(size), dp(size)) }

    // ---------- главный экран ----------

    private fun sensorCard(label: String, unit: String, lo: String, hi: String): Sensor {
        val value = tv("--", 40, WHITE, true)
        val status = tv("", 14, currentSkin.accent, true)
        val bar = BarView(this)
        val valueRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(value)
            addView(tv(" $unit", 16, MUTED))
        }
        val range = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(tv(lo, 12, MUTED), lp(0, WRAP_CONTENT, weight = 1f))
            addView(tv(hi, 12, MUTED))
        }
        val card = column().apply {
            addView(tv(label, 15, SOFT))
            addView(valueRow, lp(WRAP_CONTENT, WRAP_CONTENT, top = 6))
            addView(status, lp(WRAP_CONTENT, WRAP_CONTENT, top = 2))
            addView(bar, lp(MATCH_PARENT, dp(14), top = 10))
            addView(range)
        }.skin(currentSkin.card, 12)
        bar.accentColor = currentSkin.accent
        return Sensor(card, value, status, bar)
    }

    private fun buildMain(): View {
        // шапка: название и индикатор адаптера
        val titles = column().apply {
            addView(tv("Polo OBD", 22, WHITE, true))
            addView(tv("VW Polo 6R · 1.6 TDI", 13, MUTED))
        }
        pillDot = View(this).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(MUTED) } }
        pillText = tv("Не подключено", 13, WHITE, true)
        pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(pillDot, LinearLayout.LayoutParams(dp(8), dp(8)).apply { rightMargin = dp(8) })
            addView(pillText)
        }.skin(Kind.DARK, 14, 7)
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(titles, lp(0, WRAP_CONTENT, weight = 1f))
            val skinButton = tv("◇ СКИН", 13, currentSkin.accent, true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(8))
                background = SkinDrawable(resources.displayMetrics.density, currentSkin.card, 22f, true)
                isClickable = true
                contentDescription = "Изменить скин"
                setOnClickListener { showSkinChooser() }
            }
            addView(skinButton, lp(WRAP_CONTENT, WRAP_CONTENT))
            addView(pill, lp(WRAP_CONTENT, WRAP_CONTENT).apply { leftMargin = dp(8) })
        }

        errorText = tv("", 13, RED_TEXT).apply { visibility = View.GONE }

        // логотип и контур машины (картинки из res/drawable-nodpi)
        val art = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(
                ImageView(this@MainActivity).apply { setImageResource(R.drawable.vw_logo); scaleType = ImageView.ScaleType.FIT_CENTER },
                lp(dp(52), dp(52))
            )
            addView(
                ImageView(this@MainActivity).apply { setImageResource(R.drawable.car_art); scaleType = ImageView.ScaleType.FIT_CENTER },
                lp(0, dp(170), weight = 1f)
            )
        }.skin(currentSkin.card, 8, 3, 20f)

        // карточка масла со спидометром
        gauge = GaugeView(this)
        gauge.accentColor = currentSkin.accent
        gauge.styleKind = currentSkin.card
        oilChip = tv("Нет данных", 13, WHITE, true).apply {
            setPadding(dp(12), dp(4), dp(12), dp(4))
            background = GradientDrawable().apply {
                setColor(0xFF1A0F10.toInt()); setStroke(dp(1), currentSkin.accent); cornerRadius = dp(14).toFloat()
            }
        }
        val oilHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(tv("Температура масла", 16, WHITE, true), lp(0, WRAP_CONTENT, weight = 1f))
            addView(oilChip)
        }
        val oilCard = column().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(oilHead, lp(MATCH_PARENT, WRAP_CONTENT))
            addView(gauge, lp(dp(224), dp(224), top = 2))
        }.skin(currentSkin.card, 16, 14, 24f)

        // напряжение и охлаждение
        volt = sensorCard("Напряжение", "В", "10", "15 В")
        cool = sensorCard("Охлаждение", "°C", "40", "120 °C")
        val sensors = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(volt.view, lp(0, WRAP_CONTENT, weight = 1f))
            addView(cool.view, lp(0, WRAP_CONTENT, weight = 1f))
        }

        mainBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            setOnClickListener { if (connected) disconnect() else showChooser() }
        }
        refreshButton()

        val col = column().apply {
            setBackgroundColor(currentSkin.background)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            addView(header, lp(MATCH_PARENT, WRAP_CONTENT).apply { leftMargin = dp(6); rightMargin = dp(6) })
            addView(errorText, lp(MATCH_PARENT, WRAP_CONTENT, top = 4).apply { leftMargin = dp(6) })
            addView(art, lp(MATCH_PARENT, WRAP_CONTENT, top = 4).apply { leftMargin = dp(6); rightMargin = dp(6) })
            addView(oilCard, lp(MATCH_PARENT, WRAP_CONTENT, top = 6))
            addView(sensors, lp(MATCH_PARENT, WRAP_CONTENT, top = 8))
            addView(mainBtn, lp(MATCH_PARENT, dp(54), top = 8))
        }
        render(null, null, null)
        return ScrollView(this).apply {
            setBackgroundColor(currentSkin.background)
            isFillViewport = true
            addView(col)
        }
    }

    private fun showSkinChooser() {
        val root = column().apply {
            setPadding(dp(20), dp(18), dp(20), dp(18))
            setBackgroundColor(0xFF0B0F15.toInt())
        }
        root.addView(tv("ОФОРМЛЕНИЕ ПРИЛОЖЕНИЯ", 11, currentSkin.accent, true))
        root.addView(tv("Выбери свой стиль", 24, WHITE, true), lp(MATCH_PARENT, WRAP_CONTENT, top = 6))
        root.addView(tv("Каждый скин меняет оба экрана: фон, карточки, приборы, кнопки и подсветку.", 13, MUTED), lp(MATCH_PARENT, WRAP_CONTENT, top = 6))
        val options = column()
        var dialog: AlertDialog? = null
        AppSkin.values().forEach { skin ->
            val selected = skin == currentSkin
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(9), dp(12), dp(9))
                background = SkinDrawable(resources.displayMetrics.density, skin.card, 14f, selected)
                val swatch = View(this@MainActivity).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(skin.accent)
                        setStroke(dp(1), 0xFFE6E9ED.toInt())
                    }
                }
                addView(swatch, LinearLayout.LayoutParams(dp(25), dp(25)).apply { rightMargin = dp(12) })
                val labels = column().apply {
                    addView(tv(skin.title.uppercase(Locale.getDefault()), 13, WHITE, true))
                    addView(tv("Два экрана · полный стиль", 11, MUTED))
                    val preview = LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        val dash = tv("◉  94°", 10, WHITE, true).apply {
                            gravity = Gravity.CENTER
                            background = SkinDrawable(resources.displayMetrics.density, skin.card, 7f, true)
                            setPadding(dp(8), dp(3), dp(8), dp(3))
                        }
                        val bt = tv("OBDII  ✓", 10, skin.accent, true).apply {
                            gravity = Gravity.CENTER
                            background = SkinDrawable(resources.displayMetrics.density, skin.card, 7f, true)
                            setPadding(dp(8), dp(3), dp(8), dp(3))
                        }
                        addView(dash, LinearLayout.LayoutParams(0, dp(27), 1f))
                        addView(bt, LinearLayout.LayoutParams(0, dp(27), 1f).apply { leftMargin = dp(6) })
                    }
                    addView(preview, lp(MATCH_PARENT, dp(27), top = 5))
                }
                addView(labels, lp(0, WRAP_CONTENT, weight = 1f))
                addView(tv(if (selected) "✓" else "○", 22, skin.accent, true))
                isClickable = true
                setOnClickListener {
                    val savedVoltage = lastVoltage
                    val savedCoolant = lastCoolant
                    val savedOil = lastOil
                    currentSkin = skin
                    getSharedPreferences("polo_obd", MODE_PRIVATE).edit().putString("skin", skin.name).apply()
                    mainView = buildMain()
                    render(savedVoltage, savedCoolant, savedOil)
                    setConn(if (connected) pillText.text.toString() else "Не подключено", connected)
                    dialog?.dismiss()
                    showMain()
                }
            }
            options.addView(row, lp(MATCH_PARENT, dp(66), top = 8))
        }
        root.addView(options, lp(MATCH_PARENT, WRAP_CONTENT, top = 14))
        dialog = AlertDialog.Builder(this).setView(root).setNegativeButton("Закрыть", null).create()
        dialog?.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog?.show()
    }

    // The dashboard must be usable before the user grants Nearby devices permission.
    // cancelDiscovery() is protected by BLUETOOTH_SCAN on Android 12+.
    private fun cancelDiscoveryIfAllowed() {
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED
        ) return
        try {
            (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter?.cancelDiscovery()
        } catch (_: SecurityException) {
            // Permission may have been revoked while the activity was running.
        }
    }

    @SuppressLint("MissingPermission")
    private fun showMain() {
        inChooser = false
        discoveryReceiver?.let { runCatching { unregisterReceiver(it) } }
        discoveryReceiver = null
        cancelDiscoveryIfAllowed()
        setContentView(mainView)
    }

    /** Главная кнопка: оранжевая «Подключиться» или металлическая «Отключить». */
    private fun refreshButton() {
        mainBtn.removeAllViews()
        if (connected) {
            mainBtn.skin(currentSkin.card, 12, 0, 16f)
            mainBtn.addView(icon(IconView.POWER, WHITE))
            mainBtn.addView(tv("  Отключить", 16, WHITE, true))
        } else {
            mainBtn.skin(currentSkin.card, 12, 0, 16f)
            val buttonText = if (currentSkin == AppSkin.CARBON) DARK_TEXT else WHITE
            mainBtn.addView(icon(IconView.LINK, buttonText))
            mainBtn.addView(tv("  Подключиться", 17, buttonText, true))
        }
    }

    private fun setConn(text: String, ok: Boolean) {
        pillText.text = text
        pillDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (ok) 0xFF4ADE80.toInt() else MUTED)
        }
        pill.skin(if (ok) Kind.GREEN else Kind.DARK, 14, 7)
    }

    private fun setError(msg: String?) {
        errorText.text = msg ?: ""
        errorText.visibility = if (msg == null) View.GONE else View.VISIBLE
    }

    /** Обновляет экран. Пороги статусов временные, их надо уточнить. */
    private fun render(v: Double?, c: Int?, o: Int?) {
        lastVoltage = v
        lastCoolant = c
        lastOil = o
        gauge.value = o
        oilChip.text = when {
            o == null -> "Нет данных"
            o < 60 -> "Прогрев"
            o <= 110 -> "Рабочая температура"
            else -> "Высокая температура"
        }
        volt.value.text = v?.let { String.format(Locale.US, "%.1f", it).replace('.', ',') } ?: "--"
        volt.status.text = when {
            v == null -> ""
            v >= 13.2 -> "Зарядка идёт"
            v >= 12.0 -> "Норма"
            else -> "Низкое напряжение"
        }
        volt.bar.fraction = v?.let { ((it - 10) / 5).toFloat() }
        cool.value.text = c?.toString() ?: "--"
        cool.status.text = when {
            c == null -> ""
            c < 60 -> "Прогрев"
            c <= 105 -> "Норма"
            else -> "Перегрев"
        }
        cool.bar.fraction = c?.let { (it - 40) / 80f }
    }

    // ---------- выбор адаптера ----------

    @SuppressLint("MissingPermission")
    private fun showChooser() {
        val needed = if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        val missing = needed.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 1)
            return
        }

        discoveryReceiver?.let { runCatching { unregisterReceiver(it) } }
        discoveryReceiver = null
        val adapter = (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter
        val found = linkedMapOf<String, BluetoothDevice>()
        adapter?.bondedDevices?.forEach { found[it.address] = it }
        if (picked == null || found.values.none { it.address == picked?.address }) {
            picked = found.values.firstOrNull { d ->
                val n = (d.name ?: "").uppercase(Locale.ROOT)
                n.contains("OBD") || n.contains("ELM") || n.contains("V-LINK") || n.contains("VLINK")
            }
        }

        val list = column()
        val scanStatus = tv("Нажми «Обновить список», чтобы найти V-LINK и другие адаптеры.", 13, MUTED)
        lateinit var fill: () -> Unit
        fill = {
            list.removeAllViews()
            val devices = found.values.toList()
            if (devices.isEmpty()) list.addView(
                tv("Пока устройства не найдены. Запусти поиск Bluetooth.", 15, MUTED),
                lp(MATCH_PARENT, WRAP_CONTENT, top = 8)
            )
            for (d in devices) {
                val sel = d.address == picked?.address
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    val title = column().apply {
                        addView(tv(d.name ?: "Bluetooth-устройство", 17, WHITE, true))
                        addView(tv(d.address, 11, MUTED))
                    }
                    addView(title, lp(0, WRAP_CONTENT, weight = 1f))
                    addView(icon(IconView.BT, MUTED, 18))
                    if (sel) {
                        addView(icon(IconView.CHECK, ORANGE, 22), LinearLayout.LayoutParams(dp(22), dp(22)).apply { leftMargin = dp(12) })
                        addView(tv(" Выбрано", 14, ORANGE, true))
                    }
                    setOnClickListener { picked = d; fill() }
                }.skin(if (sel) currentSkin.card else Kind.METAL, 16, 8, 18f, strong = sel)
                list.addView(row, lp(MATCH_PARENT, WRAP_CONTENT, top = 8))
            }
        }
        fill()

        val scanButton = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            addView(icon(IconView.BT, WHITE, 19))
            addView(tv("  Обновить список", 16, WHITE, true))
            setOnClickListener {
                if (adapter == null || !adapter.isEnabled) {
                    scanStatus.text = "Включи Bluetooth на телефоне и повтори поиск."
                } else {
                    adapter.cancelDiscovery()
                    scanStatus.text = "Ищем Bluetooth-устройства…"
                    adapter.startDiscovery()
                }
            }
        }.skin(currentSkin.card, 12, 0, 16f, strong = true)

        val go = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            val buttonText = if (currentSkin == AppSkin.CARBON) DARK_TEXT else WHITE
            addView(icon(IconView.LINK, buttonText, 22))
            addView(tv("  Подключиться", 18, buttonText, true))
            setOnClickListener { picked?.let { start(it); showMain() } }
        }.skin(currentSkin.card, 12, 0, 18f)

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        @Suppress("DEPRECATION")
                        val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                        if (device != null) {
                            found[device.address] = device
                            val n = (device.name ?: "").uppercase(Locale.ROOT)
                            if (n.contains("V-LINK") || n.contains("VLINK")) picked = device
                            else if (picked == null && (n.contains("OBD") || n.contains("ELM"))) picked = device
                            fill()
                        }
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        scanStatus.text = "Поиск завершён. Найдено устройств: " + found.size + "."
                    }
                }
            }
        }
        discoveryReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        else registerReceiver(receiver, filter)

        val col = column().apply {
            setBackgroundColor(currentSkin.background)
            setPadding(dp(20), dp(16), dp(20), dp(20))
            val screenHeader = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(tv("Выбор адаптера", 19, WHITE, true), lp(0, WRAP_CONTENT, weight = 1f))
                addView(tv("↗", 22, currentSkin.accent, true))
                background = SkinDrawable(resources.displayMetrics.density, currentSkin.card, 12f, true)
                setPadding(dp(14), dp(10), dp(14), dp(10))
            }
            addView(screenHeader, lp(MATCH_PARENT, WRAP_CONTENT))
            addView(tv("Выбери адаптер", 24, WHITE, true), lp(WRAP_CONTENT, WRAP_CONTENT, top = 30))
            addView(tv("Показываем сохранённые устройства и ищем новые Bluetooth Classic адаптеры поблизости.", 15, MUTED), lp(MATCH_PARENT, WRAP_CONTENT, top = 8))
            addView(scanButton, lp(MATCH_PARENT, dp(52), top = 16))
            addView(scanStatus, lp(MATCH_PARENT, WRAP_CONTENT, top = 8))
            addView(list, lp(MATCH_PARENT, WRAP_CONTENT, top = 10))
            addView(View(this@MainActivity), lp(MATCH_PARENT, 0, weight = 1f))
            addView(go, lp(MATCH_PARENT, dp(58), top = 16))
        }
        inChooser = true
        setContentView(ScrollView(this).apply {
            setBackgroundColor(currentSkin.background)
            isFillViewport = true
            addView(col)
        })
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1) {
            if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) showChooser()
            else setError("Разреши Bluetooth и поиск устройств поблизости, чтобы найти V-LINK.")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (inChooser) showMain() else super.onBackPressed()
    }

    // ---------- подключение ----------

    @SuppressLint("MissingPermission")
    private fun start(device: BluetoothDevice) {
        val id = ++session
        val previous = elm
        val connection = Elm()
        elm = connection
        previous.close()
        connected = false
        refreshButton()
        setError(null)
        setConn("Подключаюсь…", false)
        thread {
            try {
                connection.connect(device)
                if (id != session) {
                    connection.close()
                    return@thread
                }
                runOnUiThread {
                    connected = true
                    refreshButton()
                    setConn(device.name ?: device.address, true)
                }
                var lastKeepAlive = System.currentTimeMillis()
                while (id == session) {
                    val v = connection.voltageV()
                    val c = connection.coolantC()
                    val o = connection.oilC()
                    // Car Scanner's configured keep-alive / connection-check PID is 0100.
                    if (System.currentTimeMillis() - lastKeepAlive >= 10_000) {
                        connection.send("0100")
                        lastKeepAlive = System.currentTimeMillis()
                    }
                    runOnUiThread { if (id == session) render(v, c, o) }
                    Thread.sleep(500)
                }
            } catch (e: Exception) {
                connection.close()
                if (id == session) runOnUiThread {
                    connected = false
                    refreshButton()
                    setConn("Не подключено", false)
                    setError("Ошибка: ${e.message}")
                }
            }
        }
    }

    private fun disconnect() {
        session++
        elm.close()
        connected = false
        refreshButton()
        setConn("Не подключено", false)
        setError(null)
        render(null, null, null)
    }

    override fun onDestroy() {
        session++
        discoveryReceiver?.let { runCatching { unregisterReceiver(it) } }
        discoveryReceiver = null
        cancelDiscoveryIfAllowed()
        elm.close()
        super.onDestroy()
    }
}
