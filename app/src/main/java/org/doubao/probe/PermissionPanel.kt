package org.doubao.probe

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

class PermissionPanel(private val a: MainActivity) : ProbeSection {

    private val card = Ui.card(a, "① 权限中心", "一次性申请全部运行时权限，并逐条显示授予状态")
    private val body = Ui.body(a)
    private val rows = LinearLayout(a)
    private val summary = Ui.muted(a, "")
    private val buttons = Ui.buttonRow(a)

    private val btnAll: android.widget.Button
    private val btnSettings: android.widget.Button

    init {
        rows.orientation = LinearLayout.VERTICAL

        body.addView(summary)
        body.addView(rows)

        btnAll = Ui.button(a, "申请全部权限", true)
        btnAll.setOnClickListener { requestAll() }
        buttons.addView(btnAll)

        btnSettings = Ui.button(a, "打开系统设置")
        btnSettings.setOnClickListener {
            val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            i.data = Uri.parse("package:" + a.packageName)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                a.startActivity(i)
            } catch (e: Exception) {
                log("无法打开系统设置: ${e.message}")
            }
        }
        buttons.addView(btnSettings)

        body.addView(buttons)
        val note = Ui.muted(a, "提示：Android 13+ 用的是「媒体细分权限」，不再要求全盘存储权限；Android 6~12 会申请读取外部存储。", 10.5f)
        note.setPadding(0, Ui.dp(a, 8f), 0, 0)
        body.addView(note)

        card.addView(body)
    }

    private fun log(s: String) {
        summary.text = s
    }

    override fun view(): View = card

    /** 需要运行时申请的权限清单，按系统版本自动裁剪 */
    private fun targetPermissions(): List<String> {
        val list = mutableListOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_CALENDAR,
            Manifest.permission.BODY_SENSORS,
            Manifest.permission.READ_PHONE_STATE
        )

        if (Build.VERSION.SDK_INT >= 33) {
            list.add(Manifest.permission.READ_MEDIA_IMAGES)
            list.add(Manifest.permission.READ_MEDIA_VIDEO)
            list.add(Manifest.permission.READ_MEDIA_AUDIO)
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            list.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        if (Build.VERSION.SDK_INT >= 31) {
            list.add(Manifest.permission.BLUETOOTH_SCAN)
            list.add(Manifest.permission.BLUETOOTH_CONNECT)
        }

        if (Build.VERSION.SDK_INT >= 29) {
            list.add(Manifest.permission.ACTIVITY_RECOGNITION)
        }
        return list
    }

    private fun requestAll() {
        val missing = targetPermissions().filter {
            a.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            log("全部权限都已授予，可直接使用下面各个探测卡片。")
            return
        }
        log("正在申请 ${missing.size} 项权限…")
        a.requestPermissions(missing.toTypedArray(), MainActivity.REQ_PERMISSIONS)
    }

    override fun refresh() {
        rows.removeAllViews()
        val perms = targetPermissions()
        var granted = 0

        perms.forEach { p ->
            val ok = a.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
            if (ok) granted++

            val row = LinearLayout(a)
            row.orientation = LinearLayout.HORIZONTAL
            row.setPadding(0, Ui.dp(a, 4f), 0, Ui.dp(a, 4f))

            val name = Ui.label(a, shortName(p), 12f, Ui.TEXT, false)
            name.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)

            val state = Ui.label(
                a,
                if (ok) "已授予" else "未授予",
                11.5f,
                if (ok) Ui.OK else Ui.BAD,
                true
            )
            row.addView(name)
            row.addView(state)

            if (!ok && Build.VERSION.SDK_INT >= 23) {
                val permanent = !a.shouldShowRequestPermissionRationale(p)
                if (permanent) state.text = "已拒绝"
            }
            rows.addView(row)
        }

        summary.text = "已授予 $granted / ${perms.size} 项运行时权限"
        summary.setTextColor(
            android.graphics.Color.parseColor(if (granted == perms.size) Ui.OK else Ui.WARN)
        )

        btnAll.text = if (granted == perms.size) "已全部授予" else "申请全部权限"
    }

    private fun shortName(p: String): String = p.substringAfterLast('.')
}
