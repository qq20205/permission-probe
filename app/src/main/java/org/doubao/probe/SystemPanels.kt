package org.doubao.probe

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.VibrationEffect
import android.os.Vibrator
import android.telephony.TelephonyManager
import android.view.View
import android.widget.LinearLayout
import java.net.Inet4Address
import java.net.Inet6Address
import java.util.Locale

class DevicePanel(private val a: MainActivity) : ProbeSection {

    private val card = Ui.card(a, "⑬ 设备与硬件信息", "系统版本、屏幕、电池、存储、运营商、硬件特性")
    private val body = Ui.body(a)
    private val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
    private val btnVibrate = Ui.button(a, "振动一下")

    init {
        body.addView(box)
        btnVibrate.setOnClickListener { vibrate() }
        body.addView(btnVibrate)
        card.addView(body)
    }

    override fun view(): View = card

    private fun add(k: String, v: String) {
        box.addView(Ui.kv(a, k, v))
    }

    override fun refresh() {
        box.removeAllViews()

        add("厂商/型号", "${Build.MANUFACTURER} ${Build.MODEL}")
        add("品牌/设备", "${Build.BRAND} / ${Build.DEVICE}")
        add("Android", "${Build.VERSION.RELEASE}  API ${Build.VERSION.SDK_INT}")
        add("ABI", Build.SUPPORTED_ABIS.joinToString(", "))
        add("内核", System.getProperty("os.version") ?: "-")

        val dm = a.resources.displayMetrics
        add(
            "屏幕",
            "${dm.widthPixels}×${dm.heightPixels} @ ${dm.densityDpi}dpi (${String.format(Locale.US, "%.2f", dm.density)}x)"
        )

        // 存储
        try {
            val stat = StatFs(Environment.getDataDirectory().absolutePath)
            val total = stat.blockCountLong * stat.blockSizeLong
            val free = stat.availableBlocksLong * stat.blockSizeLong
            add(
                "内部存储",
                "可用 ${MediaUtil.humanSize(free)} / 共 ${MediaUtil.humanSize(total)}"
            )
        } catch (e: Exception) {
        }

        // 电池
        val bm = a.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        if (bm != null) {
            add("电量", bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).toString() + "%")
        }
        try {
            val filter = a.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val temp = filter?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
            val volt = filter?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
            val status = filter?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            add(
                "电池状态",
                (if (charging) "充电中" else "未充电") +
                    " · ${String.format(Locale.US, "%.1f", temp / 10f)}°C · ${volt}mV"
            )
        } catch (e: Exception) {
        }

        // 电话
        if (Perms.granted(a, Manifest.permission.READ_PHONE_STATE)) {
            val tm = a.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            try {
                add("运营商", tm?.networkOperatorName ?: "-")
                add("SIM 状态", simState(tm?.simState ?: -1))
                add("网络类型", networkType(tm?.dataNetworkType ?: 0))
            } catch (e: Exception) {
                add("电话信息", "读取异常：" + (e.message ?: "-"))
            }
        } else {
            add("电话信息", "未授予 READ_PHONE_STATE")
        }

