package org.doubao.probe

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import java.io.File
import java.util.Locale

class CameraPanel(private val a: MainActivity) : ProbeSection {

    private val card = Ui.card(a, "⑦ 相机拍照", "调起系统相机拍一张，再通过 MediaStore 读回来显示")
    private val body = Ui.body(a)
    private val status = Ui.muted(a, "点下方按钮调起相机")
    private val preview = ImageView(a)
    private val btn = Ui.button(a, "拍照并回读", true)

    private var pendingUri: Uri? = null

    init {
        preview.scaleType = ImageView.ScaleType.CENTER_INSIDE
        preview.background = Ui.rounded(Ui.CARD2, 10f, a)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 180f))
        lp.topMargin = Ui.dp(a, 8f)
        preview.layoutParams = lp

        body.addView(status)
        body.addView(preview)
        body.addView(btn)
        card.addView(body)

        btn.setOnClickListener { shoot() }

        a.registerResultHandler(REQ_CAMERA) { resultCode, data ->
            if (resultCode == android.app.Activity.RESULT_OK) {
                val u = pendingUri
                if (u != null) show(u) else status.text = "拍照结果为空（未拿到输出 URI）"
            } else {
                status.text = "已取消拍照"
            }
        }
    }

    override fun view(): View = card

    private fun shoot() {
        if (a.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            status.text = "缺少 CAMERA 权限，请先在权限中心申请"
            status.setTextColor(android.graphics.Color.parseColor(Ui.WARN))
            return
        }
        val values = ContentValues()
        values.put(MediaStore.Images.Media.DISPLAY_NAME, "probe_" + System.currentTimeMillis() + ".jpg")
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= 29) {
            values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PermissionProbe")
        }
        val uri = try {
            a.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        } catch (e: Exception) {
            status.text = "创建媒体记录失败：" + e.message
            return
        }

        if (uri == null) {
            status.text = "创建媒体记录失败（MediaStore 返回空）"
            return
        }
        pendingUri = uri

        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        intent.putExtra(MediaStore.EXTRA_OUTPUT, uri)
        intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            a.startActivityForResult(intent, REQ_CAMERA)
            status.setTextColor(android.graphics.Color.parseColor(Ui.TEXT))
            status.text = "已调起相机，拍完回来会自动加载…"
        } catch (e: Exception) {
            status.text = "相机不可用：" + (e.message ?: e.javaClass.simpleName)
        }
    }

    private fun show(uri: Uri) {
        try {
            val opts = BitmapFactory.Options()
            opts.inSampleSize = 2
            var bmp: Bitmap? = null
            a.contentResolver.openInputStream(uri)?.use { ins ->
                bmp = BitmapFactory.decodeStream(ins, null, opts)
            }
            if (bmp != null) {
                preview.setImageBitmap(bmp)
                status.setTextColor(android.graphics.Color.parseColor(Ui.OK))
                status.text = "已拍下并读回：" + uri
            } else {
                status.text = "读取照片失败"
            }
        } catch (e: Exception) {
            status.text = "读取照片异常：" + (e.message ?: e.javaClass.simpleName)
        }
    }

    companion object {
        const val REQ_CAMERA = 3001
    }
}

class RecorderPanel(private val a: MainActivity) : ProbeSection {

    private val card = Ui.card(a, "⑧ 麦克风录音", "录 4 秒音并立刻回放，验证 RECORD_AUDIO 与音频链路")
    private val body = Ui.body(a)
    private val status = Ui.muted(a, "点下方按钮开始录音")
    private val btn = Ui.button(a, "录 4 秒并回放", true)

