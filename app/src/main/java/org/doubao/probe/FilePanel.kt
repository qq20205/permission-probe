package org.doubao.probe

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.view.View
import android.widget.LinearLayout

/**
 * SAF 读文件夹 / 读文件。
 *
 * 优化点：目录枚举放到后台线程（大目录如相册/下载夹上千条目时不再卡主线程），
 * 计数与展示分离，状态栏显示的是全量统计而不是「前 N 项」的局部数字。
 */
class FilePanel(private val a: MainActivity) : ProbeSection {

    private val card = Ui.card(a, "⑥ 文件夹与文件", "通过系统文件选择器读取目录内容、打开并读取文本，无需存储权限")
    private val body = Ui.body(a)
    private val status = Ui.muted(a, "尚未选择目录")
    private val listBox = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
    private val treeButton = Ui.button(a, "选择文件夹", true)
    private val fileButton = Ui.button(a, "打开文件")

    private var treeUri: Uri? = null

    private data class Entry(val name: String, val isDir: Boolean, val size: Long)

    private data class TreeResult(
        val dirs: Int,
        val files: Int,
        val entries: List<Entry>,
        val costMs: Long
    )

    init {
        body.addView(status)
        body.addView(listBox)

        val row = Ui.buttonRow(a)
        treeButton.setOnClickListener { pickTree() }
        fileButton.setOnClickListener { pickFile() }
        row.addView(treeButton)
        row.addView(fileButton)
        body.addView(row)

        card.addView(body)

        a.registerResultHandler(REQ_TREE) { resultCode, data ->
            if (resultCode == Activity.RESULT_OK && data?.data != null) {
                val uri = data.data!!
                try {
                    a.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (e: Exception) {
                }
                treeUri = uri
                listTree(uri)
            }
        }

        a.registerResultHandler(REQ_FILE) { resultCode, data ->
            if (resultCode == Activity.RESULT_OK && data?.data != null) {
                readFile(data.data!!)
            } else {
                status.text = "已取消选择文件"
            }
        }
    }

    override fun view(): View = card

    private fun pickTree() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        try {
            a.startActivityForResult(i, REQ_TREE)
        } catch (e: Exception) {
            status.text = "无法打开目录选择器：" + e.message
        }
    }

    private fun pickFile() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            a.startActivityForResult(i, REQ_FILE)
        } catch (e: Exception) {
            status.text = "无法打开文件选择器：" + e.message
        }
    }

    private fun listTree(uri: Uri) {
        listBox.removeAllViews()
        status.setTextColor(android.graphics.Color.parseColor(Ui.MUTED))
        status.text = "正在后台枚举目录…"

        Bg.io({ enumerate(uri) }) { result ->
            result.onSuccess { r ->
                status.setTextColor(android.graphics.Color.parseColor(Ui.TEXT))
                status.text = "子目录 ${r.dirs} 个 · 文件 ${r.files} 个 · 枚举 ${r.costMs}ms\n${shortUri(uri)}"
                render(r.entries)
            }
            result.onFailure { e ->
                status.setTextColor(android.graphics.Color.parseColor(Ui.BAD))
                status.text = "读取目录失败：" + (e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private fun shortUri(uri: Uri): String {
        val s = uri.toString()
        val idx = s.indexOf("tree/")
        return if (idx >= 0) s.substring(idx).take(64) + "…" else s.take(64)
    }

    /** 后台线程：遍历子项并全量统计 */
    private fun enumerate(uri: Uri): TreeResult {
        val t0 = System.currentTimeMillis()
        val docId = DocumentsContract.getTreeDocumentId(uri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(uri, docId)

        val proj = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )

        val entries = ArrayList<Entry>()
        var dirs = 0
        var files = 0

        a.contentResolver.query(childrenUri, proj, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0) ?: "(无名)"
                val mime = c.getString(1) ?: ""
                val size = c.getLong(2)
                val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                if (isDir) dirs++ else files++
                if (entries.size < MAX_SHOW) entries.add(Entry(name, isDir, size))
            }
        }
        return TreeResult(dirs, files, entries, System.currentTimeMillis() - t0)
    }

    private fun render(entries: List<Entry>) {
        listBox.removeAllViews()
        if (entries.isEmpty()) {
            listBox.addView(Ui.muted(a, "这个目录是空的"))
            return
        }
        entries.forEach { e ->
            val row = LinearLayout(a)
            row.orientation = LinearLayout.HORIZONTAL
            row.setPadding(0, Ui.dp(a, 3f), 0, Ui.dp(a, 3f))
            row.addView(
                Ui.label(
                    a,
                    (if (e.isDir) "📁 " else "📄 ") + e.name,
                    11.5f,
                    if (e.isDir) Ui.ACCENT else Ui.TEXT,
                    false
                )
            )
            if (!e.isDir && e.size > 0) {
                row.addView(Ui.muted(a, "  " + MediaUtil.humanSize(e.size), 10f))
            }
            listBox.addView(row)
        }
        if (entries.size >= MAX_SHOW) {
            val more = Ui.muted(a, "…仅展示前 $MAX_SHOW 项", 10f)
            more.setPadding(0, Ui.dp(a, 6f), 0, 0)
            listBox.addView(more)
        }
    }

    private fun readFile(uri: Uri) {
        listBox.removeAllViews()
        status.setTextColor(android.graphics.Color.parseColor(Ui.MUTED))
        status.text = "正在后台读取…"

        Bg.io({ readHead(uri) }) { result ->
            result.onSuccess { text ->
                status.setTextColor(android.graphics.Color.parseColor(Ui.TEXT))
                status.text = "已读取（最多 $READ_LIMIT 字节）："
                val tv = Ui.mono(a, text.take(3000), 10.5f)
                tv.setPadding(0, Ui.dp(a, 6f), 0, 0)
                listBox.addView(tv)
            }
            result.onFailure { e ->
                status.setTextColor(android.graphics.Color.parseColor(Ui.BAD))
                status.text = "读取失败：" + (e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private fun readHead(uri: Uri): String {
        val sb = StringBuilder()
        a.contentResolver.openInputStream(uri)?.use { ins ->
            val head = ByteArray(READ_LIMIT)
            val n = ins.read(head)
            if (n > 0) sb.append(String(head, 0, n, Charsets.UTF_8))
        }
        return sb.toString()
    }

    override fun refresh() {
        treeButton.text = if (treeUri == null) "选择文件夹" else "重新选择文件夹"
    }

    companion object {
        const val REQ_TREE = 2001
        const val REQ_FILE = 2002
        private const val MAX_SHOW = 60
        private const val READ_LIMIT = 4096
    }
}
