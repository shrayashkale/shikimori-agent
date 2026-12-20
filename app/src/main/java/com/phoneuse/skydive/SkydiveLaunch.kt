package com.phoneuse.skydive

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Invisible: brings the bubble up from outside the app. The microphone service needs an activity on screen to start. */
class SkydiveLaunchActivity : ComponentActivity() {
    private var opened = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        opened = savedInstanceState != null
    }

    override fun onResume() {
        super.onResume()
        if (opened) return finish()
        opened = true
        lifecycleScope.launch {
            SkydiveRuntime.openOrSetUp(this@SkydiveLaunchActivity)
            finish()
        }
    }
}

/** The quick settings tile: shows or closes the bubble from any app. */
class SkydiveTile : TileService() {
    private val scope = MainScope()
    private var watch: Job? = null

    override fun onStartListening() {
        watch = scope.launch {
            SkydiveRuntime.open.collect { on ->
                qsTile?.run {
                    state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                    updateTile()
                }
            }
        }
    }

    override fun onStopListening() {
        watch?.cancel()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        if (SkydiveRuntime.open.value) SkydiveRuntime.close() else if (isLocked) unlockAndRun(::launchBubble) else launchBubble()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchBubble() {
        val intent = Intent(this, SkydiveLaunchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
