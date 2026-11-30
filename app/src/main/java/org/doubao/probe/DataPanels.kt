package org.doubao.probe

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.view.View
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ContactsPanel(private val a: MainActivity) : ProbeSection {

    private val card = Ui.card(a, "⑩ 通讯录", "读取前 10 条联系人与手机号（号码打码）")
    private val body = Ui.body(a)
    private val status = Ui.muted(a, "等待读取…")
    private val listBox = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

    init {
        body.addView(status)
        body.addView(listBox)
        card.addView(body)
    }

    override fun view(): View = card

    override fun refresh() {
        listBox.removeAllViews()
        if (!Perms.granted(a, Manifest.permission.READ_CONTACTS)) {
            status.text = "缺少 READ_CONTACTS，请先在权限中心申请"
            status.setTextColor(android.graphics.Color.parseColor(Ui.WARN))
            return
        }
        status.setTextColor(android.graphics.Color.parseColor(Ui.MUTED))
        status.text = "读取中…（后台线程）"

        Bg.io({ load() }) { result ->
            result.onSuccess { rows ->
                status.setTextColor(android.graphics.Color.parseColor(Ui.TEXT))
                status.text = "共 " + rows.first + " 条联系人记录"
                rows.second.forEach { (name, number) ->
                    listBox.addView(Ui.kv(a, name.take(8), number))
                }
            }
            result.onFailure { e ->
                status.setTextColor(android.graphics.Color.parseColor(Ui.BAD))
                status.text = "读取失败：" + (e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /** 返回 (总数, 前 10 条) */
    private fun load(): Pair<Int, List<Pair<String, String>>> {
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val proj = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val out = ArrayList<Pair<String, String>>()
        var total = 0
        a.contentResolver.query(uri, proj, null, null, null)?.use { c ->
            total = c.count
            var i = 0
            while (c.moveToNext() && i < 10) {
                out.add((c.getString(0) ?: "(无名)") to mask(c.getString(1) ?: ""))
                i++
            }
        }
        return total to out
    }

    private fun mask(n: String): String =
        if (n.length <= 4) n else n.substring(0, n.length - 4) + "****"
}

class CalendarPanel(private val a: MainActivity) : ProbeSection {

    private val card = Ui.card(a, "⑪ 日历", "读取最近的日历事件")
    private val body = Ui.body(a)
    private val status = Ui.muted(a, "等待读取…")
    private val listBox = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

    init {
        body.addView(status)
        body.addView(listBox)
        card.addView(body)
    }

    override fun view(): View = card

    override fun refresh() {
        listBox.removeAllViews()
        if (!Perms.granted(a, Manifest.permission.READ_CALENDAR)) {
            status.text = "缺少 READ_CALENDAR，请先在权限中心申请"
            status.setTextColor(android.graphics.Color.parseColor(Ui.WARN))
            return
        }
        status.setTextColor(android.graphics.Color.parseColor(Ui.MUTED))
        status.text = "读取中…（后台线程）"

        Bg.io({ load() }) { result ->
            result.onSuccess { r ->
                status.setTextColor(android.graphics.Color.parseColor(Ui.TEXT))
                status.text = "共 ${r.first} 个事件"
                if (r.second.isEmpty()) listBox.addView(Ui.muted(a, "没有读到事件（可能本机没有日历账号）"))
                r.second.forEach { line ->
                    val tv = Ui.label(a, line, 11.5f, Ui.TEXT, false)
                    tv.setPadding(0, Ui.dp(a, 3f), 0, 0)
                    listBox.addView(tv)
                }
            }
            result.onFailure { e ->
                status.setTextColor(android.graphics.Color.parseColor(Ui.BAD))
                status.text = "读取失败：" + (e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private fun load(): Pair<Int, List<String>> {
        val proj = arrayOf(
            CalendarContract.Events.TITLE,
            CalendarContract.Events.DTSTART
        )
        val out = ArrayList<String>()
        var total = 0
        a.contentResolver.query(
            CalendarContract.Events.CONTENT_URI, proj, null, null,
            CalendarContract.Events.DTSTART + " DESC"
        )?.use { c ->
            total = c.count
            var i = 0
            val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.US)
            while (c.moveToNext() && i < 8) {
                val title = c.getString(0) ?: "(无标题)"
                val start = c.getLong(1)
                out.add((if (start > 0) fmt.format(Date(start)) else "无时间") + "  " + title)
                i++
            }
        }
        return total to out
    }
}

class NotificationPanel(private val a: MainActivity) : ProbeSection {

    private val card = Ui.card(a, "⑫ 通知", "创建通知渠道并发一条测试通知")
    private val body = Ui.body(a)
    private val status = Ui.muted(a, "点下方按钮发送一条测试通知")
    private val btn = Ui.button(a, "发送测试通知", true)

    init {
        body.addView(status)
        body.addView(btn)
        card.addView(body)
        btn.setOnClickListener { notifyTest() }
    }

    override fun view(): View = card

    private fun granted(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            Perms.granted(a, Manifest.permission.POST_NOTIFICATIONS)

    private fun notifyTest() {
        if (!granted()) {
            status.text = "缺少 POST_NOTIFICATIONS，请先在权限中心申请"
            status.setTextColor(android.graphics.Color.parseColor(Ui.WARN))
            return
        }
        val nm = a.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "probe_channel"

        val builder = if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, "探测通知", NotificationManager.IMPORTANCE_DEFAULT)
            )
            Notification.Builder(a, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(a)
        }

        builder
            .setContentTitle("权限侦探")
            .setContentText("这是一条测试通知，说明通知链路正常。")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setAutoCancel(true)

        try {
            nm.notify(9001, builder.build())
            status.setTextColor(android.graphics.Color.parseColor(Ui.OK))
            status.text = "已发送测试通知，请下滑通知栏查看。"
        } catch (e: Exception) {
            status.text = "发送失败：" + (e.message ?: e.javaClass.simpleName)
        }
    }

    override fun refresh() {
        status.text = if (granted()) "通知权限已就绪，可发送测试通知。" else "尚未授予通知权限。"
        status.setTextColor(
            android.graphics.Color.parseColor(if (granted()) Ui.TEXT else Ui.WARN)
        )
    }
}
