package org.doubao.probe

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.view.View
import android.widget.LinearLayout

/**
 * 用 SAF（存储访问框架）演示「读文件夹」与「读文件」，
 * 不依赖任何存储权限，Android 4.4 起全版本可用。
 */
class FilePanel(private val a: MainActivity) : ProbeSection {

    private val card = Ui.card(a, "⑥ 文件夹与文件", "通过系统文件选择器读取目录内容、打开并读取文本，无需存储权限")
    private val body = Ui.body(a)
    private val status = Ui.muted(a, "尚未选择目录")
    private val listBox = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
    private val treeButton = Ui.button(a, "选择文件夹", true)
    private val fileButton = Ui.button(a, "打开文件")

    private var treeUri: Uri? = null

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
            if (resultCode == android.app.Activity.RESULT_OK && data?.data != null) {
                val uri = data.data!!
                try {
                    a.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (e: Exception) {
                }
                treeUri = uri
                listTree(uri)
            }
        }

        a.registerResultHandler(REQ_FILE) { resultCode, data ->
            if (resultCode == android.app.Activity.RESULT_OK && data?.data != null) {
                readFile(data.data!!)
            }
        }
    }

    override fun view(): View = card

    private fun pickTree() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        i.addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
        )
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
        val docId = try {
            DocumentsContract.getTreeDocumentId(uri)
        } catch (e: Exception) {
            status.text = "不是有效目录 URI：" + e.message
            return
        }
        val childrenUri = try {
            DocumentsContract.buildChildDocumentsUriUsingTree(uri, docId)
        } catch (e: Exception) {
            status.text = "构建子项 URI 失败：" + e.message
            return
        }

        status.text = "目录已授权：$uri"

        val proj = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        var dirs = 0
        var files = 0
        try {
            a.contentResolver.query(childrenUri, proj, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0) ?: "(无名)"
                    val mime = c.getString(1) ?: ""
                    val size = c.getLong(2)
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    if (isDir) dirs++ else files++

                    val row = LinearLayout(a)
                    row.orientation = LinearLayout.HORIZONTAL
                    row.setPadding(0, Ui.dp(a, 3f), 0, Ui.dp(a, 3f))
                    row.addView(
                        Ui.label(
                            a,
                            (if (isDir) "📁 " else "📄 ") + name,
                            11.5f,
                            if (isDir) Ui.ACCENT else Ui.TEXT,
                            false
                        )
                    )
                    listBox.addView(row)

                    if (listBox.childCount > 60) break
                }
            }
            status.text = status.text.toString() + "\n子目录 $dirs 个 · 文件 $files 个"
        } catch (e: Exception) {
            status.text = "读取目录失败：" + (e.message ?: e.javaClass.simpleName)
        }
    }

    private fun readFile(uri: Uri) {
        listBox.removeAllViews()
        val sb = StringBuilder()
        try {
            a.contentResolver.openInputStream(uri)?.use { ins ->
                val head = ByteArray(4096)
                val n = ins.read(head)
                if (n > 0) sb.append(String(head, 0, n, Charsets.UTF_8))
            }
        } catch (e: Exception) {
            status.text = "读取失败：" + (e.message ?: e.javaClass.simpleName)
            return
        }

        status.text = "已读取文件（最多 4096 字节）："
        val tv = Ui.mono(a, sb.toString().take(2000), 10.5f)
        tv.setPadding(0, Ui.dp(a, 6f), 0, 0)
        listBox.addView(tv)
    }

    override fun refresh() {
        treeButton.text = if (treeUri == null) "选择文件夹" else "重新选择文件夹"
        if (treeUri != null && listBox.childCount == 0) listTree(treeUri!!)
    }

    companion object {
        const val REQ_TREE = 2001
        const val REQ_FILE = 2002
    }
}
