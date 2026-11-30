package org.doubao.probe

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * 权限中心：三态展示（已授予 / 已拒绝 / 待申请），避免首次进入就把
 * 未申请过的权限误标成「已拒绝」。
 */
class PermissionPanel(private val a: MainActivity) : ProbeSection {

    private val card = Ui.card(a, "① 权限中心", "一次性申请全部运行时权限，并逐条显示授予状态")
    private val body = Ui.body(a)
    private val rows = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
    private val summary = Ui.muted(a, "")
    private val buttons = Ui.buttonRow(a)

    private val btnAll: Button
    private val btnSettings: Button

    init {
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
                summary.text = "无法打开系统设置: ${e.message}"
            }
        }
        buttons.addView(btnSettings)

        body.addView(buttons)

        val note = Ui.muted(
            a,
            "Android 13+ 使用媒体细分权限；Android 6~12 申请读取外部存储；Android 7~9 额外需要写权限才能保存相机照片。",
            10.5f
        )
        note.setPadding(0, Ui.dp(a, 8f), 0, 0)
        body.addView(note)

        card.addView(body)
    }

    override fun view(): View = card

    private fun requestAll() {
        val missing = Perms.target().filter { !Perms.granted(a, it) }
        if (missing.isEmpty()) {
            summary.text = "全部权限都已授予，可直接使用下面各个探测卡片。"
            return
        }
        Perms.markAsked(a)
        summary.text = "正在申请 ${missing.size} 项权限…"
        a.requestPermissions(missing.toTypedArray(), MainActivity.REQ_PERMISSIONS)
    }

    override fun refresh() {
        rows.removeAllViews()
        val perms = Perms.target()
        var granted = 0
        var denied = 0

        perms.forEach { p ->
            val ok = Perms.granted(a, p)
            if (ok) granted++

            val row = LinearLayout(a)
            row.orientation = LinearLayout.HORIZONTAL
            row.setPadding(0, Ui.dp(a, 4f), 0, Ui.dp(a, 4f))

            val name = Ui.label(a, shortName(p), 12f, Ui.TEXT, false)
            name.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            row.addView(name)

            val state = TextView(a)
            if (ok) {
                state.text = "已授予"
                state.setTextColor(android.graphics.Color.parseColor(Ui.OK))
            } else if (Perms.hasAsked(a) && !a.shouldShowRequestPermissionRationale(p)) {
                // 申请过、且不再允许弹框 → 用户明确拒绝（或被系统策略拒绝）
                state.text = "已拒绝"
                state.setTextColor(android.graphics.Color.parseColor(Ui.BAD))
                denied++
            } else {
                state.text = "待申请"
                state.setTextColor(android.graphics.Color.parseColor(Ui.WARN))
            }
            state.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11.5f)
            row.addView(state)

            rows.addView(row)
        }

        summary.text = "已授予 $granted / ${perms.size}" + if (denied > 0) " · 已拒绝 $denied" else ""
        summary.setTextColor(
            android.graphics.Color.parseColor(if (granted == perms.size) Ui.OK else Ui.WARN)
        )

        btnAll.text = if (granted == perms.size) "已全部授予" else "申请全部权限"
    }

    private fun shortName(p: String): String = p.substringAfterLast('.')
}
