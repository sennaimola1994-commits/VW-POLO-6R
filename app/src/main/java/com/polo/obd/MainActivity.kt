package com.polo.obd

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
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
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import java.util.Locale
import kotlin.concurrent.thread

private val BG = 0xFF0A0B0D.toInt()
private val CARD = 0xFF12151A.toInt()
private val LINE = 0xFF2A2F36.toInt()
private val RED = 0xFFFF3B30.toInt()
private val RED_SOFT = 0x8CFF3B30.toInt()
private val RED_TEXT = 0xFFFF6B5E.toInt()
private val WHITE = 0xFFF4F5F6.toInt()
private val SOFT = 0xFFC4C9CF.toInt()
private val MUTED = 0xFF9AA3AD.toInt()
private val ORANGE = 0xFFFFA24A.toInt()
private val GREEN = 0xFF4ADE80.toInt()

class MainActivity : AppCompatActivity() {

    private class Sensor(val view: View, val value: TextView, val status: TextView, val bar: BarView)

    private val elm = Elm()
    @Volatile private var session = 0 // новый start()/disconnect()/onDestroy() обнуляют старый опрос
    private var connected = false
    private var inChooser = false
    private var picked: BluetoothDevice? = null

    private lateinit var mainView: View
    private lateinit var gauge: GaugeView
    private lateinit var oilChip: TextView
    private lateinit var volt: Sensor
    private lateinit var cool: Sensor
    private lateinit var pillText: TextView
    private lateinit var pillDot: View
    private lateinit var errorText: TextView
    private lateinit var mainBtn: Button

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Экран не гаснет, пока приложение открыто
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        mainView = buildMain()
        showMain()
    }

    // ---------- вспомогательные ----------

    private fun rounded(fill: Int, stroke: Int? = null, radius: Int = 20, strokeDp: Int = 1) =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(strokeDp), stroke)
        }

    private fun tv(text: String, sp: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = sp.toFloat()
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun lp(w: Int, h: Int, top: Int = 0, weight: Float = 0f) =
        LinearLayout.LayoutParams(w, h, weight).apply { topMargin = dp(top) }

    private fun column(pad: Int, bg: GradientDrawable? = null) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(pad), dp(pad), dp(pad), dp(pad))
        if (bg != null) background = bg
    }

    // ---------- главный экран ----------

    private fun sensorCard(label: String, unit: String, lo: String, hi: String): Sensor {
        val value = tv("--", 40, WHITE, true)
        val status = tv("", 14, RED_TEXT, true)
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
        val card = column(16, rounded(CARD, RED_SOFT)).apply {
            addView(tv(label, 15, SOFT))
            addView(valueRow, lp(WRAP_CONTENT, WRAP_CONTENT, top = 8))
            addView(status, lp(WRAP_CONTENT, WRAP_CONTENT, top = 4))
            addView(bar, lp(MATCH_PARENT, dp(14), top = 12))
            addView(range)
        }
        return Sensor(card, value, status, bar)
    }

    private fun miniCard(label: String, value: String): View =
        column(14, rounded(CARD, RED_SOFT)).apply {
            addView(tv(label, 13, MUTED))
            addView(tv(value, 22, WHITE, true), lp(WRAP_CONTENT, WRAP_CONTENT, top = 4))
        }

    private fun buildMain(): View {
        // шапка
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(tv("Polo OBD", 22, WHITE, true))
            addView(tv("VW Polo 6R · 1.6 TDI", 13, MUTED))
        }
        pillDot = View(this).apply { background = rounded(MUTED, radius = 8) }
        pillText = tv("Не подключено", 13, WHITE, true)
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(7), dp(14), dp(7))
            background = rounded(CARD, LINE, 20)
            addView(pillDot, LinearLayout.LayoutParams(dp(8), dp(8)).apply { rightMargin = dp(8) })
            addView(pillText)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(titles, lp(0, WRAP_CONTENT, weight = 1f))
            addView(pill)
        }

        errorText = tv("", 13, RED_TEXT).apply { visibility = View.GONE }

        // карточка масла со спидометром
        gauge = GaugeView(this)
        oilChip = tv("Нет данных", 13, WHITE, true).apply {
            setPadding(dp(12), dp(4), dp(12), dp(4))
            background = rounded(0xFF1A0F10.toInt(), RED, 14)
        }
        val oilHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(tv("Масло", 15, SOFT), lp(0, WRAP_CONTENT, weight = 1f))
            addView(oilChip)
        }
        val oilCard = column(16, rounded(0xFF14171B.toInt(), LINE, 24)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(oilHead, lp(MATCH_PARENT, WRAP_CONTENT))
            addView(gauge, lp(dp(260), dp(260), top = 4))
        }

        // напряжение и охлаждение
        volt = sensorCard("Напряжение", "В", "10", "15 В")
        cool = sensorCard("Охлаждение", "°C", "40", "120 °C")
        val sensors = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(volt.view, lp(0, WRAP_CONTENT, weight = 1f).apply { rightMargin = dp(6) })
            addView(cool.view, lp(0, WRAP_CONTENT, weight = 1f).apply { leftMargin = dp(6) })
        }

        // ДПФ (данных пока нет: источник ещё не подключён)
        val dpf = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(miniCard("Статус ДПФ", "--"), lp(0, WRAP_CONTENT, weight = 1f).apply { rightMargin = dp(6) })
            addView(miniCard("После чистки ДПФ", "-- км"), lp(0, WRAP_CONTENT, weight = 1f).apply { leftMargin = dp(6) })
        }

        mainBtn = Button(this).apply {
            isAllCaps = false
            textSize = 16f
            setTextColor(WHITE)
            typeface = Typeface.DEFAULT_BOLD
            stateListAnimator = null
        }
        mainBtn.setOnClickListener { if (connected) disconnect() else showChooser() }
        refreshButton()

        val col = column(20).apply {
            addView(header, lp(MATCH_PARENT, dp(48)))
            addView(errorText, lp(MATCH_PARENT, WRAP_CONTENT, top = 4))
            addView(CarView(this@MainActivity), lp(MATCH_PARENT, WRAP_CONTENT, top = 8))
            addView(oilCard, lp(MATCH_PARENT, WRAP_CONTENT, top = 12))
            addView(sensors, lp(MATCH_PARENT, WRAP_CONTENT, top = 12))
            addView(dpf, lp(MATCH_PARENT, WRAP_CONTENT, top = 12))
            addView(mainBtn, lp(MATCH_PARENT, dp(56), top = 12))
        }
        render(null, null, null)
        return ScrollView(this).apply {
            setBackgroundColor(BG)
            isFillViewport = true
            addView(col)
        }
    }

    private fun showMain() {
        inChooser = false
        setContentView(mainView)
    }

    private fun refreshButton() {
        mainBtn.text = if (connected) "Отключить" else "Подключиться"
        mainBtn.background = if (connected) rounded(0xFF1A1D22.toInt(), 0xFF3A4048.toInt(), 16)
        else GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xFFFFB066.toInt(), 0xFFFF8A2B.toInt())
        ).apply { cornerRadius = dp(16).toFloat() }
        mainBtn.setTextColor(if (connected) WHITE else 0xFF1A0F05.toInt())
    }

    private fun setConn(text: String, ok: Boolean) {
        pillText.text = text
        pillDot.background = rounded(if (ok) GREEN else MUTED, radius = 8)
    }

    private fun setError(msg: String?) {
        errorText.text = msg ?: ""
        errorText.visibility = if (msg == null) View.GONE else View.VISIBLE
    }

    /** Обновляет экран. Пороги статусов — временные, их надо уточнить. */
    private fun render(v: Double?, c: Int?, o: Int?) {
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
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1)
            return
        }
        val adapter: BluetoothAdapter? =
            (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter
        val devices = adapter?.bondedDevices?.toList() ?: emptyList()
        if (picked == null || devices.none { it.address == picked?.address }) picked = devices.firstOrNull()

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun fill() {
            list.removeAllViews()
            for (d in devices) {
                val sel = d.address == picked?.address
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(20), 0, dp(20), 0)
                    background = if (sel) rounded(CARD, RED, 20, 2) else rounded(CARD, LINE, 20)
                    addView(tv(d.name ?: d.address, 18, WHITE, true), lp(0, WRAP_CONTENT, weight = 1f))
                    if (sel) addView(tv("✓ Выбрано", 14, ORANGE, true))
                    setOnClickListener { picked = d; fill() }
                }
                list.addView(row, lp(MATCH_PARENT, dp(72), top = 12))
            }
        }
        fill()

        val go = Button(this).apply {
            text = "Подключиться"
            isAllCaps = false
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF1A0F05.toInt())
            stateListAnimator = null
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFFFFB066.toInt(), 0xFFFF8A2B.toInt())
            ).apply { cornerRadius = dp(18).toFloat() }
            setOnClickListener { picked?.let { start(it); showMain() } }
        }
        val empty = tv("Нет спаренных устройств. Сначала спарь ELM327 в настройках Android.", 16, RED_TEXT)

        val col = column(20).apply {
            addView(tv("Выбери адаптер", 32, WHITE, true), lp(WRAP_CONTENT, WRAP_CONTENT, top = 40))
            addView(
                tv("Показаны спаренные Bluetooth-устройства. ELM327 сначала нужно спарить в настройках Android.", 16, MUTED),
                lp(MATCH_PARENT, WRAP_CONTENT, top = 8)
            )
            addView(if (devices.isEmpty()) empty else list, lp(MATCH_PARENT, WRAP_CONTENT, top = 16))
            addView(View(this@MainActivity), lp(MATCH_PARENT, 0, weight = 1f))
            if (devices.isNotEmpty()) addView(go, lp(MATCH_PARENT, dp(60), top = 16))
        }
        inChooser = true
        setContentView(ScrollView(this).apply {
            setBackgroundColor(BG)
            isFillViewport = true
            addView(col)
        })
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) showChooser()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (inChooser) showMain() else super.onBackPressed()
    }

    // ---------- подключение ----------

    @SuppressLint("MissingPermission")
    private fun start(device: BluetoothDevice) {
        val id = ++session
        elm.close()
        connected = false
        refreshButton()
        setError(null)
        setConn("Подключаюсь…", false)
        thread {
            try {
                elm.connect(device)
                if (id != session) return@thread
                runOnUiThread {
                    connected = true
                    refreshButton()
                    setConn(device.name ?: device.address, true)
                }
                while (id == session) {
                    val v = elm.voltageV()
                    val c = elm.coolantC()
                    val o = elm.oilC()
                    runOnUiThread { if (id == session) render(v, c, o) }
                    Thread.sleep(500)
                }
            } catch (e: Exception) {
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
        elm.close()
        super.onDestroy()
    }
}
