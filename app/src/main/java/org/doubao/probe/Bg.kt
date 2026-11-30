package org.doubao.probe

import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

/**
 * 极简后台执行器：把 ContentResolver 查询、Bitmap 解码、文件枚举
 * 全部挪出主线程，结果回到主线程渲染，避免大图库导致的启动卡顿与 ANR。
 */
object Bg {

    private val pool = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())

    fun <T> io(task: () -> T, then: (Result<T>) -> Unit) {
        pool.execute {
            val r = runCatching(task)
            main.post { then(r) }
        }
    }

    fun ui(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }
}
