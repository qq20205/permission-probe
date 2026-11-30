package org.doubao.probe

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build

/**
 * 运行时权限清单集中管理：权限面板与主界面的「权限指纹」共用同一份。
 */
object Perms {

    fun target(): List<String> {
        val list = mutableListOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_CALENDAR,
            Manifest.permission.BODY_SENSORS,
            Manifest.permission.READ_PHONE_STATE
        )

        if (Build.VERSION.SDK_INT >= 33) {
            list.add(Manifest.permission.READ_MEDIA_IMAGES)
            list.add(Manifest.permission.READ_MEDIA_VIDEO)
            list.add(Manifest.permission.READ_MEDIA_AUDIO)
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            list.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            // Android 7~9 拍完照写 MediaStore 仍然需要写权限
            if (Build.VERSION.SDK_INT <= 28) {
                list.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }

        if (Build.VERSION.SDK_INT >= 31) {
            list.add(Manifest.permission.BLUETOOTH_SCAN)
            list.add(Manifest.permission.BLUETOOTH_CONNECT)
        }

        if (Build.VERSION.SDK_INT >= 29) {
            list.add(Manifest.permission.ACTIVITY_RECOGNITION)
        }
        return list
    }

    fun granted(ctx: Context, p: String): Boolean =
        ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    /** 授权状态指纹，用来判断从系统设置返回后是否需要重新扫描 */
    fun fingerprint(ctx: Context): String =
        target().joinToString("|") { if (granted(ctx, it)) "1" else "0" }

    fun grantedCount(ctx: Context): Int = target().count { granted(ctx, it) }

    // ---- 记录「是否已经弹过申请框」，用于区分「待申请」与「已拒绝」 ----

    private const val PREF = "probe_perms"
    private const val KEY_ASKED = "asked"

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun hasAsked(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ASKED, false)

    fun markAsked(ctx: Context) {
        prefs(ctx).edit().putBoolean(KEY_ASKED, true).apply()
    }
}
