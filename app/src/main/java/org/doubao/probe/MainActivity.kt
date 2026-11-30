package org.doubao.probe

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var container: LinearLayout
    private val sections = mutableListOf<ProbeSection>()
    private val resultHandlers = HashMap<Int, (Int, Intent?) -> Unit>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.parseColor(Ui.BG))

        root.addView(buildHeader())

        val scroll = ScrollView(this)
        scroll.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        )
        scroll.isFillViewport = true

        container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        container.setPadding(Ui.dp(this, 12f), Ui.dp(this, 4f), Ui.dp(this, 12f), Ui.dp(this, 28f))
        scroll.addView(container)
        root.addView(scroll)
        setContentView(root)

        sections.add(PermissionPanel(this))
        sections.add(SensorPanel(this))
        sections.add(ImagePanel(this))
        sections.add(VideoPanel(this))
        sections.add(AudioPanel(this))
        sections.add(FilePanel(this))
        sections.add(CameraPanel(this))
        sections.add(RecorderPanel(this))
        sections.add(LocationPanel(this))
        sections.add(ContactsPanel(this))
        sections.add(CalendarPanel(this))
        sections.add(NotificationPanel(this))
        sections.add(DevicePanel(this))
        sections.add(NetworkPanel(this))

        sections.forEach { container.addView(it.view()) }
        sections.forEach { it.refresh() }
    }

    private fun buildHeader(): LinearLayout {
        val head = LinearLayout(this)
        head.orientation = LinearLayout.VERTICAL
        head.setPadding(Ui.dp(this, 16f), Ui.dp(this, 20f), Ui.dp(this, 16f), Ui.dp(this, 12f))
        head.background = Ui.rounded("#141821", 0f, this)

        val title = TextView(this)
        title.text = "权限侦探"
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        title.setTextColor(Color.parseColor(Ui.TEXT))
        title.setTypeface(Typeface.DEFAULT_BOLD)
        head.addView(title)

        val sub = Ui.muted(this, "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}", 11.5f)
        sub.setPadding(0, Ui.dp(this, 4f), 0, 0)
        head.addView(sub)

        val tip = Ui.muted(this, "把设备上的权限、传感器、媒体库、文件、相机、录音、定位、通讯录、日历都实际跑一遍", 11f)
        tip.setPadding(0, Ui.dp(this, 6f), 0, 0)
        head.addView(tip)
        return head
    }

    fun registerResultHandler(code: Int, handler: (Int, Intent?) -> Unit) {
        resultHandlers[code] = handler
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        resultHandlers[requestCode]?.invoke(resultCode, data)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        sections.forEach { it.refresh() }
    }

    override fun onResume() {
        super.onResume()
        sections.forEach { it.onResume() }
    }

    override fun onPause() {
        super.onPause()
        sections.forEach { it.onPause() }
    }

    companion object {
        const val REQ_PERMISSIONS = 1001
    }
}
