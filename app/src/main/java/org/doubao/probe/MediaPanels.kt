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
import android.widget.ImageView
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object MediaUtil {

    fun imagePerm(): String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun videoPerm(): String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun audioPerm(): String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun has(ctx: Context, perm: String): Boolean =
        ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED

    /** 只在后台线程调用 */
    fun thumb(ctx: Context, uri: Uri, px: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                return ctx.contentResolver.loadThumbnail(uri, Size(px, px), null)
            } catch (e: Exception) {
                // 部分 URI 不支持缩略图，回退到原图采样解码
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

/** 一条媒体记录（在后台线程组装，缩略图也已解码好） */
data class MediaRow(
    val title: String,
    val meta: String,
    val thumb: Bitmap? = null
)

data class MediaResult(
    val total: Int,
    val rows: List<MediaRow>,
    val costMs: Long = 0
)

/**
 * 媒体类面板骨架：查询与解码全部在后台线程完成，主线程只负责渲染。
 */
abstract class BaseMediaPanel(
    protected val a: MainActivity,
    title: String,
    sub: String,
    private val permProvider: () -> String
) : ProbeSection {

    protected val card = Ui.card(a, title, sub)
    protected val body = Ui.body(a)
    protected val status = Ui.muted(a, "等待扫描…")
    protected val listBox = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

    init {
        body.addView(status)
        body.addView(listBox)
        card.addView(body)
    }

    override fun view(): View = card

    override fun refresh() {
        listBox.removeAllViews()
        val perm = permProvider()
        if (!MediaUtil.has(a, perm)) {
            status.text = "缺少 $perm，请先在上方「权限中心」申请"
            status.setTextColor(android.graphics.Color.parseColor(Ui.WARN))
            return
        }

        status.setTextColor(android.graphics.Color.parseColor(Ui.MUTED))
        status.text = "扫描中…（后台线程）"

        Bg.io({ load() }) { result ->
            result.onSuccess { render(it) }
            result.onFailure { e ->
                status.text = "查询失败：" + (e.message ?: e.javaClass.simpleName)
                status.setTextColor(android.graphics.Color.parseColor(Ui.BAD))
            }
        }
    }

    /** 在后台线程执行 */
    protected abstract fun load(): MediaResult

    protected abstract fun headline(total: Int): String

    private fun render(r: MediaResult) {
        status.setTextColor(android.graphics.Color.parseColor(Ui.TEXT))
        status.text = headline(r.total) + " · 查询 ${r.costMs}ms"
        if (r.rows.isEmpty()) {
            val empty = Ui.muted(a, "没有找到内容")
            empty.setPadding(0, Ui.dp(a, 6f), 0, 0)
            listBox.addView(empty)
            return
        }
        r.rows.forEach { row ->
            val box = LinearLayout(a)
            box.orientation = LinearLayout.VERTICAL
            box.setPadding(0, Ui.dp(a, 6f), 0, 0)
            box.addView(Ui.label(a, row.title, 12f, Ui.TEXT, false))
            box.addView(Ui.muted(a, row.meta, 10.5f))
            if (row.thumb != null) {
                val iv = ImageView(a)
                iv.setImageBitmap(row.thumb)
                iv.scaleType = ImageView.ScaleType.CENTER_CROP
                iv.background = Ui.rounded(Ui.CARD2, 8f, a)
                val lp = LinearLayout.LayoutParams(Ui.dp(a, 104f), Ui.dp(a, 104f))
                lp.topMargin = Ui.dp(a, 6f)
                iv.layoutParams = lp
                box.addView(iv)
            }
            listBox.addView(box)
        }
    }
}

class ImagePanel(a: MainActivity) :
    BaseMediaPanel(a, "③ 图片库", "MediaStore 扫描图片，缩略图后台解码", { MediaUtil.imagePerm() }) {

    override fun headline(total: Int) = "共 $total 张图片"

    override fun load(): MediaResult {
        val t0 = System.currentTimeMillis()
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT
        )
        val rows = ArrayList<MediaRow>()
        var total = 0
        a.contentResolver.query(uri, proj, null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC")?.use { c ->
            total = c.count
            var i = 0
            while (c.moveToNext() && i < 6) {
                val id = c.getLong(0)
                val name = c.getString(1) ?: "(无名)"
                val size = c.getLong(2)
                val added = c.getLong(3) * 1000
                val w = c.getInt(4)
                val h = c.getInt(5)
                val bmp = MediaUtil.thumb(a, ContentUris.withAppendedId(uri, id), Ui.dp(a, 104f))
                val dim = if (w > 0 && h > 0) "${w}×${h}" else "尺寸未知"
                rows.add(MediaRow(name, "$dim · ${MediaUtil.humanSize(size)} · ${MediaUtil.dateOf(added)}", bmp))
                i++
            }
        }
        return MediaResult(total, rows, System.currentTimeMillis() - t0)
    }
}

class VideoPanel(a: MainActivity) :
    BaseMediaPanel(a, "④ 视频库", "MediaStore 扫描视频，统计时长与分辨率", { MediaUtil.videoPerm() }) {

    override fun headline(total: Int) = "共 $total 个视频"

    override fun load(): MediaResult {
        val t0 = System.currentTimeMillis()
        val uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT
        )
        val rows = ArrayList<MediaRow>()
        var total = 0
        a.contentResolver.query(uri, proj, null, null, "${MediaStore.Video.Media.DATE_ADDED} DESC")?.use { c ->
            total = c.count
            var i = 0
            while (c.moveToNext() && i < 10) {
                val name = c.getString(1) ?: "(无名)"
                val dur = c.getLong(2)
                val size = c.getLong(3)
                val w = c.getInt(4)
                val h = c.getInt(5)
                rows.add(MediaRow(name, "${MediaUtil.humanDuration(dur)} · ${w}×${h} · ${MediaUtil.humanSize(size)}"))
                i++
            }
        }
        return MediaResult(total, rows, System.currentTimeMillis() - t0)
    }
}

class AudioPanel(a: MainActivity) :
    BaseMediaPanel(a, "⑤ 音乐库", "MediaStore 扫描音频，统计艺术家与时长", { MediaUtil.audioPerm() }) {

    override fun headline(total: Int) = "共 $total 首音乐"

    override fun load(): MediaResult {
        val t0 = System.currentTimeMillis()
        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE
        )
        val rows = ArrayList<MediaRow>()
        var total = 0
        a.contentResolver.query(
            uri, proj,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        )?.use { c ->
            total = c.count
            var i = 0
            while (c.moveToNext() && i < 12) {
                val title = c.getString(1) ?: "(无名)"
                val artist = c.getString(2) ?: "未知艺术家"
                val dur = c.getLong(3)
                val size = c.getLong(4)
                rows.add(MediaRow(title, "$artist · ${MediaUtil.humanDuration(dur)} · ${MediaUtil.humanSize(size)}"))
                i++
            }
        }
        return MediaResult(total, rows, System.currentTimeMillis() - t0)
    }
}
