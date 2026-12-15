package com.riyadmondol2006.taskfern.dock

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.ui.graphics.toArgb
import com.riyadmondol2006.taskfern.data.prefs.DockSide
import com.riyadmondol2006.taskfern.data.prefs.SettingsRepository
import com.riyadmondol2006.taskfern.ui.dock.DockPanelActivity
import com.riyadmondol2006.taskfern.ui.theme.seed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Shows the optional dock handle at the screen edge while the user is in another app or on the home screen.
 *
 * There is no service behind it. A still window costs no processor time, and Android keeps a process that shows one
 * from being put to sleep, so the handle simply stays. After a reboot, an update or a force-stop it comes back the next
 * time the process starts (boot and updates start it). It hides inside Taskfern itself, and in landscape on phones,
 * where videos and games use the edges.
 *
 * Main thread only, except [start].
 */
class EdgeDock(private val app: Application, private val settings: SettingsRepository, private val scope: CoroutineScope) {
    private data class Config(val enabled: Boolean, val side: DockSide, val position: Int, val color: Int)

    private val windows = app.getSystemService(WindowManager::class.java)
    private var config: Config? = null
    private var handle: DockHandleView? = null
    private val visibleActivities = HashSet<Activity>()

    fun start() {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                visibleActivities += activity
                sync()
            }

            override fun onActivityStopped(activity: Activity) {
                visibleActivities -= activity
                // A rotating activity is back in a moment; do not flash the handle in between.
                if (!activity.isChangingConfigurations) sync()
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        app.registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) = sync()

            @Deprecated("Required by the interface")
            override fun onLowMemory() = Unit
        })
        scope.launch(Dispatchers.Main) {
            settings.settings.map { s ->
                val color = if (s.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    app.getColor(android.R.color.system_accent1_600)
                } else {
                    s.accent.seed().toArgb()
                }
                Config(s.dockEnabled, s.dockSide, s.dockPosition, color)
            }.distinctUntilChanged().collect {
                config = it
                sync()
            }
        }
    }

    /** Shows, moves or removes the handle to match the settings, the permission and what is on screen. */
    fun sync() {
        val c = config ?: return
        val show = c.enabled && visibleActivities.isEmpty() && canShow(app) && !isPhoneLandscape()
        if (show) place(c) else remove()
    }

    private fun isPhoneLandscape(): Boolean = app.resources.configuration.let {
        it.orientation == Configuration.ORIENTATION_LANDSCAPE && it.smallestScreenWidthDp < 600
    }

    private fun place(c: Config) {
        val current = handle
        val view = current ?: DockHandleView(app, onOpen = ::openPanel, onMoved = ::moveTo)
        view.look(c.side, c.color)
        try {
            // [handle] decides, not isAttachedToWindow: that stays false for a moment after addView, and adding the
            // view again in that moment would leave a tab on the screen that nothing removes any more.
            if (current != null) windows.updateViewLayout(view, params(c)) else windows.addView(view, params(c))
            handle = view
        } catch (e: RuntimeException) {
            // BadTokenException when the permission was taken away a moment ago, or a window limit on some phones.
            Log.w(TAG, "The dock handle cannot be shown", e)
            if (current != null) remove()
        }
    }

    private fun remove() {
        val view = handle ?: return
        handle = null
        try {
            windows.removeView(view)
        } catch (_: IllegalArgumentException) {
            // Android already removed it together with the permission.
        }
    }

    @SuppressLint("RtlHardcoded") // the user picks a physical side
    private fun params(c: Config) = WindowManager.LayoutParams(
        DockHandleView.widthPx(app), DockHandleView.heightPx(app),
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or if (c.side == DockSide.RIGHT) Gravity.RIGHT else Gravity.LEFT
        y = freeHeight() * c.position / 1000
        title = "Taskfern dock"
    }

    private fun freeHeight(): Int = (app.resources.displayMetrics.heightPixels - DockHandleView.heightPx(app)).coerceAtLeast(1)

    /** Follows the finger while the handle is dragged and remembers where it was let go. */
    private fun moveTo(top: Int, done: Boolean) {
        val view = handle ?: return
        val y = top.coerceIn(0, freeHeight())
        val params = view.layoutParams as WindowManager.LayoutParams
        if (params.y != y) {
            params.y = y
            windows.updateViewLayout(view, params)
        }
        if (done) scope.launch { settings.setDockPosition(y * 1000 / freeHeight()) }
    }

    private fun openPanel() {
        app.startActivity(Intent(app, DockPanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    companion object {
        private const val TAG = "TaskfernDock"

        /** Whether the user allowed "Display over other apps". */
        fun canShow(context: Context): Boolean = Settings.canDrawOverlays(context)
    }
}
