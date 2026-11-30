package com.mediahub.feature.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.util.Log
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * 播放器系统 UI 控制器（Phase Player UX：自动横屏 + 沉浸式系统栏）。
 *
 * 进入播放器保存原方向并应用播放态；退出恢复原方向与系统栏。
 * 由 DisposableEffect 生命周期兜底，不依赖"正常返回按钮"单一路径。
 *
 * 为后续 Overlay 预留 [showSystemBarsTemporarily]（当前 Android 系统栏默认隐藏，
 * 边缘滑动经 BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE 临时唤出，不常驻）。
 */
class PlayerSystemUiController(private val activity: Activity) {

    private var originalOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    private var originalConfigOrientation = Configuration.ORIENTATION_UNDEFINED
    private var originalKeepScreenOn = false
    private var entered = false

    fun enterPlayback(autoLandscape: Boolean, immersiveBars: Boolean) {
        if (entered) return
        entered = true
        // 保存进入播放器前的方向（用户可能原本就是横屏/反向横屏，退出不能强制竖屏）
        originalOrientation = activity.requestedOrientation
        originalConfigOrientation = activity.resources.configuration.orientation
        // 播放期间保持屏幕常亮（#104）：记录进入前状态，退出时按原值恢复。
        originalKeepScreenOn = activity.window.attributes.flags and
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Log.d("MediaHub/SYSUI", "enterPlayback originalOrientation=" + originalOrientation + " config=" + originalConfigOrientation)
        if (autoLandscape) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        if (immersiveBars) {
            WindowCompat.setDecorFitsSystemWindows(activity.window, false)
            controller().apply {
                hide(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    /** 临时唤出系统栏（后续 Overlay / 特殊交互预留；当前由边缘滑动 transient bars 覆盖）。 */
    fun showSystemBarsTemporarily() {
        if (!entered) return
        controller().show(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
    }

    fun exitPlayback() {
        if (!entered) return
        entered = false
        if (originalKeepScreenOn) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        controller().show(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
        WindowCompat.setDecorFitsSystemWindows(activity.window, true)
        val restoreOrientation = resolveRestoreOrientation()
        Log.d("MediaHub/SYSUI", "exitPlayback restoring requestedOrientation=" + restoreOrientation)
        activity.requestedOrientation = restoreOrientation
    }

    /**
     * 计算退出时恢复的方向。
     *
     * 手机沿用 P0 回归修复：非播放页面恒为竖屏，横屏只是播放器的临时租约；
     * MIUI 对动态方向不敏感，必须显式给 PORTRAIT。
     * 平板（sw600dp+）是例外：文件浏览等页面需要跟随系统方向，恢复为 UNSPECIFIED。
     */
    private fun resolveRestoreOrientation(): Int {
        if (activity.resources.configuration.smallestScreenWidthDp >= 600) {
            Log.d(
                "MediaHub/SYSUI",
                "exitPlayback restore=UNSPECIFIED (tablet, captured=" + originalOrientation +
                    ", config=" + originalConfigOrientation + ")",
            )
            return ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        // P0：手机上非播放页面恒为竖屏。旧实现的兜底分支用「进入播放器时的物理配置方向」，
        // 横持点播放会让首页在退出后停留横屏；捕获值仅用于诊断，不再参与决策。
        Log.d(
            "MediaHub/SYSUI",
            "exitPlayback restore=PORTRAIT (captured=" + originalOrientation +
                ", config=" + originalConfigOrientation + ")",
        )
        return ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    private fun controller(): WindowInsetsControllerCompat =
        WindowInsetsControllerCompat(activity.window, activity.window.decorView)
}

/** 从 Context 逐层解包出宿主 Activity（Compose 局部 Context 可能是 ContextWrapper）。 */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
