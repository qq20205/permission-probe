package org.doubao.probe

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object MediaUtil {

    fun readPermission(): String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun hasPermission(ctx: Context): Boolean {
        val p = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    }

    fun hasPermission(ctx: Context, perm: String): Boolean =
        ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED

    fun thumb(ctx: Context, uri: Uri, px: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                return ctx.contentResolver.loadThumbnail(uri, Size(px, px), null)
            } catch (e: Exception) {
                // 部分 URI 不支持缩略图，回退到解码原图
            }
        }
        var bmp: Bitmap? = null
        try {
            val opts = BitmapFactory.Options()
            opts.inSampleSize = 4
            ctx.contentResolver.openInputStream(uri)?.use { ins ->
                bmp = BitmapFactory.decodeStream(ins, null, opts)
            }
        } catch (e: Exception) {
        }
        return bmp
    }

    fun humanSize(bytes: Long): String = when {
        bytes >= 1L shl 30 -> String.format(Locale.US, "%.2f GB", bytes / 1024.0 / 1024 / 1024)
        bytes >= 1L shl 20 -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024)
        bytes >= 1024 -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }

    fun humanDuration(ms: Long): String {
        val s = ms / 1000
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
    }

    fun dateOf(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(millis))
}

/** 媒体库三个面板的公共骨架 */
abstract class BaseMediaPanel(
    protected val a: MainActivity,
    title: String,
    sub: String
) : ProbeSection {

    protected val card = Ui.card(a, title, sub)
    protected val body = Ui.body(a)
    protected val status = Ui.muted(a, "等待查询…")
    protected val listBox = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

    init {
        body.addView(status)
        body.addView(listBox)
        card.addView(body)
    }

    override fun view(): View = card

    override fun refresh() {
        listBox.removeAllViews()
        if (!MediaUtil.hasPermission(a)) {
            status.text = "缺少媒体权限，请先在上方「权限中心」申请，或手动到系统设置授予。"
            status.setTextColor(android.graphics.Color.parseColor(Ui.WARN))
            return
        }
        status.setTextColor(android.graphics.Color.parseColor(Ui.TEXT))
        try {
            query()
        } catch (e: Exception) {
            status.text = "查询失败：" + (e.message ?: e.javaClass.simpleName)
            status.setTextColor(android.graphics.Color.parseColor(Ui.BAD))
        }
    }

    protected abstract fun query()

    protected fun addLine(title: String, sub: String) {
        val row = LinearLayout(a)
        row.orientation = LinearLayout.VERTICAL
        row.setPadding(0, Ui.dp(a, 5f), 0, 0)
        row.addView(Ui.label(a, title, 12f, Ui.TEXT, false))
        row.addView(Ui.muted(a, sub, 10.5f))
        listBox.addView(row)
    }
}

class ImagePanel(a: MainActivity) : BaseMediaPanel(a, "③ 图片库", "扫描 MediaStore 图片，统计数量并显示缩略图") {

    override fun query() {
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT
        )
        val c = a.contentResolver.query(uri, proj, null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC")
        val total = c?.count ?: 0
        status.text = "共 $total 张图片 · 展示最近的前几张"

        var i = 0
        c?.use { cur ->
            while (cur.moveToNext() && i < 6) {
                val id = cur.getLong(0)
                val name = cur.getString(1) ?: "(无名)"
                val size = cur.getLong(2)
                val added = cur.getLong(3) * 1000
                val w = cur.getInt(4)
                val h = cur.getInt(5)
                val itemUri = ContentUris.withAppendedId(uri, id)

                addLine(name, "${w}×${h} · ${MediaUtil.humanSize(size)} · ${MediaUtil.dateOf(added)}")

                val bmp = MediaUtil.thumb(a, itemUri, Ui.dp(a, 110f))
                if (bmp != null) {
                    val iv = ImageView(a)
                    iv.setImageBitmap(bmp)
                    iv.scaleType = ImageView.ScaleType.CENTER_CROP
                    iv.background = Ui.rounded(Ui.CARD2, 8f, a)
                    val lp = LinearLayout.LayoutParams(Ui.dp(a, 110f), Ui.dp(a, 110f))
                    lp.topMargin = Ui.dp(a, 4f)
                    lp.bottomMargin = Ui.dp(a, 4f)
                    iv.layoutParams = lp
                    listBox.addView(iv)
                }
                i++
            }
        }
        c?.close()
    }
}

class VideoPanel(a: MainActivity) : BaseMediaPanel(a, "④ 视频库", "扫描 MediaStore 视频，统计数量、时长与分辨率") {

    override fun query() {
        val uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT
        )
        val c = a.contentResolver.query(uri, proj, null, null, "${MediaStore.Video.Media.DATE_ADDED} DESC")
        val total = c?.count ?: 0
        status.text = "共 $total 个视频"

        var i = 0
        c?.use { cur ->
            while (cur.moveToNext() && i < 8) {
                val name = cur.getString(1) ?: "(无名)"
                val dur = cur.getLong(2)
                val size = cur.getLong(3)
                val w = cur.getInt(4)
                val h = cur.getInt(5)
                addLine(
                    name,
                    "${MediaUtil.humanDuration(dur)} · ${w}×${h} · ${MediaUtil.humanSize(size)}"
                )
                i++
            }
        }
        c?.close()
    }
}

class AudioPanel(a: MainActivity) : BaseMediaPanel(a, "⑤ 音乐库", "扫描 MediaStore 音频，统计数量、艺术家与时长") {

    override fun query() {
        val perm = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (!MediaUtil.hasPermission(a, perm)) {
            status.text = "缺少音频读取权限（READ_MEDIA_AUDIO / READ_EXTERNAL_STORAGE）"
            status.setTextColor(android.graphics.Color.parseColor(Ui.WARN))
            return
        }

        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE
        )
        val c = a.contentResolver.query(
            uri, proj,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        )
        val total = c?.count ?: 0
        status.text = "共 $total 首音乐"

        var i = 0
        c?.use { cur ->
            while (cur.moveToNext() && i < 10) {
                val title = cur.getString(1) ?: "(无名)"
                val artist = cur.getString(2) ?: "未知艺术家"
                val dur = cur.getLong(3)
                val size = cur.getLong(4)
                addLine(title, "$artist · ${MediaUtil.humanDuration(dur)} · ${MediaUtil.humanSize(size)}")
                i++
            }
        }
        c?.close()
    }
}
