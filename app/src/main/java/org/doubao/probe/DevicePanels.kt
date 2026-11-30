package org.doubao.probe

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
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

    private val card = Ui.card(a, "⑦ 相机拍照", "建 MediaStore 输出 URI，调系统相机拍照后回读显示")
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
                pendingUri?.let { cleanup(it) }
                pendingUri = null
            }
        }
    }

    override fun view(): View = card

    /** Android 7~9 需要写权限才能真正写入 MediaStore */
    private fun canWrite(): Boolean =
        if (Build.VERSION.SDK_INT <= 28) Perms.granted(a, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        else true

    private fun shoot() {
        if (!Perms.granted(a, Manifest.permission.CAMERA)) {
            status.text = "缺少 CAMERA，请先在权限中心申请"
            status.setTextColor(android.graphics.Color.parseColor(Ui.WARN))
            return
        }
        if (!canWrite()) {
            status.text = "Android ${Build.VERSION.RELEASE} 上保存照片还需要 WRITE_EXTERNAL_STORAGE，请先在权限中心申请"
            status.setTextColor(android.graphics.Color.parseColor(Ui.WARN))
            return
        }

        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)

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

        intent.putExtra(MediaStore.EXTRA_OUTPUT, uri)
        intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            a.startActivityForResult(intent, REQ_CAMERA)
            status.setTextColor(android.graphics.Color.parseColor(Ui.TEXT))
            status.text = "已调起相机，拍完回来会自动加载…"
        } catch (e: Exception) {
            status.text = "相机不可用：" + (e.message ?: e.javaClass.simpleName)
            cleanup(uri)
        }
    }

    private fun show(uri: Uri) {
        Bg.io({
            val opts = BitmapFactory.Options()
            opts.inSampleSize = 2
            var bmp: Bitmap? = null
            a.contentResolver.openInputStream(uri)?.use { ins ->
                bmp = BitmapFactory.decodeStream(ins, null, opts)
            }
            bmp
        }) { result ->
            result.onSuccess { bmp ->
                if (bmp != null) {
                    preview.setImageBitmap(bmp)
                    status.setTextColor(android.graphics.Color.parseColor(Ui.OK))
                    status.text = "已拍下并读回：" + uri
                } else {
                    status.text = "读取照片失败（可能相机未真正写入文件）"
                }
            }
            result.onFailure { e ->
                status.text = "读取照片异常：" + (e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private fun cleanup(uri: Uri) {
        try {
            a.contentResolver.delete(uri, null, null)
        } catch (e: Exception) {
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
    private var player: MediaPlayer? = null
    private var recording = false
    private val handler = Handler(Looper.getMainLooper())

    private val stopTask = Runnable { stopAndPlay() }

    init {
        body.addView(status)
        body.addView(btn)
        card.addView(body)
        btn.setOnClickListener { start() }
    }

    override fun view(): View = card

    private fun start() {
        if (!Perms.granted(a, Manifest.permission.RECORD_AUDIO)) {
            status.text = "缺少 RECORD_AUDIO，请先在权限中心申请"
            status.setTextColor(android.graphics.Color.parseColor(Ui.WARN))
            return
        }
        if (recording) {
            status.text = "正在录音中，请等待 4 秒结束"
            return
        }
        stopPlayback()

        val f = File(a.cacheDir, "probe_record.m4a")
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
            releaseRecorder()
            return
        }

        recording = true
        btn.text = "录音中…"
        status.setTextColor(android.graphics.Color.parseColor(Ui.ACCENT))
        status.text = "录音中… 4 秒后自动停止"
        handler.postDelayed(stopTask, 4000)
    }

    private fun stopAndPlay() {
        recording = false
        btn.text = "录 4 秒并回放"
        try {
            recorder?.stop()
        } catch (e: Exception) {
        }
        releaseRecorder()

        val f = File(a.cacheDir, "probe_record.m4a")
        if (!f.exists() || f.length() == 0L) {
            status.text = "录音文件不存在或为空"
            return
        }
        status.text = "录音完成 ${MediaUtil.humanSize(f.length())}，正在回放…"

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

    private fun releaseRecorder() {
        try {
            recorder?.release()
        } catch (e: Exception) {
        }
        recorder = null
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
        handler.removeCallbacks(stopTask)
        if (recording) {
            recording = false
            try {
                recorder?.stop()
            } catch (e: Exception) {
            }
            releaseRecorder()
            btn.text = "录 4 秒并回放"
        }
        stopPlayback()
    }
}

class LocationPanel(private val a: MainActivity) : ProbeSection {

    private val card = Ui.card(a, "⑨ 定位", "读取各 Provider 缓存位置，并发起一次实时定位")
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
        Perms.granted(a, Manifest.permission.ACCESS_FINE_LOCATION) ||
            Perms.granted(a, Manifest.permission.ACCESS_COARSE_LOCATION)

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
        val gpsOn = try {
            m.isProviderEnabled(LocationManager.GPS_PROVIDER)
        } catch (e: Exception) {
            false
        }
        status.text = "定位服务：GPS " + (if (gpsOn) "已开启" else "已关闭")

        val providers = try {
            m.allProviders
        } catch (e: Exception) {
            emptyList<String>()
        }

        providers.forEach { p ->
            var last: Location? = null
            try {
                last = m.getLastKnownLocation(p)
            } catch (e: SecurityException) {
            } catch (e: Exception) {
            }
            val txt = if (last == null) "无缓存位置" else String.format(
                Locale.US, "%.6f, %.6f  ±%.0fm", last.latitude, last.longitude, last.accuracy
            )
            info.addView(Ui.kv(a, p, txt))
        }

        val provider = try {
            when {
                m.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                m.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> null
            }
        } catch (e: Exception) {
            null
        }

        if (provider == null) {
            status.text = status.text.toString() + "\nGPS 与网络定位都不可用，请到系统设置打开定位"
            return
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
            status.text = status.text.toString() + "\n已请求一次定位（$provider），等待中…"
        } catch (e: Exception) {
            status.text = status.text.toString() + "\n定位请求失败：" + (e.message ?: e.javaClass.simpleName)
        }
    }

    override fun refresh() {
        btn.text = if (hasPerm()) "重新读取位置" else "读取位置"
    }
}