    private var recorder: MediaRecorder? = null
    private var outFile: File? = null
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())

    init {
        body.addView(status)
        body.addView(btn)
        card.addView(body)
        btn.setOnClickListener { start() }
    }

    override fun view(): View = card

    private fun start() {
        if (a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            status.text = "缺少 RECORD_AUDIO 权限，请先在权限中心申请"
            status.setTextColor(android.graphics.Color.parseColor(Ui.WARN))
            return
        }
        stopPlayback()
        val f = File(a.cacheDir, "probe_record.m4a")
        outFile = f

        try {
            @Suppress("DEPRECATION")
            val r = MediaRecorder()
            recorder = r
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(44100)
            r.setAudioEncodingBitRate(128000)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
        } catch (e: Exception) {
            status.text = "启动录音失败：" + (e.message ?: e.javaClass.simpleName)
            return
        }

        status.setTextColor(android.graphics.Color.parseColor(Ui.ACCENT))
        status.text = "录音中… 4 秒后自动停止"
        handler.postDelayed({ stopAndPlay() }, 4000)
    }

    private fun stopAndPlay() {
        try {
            recorder?.stop()
        } catch (e: Exception) {
        }
        try {
            recorder?.release()
        } catch (e: Exception) {
        }
        recorder = null

        val f = outFile
        if (f == null || !f.exists()) {
            status.text = "录音文件不存在"
            return
        }
        status.text = "录音完成，${MediaUtil.humanSize(f.length())}，正在回放…"

        try {
            val mp = MediaPlayer()
            player = mp
            mp.setDataSource(f.absolutePath)
            mp.setOnCompletionListener {
                status.setTextColor(android.graphics.Color.parseColor(Ui.OK))
                status.text = "回放结束，录音链路正常"
            }
            mp.prepare()
            mp.start()
        } catch (e: Exception) {
            status.text = "回放失败：" + (e.message ?: e.javaClass.simpleName)
        }
    }

    private fun stopPlayback() {
        try {
            player?.stop()
        } catch (e: Exception) {
        }
        try {
            player?.release()
        } catch (e: Exception) {
        }
        player = null
    }

    override fun onPause() {
        stopPlayback()
    }
}

class LocationPanel(private val a: MainActivity) : ProbeSection {

    private val card = Ui.card(a, "⑨ 定位", "读取最后已知位置，并发起一次实时定位更新")
    private val body = Ui.body(a)
    private val status = Ui.muted(a, "点下方按钮读取位置")
    private val info = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
    private val btn = Ui.button(a, "读取位置", true)

    private val lm by lazy { a.getSystemService(Context.LOCATION_SERVICE) as? LocationManager }

    init {
        body.addView(status)
        body.addView(info)
        body.addView(btn)
        card.addView(body)
        btn.setOnClickListener { locate() }
    }

    override fun view(): View = card

    private fun hasPerm(): Boolean =
        a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            a.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun locate() {
        info.removeAllViews()
        if (!hasPerm()) {
            status.text = "缺少定位权限，请先在权限中心申请"
            status.setTextColor(android.graphics.Color.parseColor(Ui.WARN))
            return
        }
        val m = lm
        if (m == null) {
            status.text = "本机无 LocationManager"
            return
        }

        status.setTextColor(android.graphics.Color.parseColor(Ui.TEXT))
        status.text = "定位服务开关：" + (if (m.isProviderEnabled(LocationManager.GPS_PROVIDER)) "GPS 已开" else "GPS 关闭")

        val providers = m.allProviders
        providers.forEach { p ->
            var last: Location? = null
            try {
                last = m.getLastKnownLocation(p)
            } catch (e: SecurityException) {
            } catch (e: Exception) {
            }
            val txt = if (last == null) "无缓存位置" else
                String.format(Locale.US, "%.6f, %.6f  ±%.0fm", last.latitude, last.longitude, last.accuracy)
            info.addView(Ui.kv(a, p, txt))
        }

        val provider = if (m.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            LocationManager.GPS_PROVIDER
        } else {
            LocationManager.NETWORK_PROVIDER
        }

        try {
            @Suppress("DEPRECATION")
            m.requestSingleUpdate(provider, object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    info.addView(
                        Ui.kv(
                            a, "实时",
                            String.format(
                                Locale.US,
                                "%.6f, %.6f  ±%.1fm  海拔 %.0fm  速度 %.1fm/s",
                                location.latitude, location.longitude,
                                location.accuracy, location.altitude, location.speed
                            )
                        )
                    )
                    status.setTextColor(android.graphics.Color.parseColor(Ui.OK))
                    status.text = "已取得实时定位（$provider）"
                }

                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            }, Looper.getMainLooper())
            status.text = status.text.toString() + "\n已请求一次实时定位（$provider），等待中…"
        } catch (e: Exception) {
            status.text = status.text.toString() + "\n实时定位请求失败：" + (e.message ?: e.javaClass.simpleName)
        }
    }

    override fun refresh() {
        if (hasPerm()) btn.text = "重新读取位置"
    }
}