        // 硬件特性
        val pm = a.packageManager
        val features = listOf(
            "android.hardware.camera" to "相机",
            "android.hardware.camera.flash" to "闪光灯",
            "android.hardware.microphone" to "麦克风",
            "android.hardware.bluetooth" to "蓝牙",
            "android.hardware.location.gps" to "GPS",
            "android.hardware.sensor.accelerometer" to "加速度计",
            "android.hardware.sensor.gyroscope" to "陀螺仪",
            "android.hardware.sensor.compass" to "指南针",
            "android.hardware.sensor.proximity" to "距离感应",
            "android.hardware.sensor.light" to "光线感应",
            "android.hardware.sensor.stepcounter" to "计步器",
            "android.hardware.sensor.heartrate" to "心率",
            "android.hardware.nfc" to "NFC",
            "android.hardware.telephony" to "通话",
            "android.hardware.wifi" to "WiFi"
        )
        val exists = LinearLayout(a)
        exists.orientation = LinearLayout.VERTICAL
        exists.setPadding(0, Ui.dp(a, 6f), 0, 0)
        features.forEach { (f, name) ->
            val has = pm.hasSystemFeature(f)
            exists.addView(
                Ui.label(
                    a,
                    (if (has) "✓ " else "✗ ") + name,
                    11f,
                    if (has) Ui.OK else Ui.MUTED,
                    false
                )
            )
        }
        box.addView(exists)
    }

    private fun vibrate() {
        try {
            val v = a.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (v == null) return
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(300)
            }
        } catch (e: Exception) {
        }
    }

    private fun simState(s: Int): String = when (s) {
        TelephonyManager.SIM_STATE_ABSENT -> "无 SIM 卡"
        TelephonyManager.SIM_STATE_READY -> "就绪"
        TelephonyManager.SIM_STATE_PIN_REQUIRED -> "需要 PIN"
        TelephonyManager.SIM_STATE_PUK_REQUIRED -> "需要 PUK"
        TelephonyManager.SIM_STATE_NETWORK_LOCKED -> "网络锁定"
        else -> "状态码 $s"
    }

    private fun networkType(t: Int): String = when (t) {
        TelephonyManager.NETWORK_TYPE_GPRS, TelephonyManager.NETWORK_TYPE_EDGE -> "2G"
        TelephonyManager.NETWORK_TYPE_UMTS, TelephonyManager.NETWORK_TYPE_HSDPA,
        TelephonyManager.NETWORK_TYPE_HSUPA, TelephonyManager.NETWORK_TYPE_HSPA -> "3G"
        TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
        TelephonyManager.NETWORK_TYPE_NR -> "5G NR"
        else -> "类型码 $t"
    }
}

class NetworkPanel(private val a: MainActivity) : ProbeSection {

    private val card = Ui.card(a, "⑭ 网络与蓝牙", "当前网络类型、IPv4/IPv6、蓝牙开关与名称")
    private val body = Ui.body(a)
    private val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

    init {
        body.addView(box)
        card.addView(body)
    }

    override fun view(): View = card

    private fun add(k: String, v: String) {
        box.addView(Ui.kv(a, k, v))
    }

    override fun refresh() {
        box.removeAllViews()
        val cm = a.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

        val caps: NetworkCapabilities? = try {
            cm?.getNetworkCapabilities(cm.activeNetwork)
        } catch (e: Exception) {
            null
        }
        add("网络", transportText(caps))
        add(
            "计费",
            if (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true) "不计费" else "可能计费"
        )
        add(
            "已验证",
            if (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true) "是" else "否"
        )

        val link: LinkProperties? = try {
            cm?.getLinkProperties(cm.activeNetwork)
        } catch (e: Exception) {
            null
        }
        val ips = link?.linkAddresses?.map { it.address }
        val v4 = ips?.filterIsInstance<Inet4Address>()?.mapNotNull { it.hostAddress }?.joinToString(", ")
        val v6 = ips?.filterIsInstance<Inet6Address>()?.mapNotNull { it.hostAddress }?.joinToString(", ")
        add("IPv4", if (!v4.isNullOrEmpty()) v4 else "无")
        add("IPv6", if (!v6.isNullOrEmpty()) v6 else "无")
        add("接口", link?.interfaceName ?: "-")

        refreshBluetooth()
    }

    private fun refreshBluetooth() {
        val bt = try {
            val bm = a.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            bm?.adapter
        } catch (e: Exception) {
            null
        }
        if (bt == null) {
            add("蓝牙", "本机无蓝牙适配器")
            return
        }
        if (Build.VERSION.SDK_INT >= 31 && !Perms.granted(a, Manifest.permission.BLUETOOTH_CONNECT)) {
            add("蓝牙", "已存在，但缺 BLUETOOTH_CONNECT，无法读名称/开关状态")
            return
        }
        try {
            add("蓝牙", "${bt.name ?: "(未命名)"} · " + (if (bt.isEnabled) "已开启" else "已关闭"))
            add("蓝牙地址", bt.address ?: "-")
        } catch (e: SecurityException) {
            add("蓝牙", "无 BLUETOOTH_CONNECT 权限")
        } catch (e: Exception) {
            add("蓝牙", "读取异常：" + (e.message ?: "-"))
        }
    }

    private fun transportText(c: NetworkCapabilities?): String {
        if (c == null) return "无活动网络"
        val parts = mutableListOf<String>()
        if (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) parts.add("WiFi")
        if (c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) parts.add("蜂窝")
        if (c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) parts.add("以太网")
        if (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) parts.add("VPN")
        if (c.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) parts.add("蓝牙")
        return if (parts.isEmpty()) "其它" else parts.joinToString(" + ")
    }
}
