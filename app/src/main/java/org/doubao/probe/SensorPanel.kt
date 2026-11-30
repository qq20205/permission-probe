package org.doubao.probe

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/**
 * 枚举设备上全部传感器并实时读取数值。
 *
 * 性能处理：
 * - 回调里只做「记录最新值 + 打脏标记」，不碰 UI
 * - 统一按 150ms 节流刷新，避免 30+ 个传感器每秒几十次 setText 造成的布局风暴
 */
class SensorPanel(private val a: MainActivity) : ProbeSection {

    private val card = Ui.card(a, "② 传感器全量扫描", "枚举全部传感器 + 实时数值（加速度、陀螺仪、磁场、光线、距离、气压、心率、计步等）")
    private val body = Ui.body(a)
    private val summary = Ui.muted(a, "准备中…")
    private val hint = Ui.muted(a, "")
    private val listBox = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

    private val manager = a.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val valueViews = HashMap<String, TextView>()
    private val latest = HashMap<String, FloatArray>()
    private val dirty = HashSet<String>()
    private val registered = ArrayList<Sensor>()
    private val handler = Handler(Looper.getMainLooper())

    private var flushPending = false
    private var built = false

    private val flushRunnable = Runnable {
        flushPending = false
        if (dirty.isEmpty()) return@Runnable
        dirty.forEach { key ->
            val tv = valueViews[key]
            val values = latest[key]
            if (tv != null && values != null) tv.text = format(values)
        }
        dirty.clear()
    }

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val key = keyOf(event.sensor)
            if (!valueViews.containsKey(key)) return
            latest[key] = event.values.copyOf()
            dirty.add(key)
            if (!flushPending) {
                flushPending = true
                handler.postDelayed(flushRunnable, FLUSH_MS)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    init {
        body.addView(summary)
        body.addView(listBox)
        hint.setPadding(0, Ui.dp(a, 6f), 0, 0)
        body.addView(hint)
        card.addView(body)
    }

    override fun view(): View = card

    private fun keyOf(s: Sensor) = "${s.type}#${s.name}"

    override fun refresh() {
        if (manager == null) {
            summary.text = "本机没有 SensorManager"
            return
        }
        if (built) {
            reRegister()
            return
        }
        built = true
        buildRows()
    }

    private fun buildRows() {
        unregisterAll()
        valueViews.clear()
        latest.clear()
        dirty.clear()
        listBox.removeAllViews()

        val sensors = manager!!.getSensorList(Sensor.TYPE_ALL)

        sensors.forEach { s ->
            val row = LinearLayout(a)
            row.orientation = LinearLayout.VERTICAL
            row.setPadding(0, Ui.dp(a, 6f), 0, 0)

            val nameRow = LinearLayout(a)
            nameRow.orientation = LinearLayout.HORIZONTAL

            val name = Ui.label(a, s.name, 12.5f, Ui.TEXT, true)
            name.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            nameRow.addView(name)
            nameRow.addView(Ui.tinyChip(a, typeLabel(s.type), "#7FD1FF"))

            val meta = Ui.muted(
                a,
                "type=${s.type} ${s.stringType} · ${s.vendor} · v${s.version} · 量程 ${fmt(s.maximumRange)} · 分辨率 ${fmt(s.resolution)} · ${fmt(s.power)}mA",
                10f
            )

            val value = Ui.mono(a, "等待数据…", 12f)
            value.setPadding(0, Ui.dp(a, 3f), 0, 0)

            row.addView(nameRow)
            row.addView(meta)
            row.addView(value)
            listBox.addView(row)

            valueViews[keyOf(s)] = value
        }
        reRegister()
    }

    private fun reRegister() {
        unregisterAll()
        val sensors = manager?.getSensorList(Sensor.TYPE_ALL) ?: return
        var failed = 0
        sensors.forEach { s ->
            try {
                if (manager!!.registerListener(listener, s, SensorManager.SENSOR_DELAY_NORMAL)) {
                    registered.add(s)
                }
            } catch (e: SecurityException) {
                failed++
            } catch (e: Exception) {
                failed++
            }
        }
        summary.text = "共 ${sensors.size} 个传感器 · 已注册 ${registered.size} 个"
        summary.setTextColor(android.graphics.Color.parseColor(Ui.TEXT))

        val bodyGranted = Perms.granted(a, android.Manifest.permission.BODY_SENSORS)
        val list = mutableListOf<String>()
        if (!bodyGranted) list.add("BODY_SENSORS 未授予，心率类传感器无法注册")
        if (failed > 0) list.add("$failed 个传感器注册失败（权限或硬件限制）")
        list.add("刷新节流 ${FLUSH_MS}ms")
        hint.text = list.joinToString(" · ")
    }

    private fun unregisterAll() {
        try {
            manager?.unregisterListener(listener)
        } catch (e: Exception) {
        }
        registered.clear()
    }

    override fun onResume() {
        if (built) reRegister()
    }

    override fun onPause() {
        handler.removeCallbacks(flushRunnable)
        flushPending = false
        unregisterAll()
    }

    private fun format(values: FloatArray): String {
        val sb = StringBuilder()
        for (i in values.indices) {
            sb.append(String.format(Locale.US, "%.3f", values[i]))
            if (i < values.size - 1) sb.append("  ")
        }
        return sb.toString()
    }

    private fun fmt(v: Float): String = String.format(Locale.US, "%.4f", v)

    private fun typeLabel(type: Int): String = when (type) {
        Sensor.TYPE_ACCELEROMETER -> "加速度"
        Sensor.TYPE_GYROSCOPE -> "陀螺仪"
        Sensor.TYPE_MAGNETIC_FIELD -> "磁场"
        Sensor.TYPE_LIGHT -> "光线"
        Sensor.TYPE_PROXIMITY -> "距离"
        Sensor.TYPE_PRESSURE -> "气压"
        Sensor.TYPE_GRAVITY -> "重力"
        Sensor.TYPE_LINEAR_ACCELERATION -> "线性加速度"
        Sensor.TYPE_ROTATION_VECTOR -> "旋转矢量"
        Sensor.TYPE_RELATIVE_HUMIDITY -> "湿度"
        Sensor.TYPE_AMBIENT_TEMPERATURE -> "温度"
        Sensor.TYPE_STEP_COUNTER -> "计步"
        Sensor.TYPE_STEP_DETECTOR -> "步伐"
        Sensor.TYPE_HEART_RATE -> "心率"
        Sensor.TYPE_GAME_ROTATION_VECTOR -> "游戏旋转"
        Sensor.TYPE_SIGNIFICANT_MOTION -> "显著运动"
        Sensor.TYPE_ORIENTATION -> "方向"
        else -> "其它"
    }

    companion object {
        private const val FLUSH_MS = 150L
    }
}
