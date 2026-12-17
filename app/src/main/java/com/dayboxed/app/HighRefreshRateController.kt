package com.dayboxed.app

import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

class HighRefreshRateController(
    private val activity: MainActivity
) : DefaultLifecycleObserver, DisplayManager.DisplayListener {
    private val displayManager = checkNotNull(
        activity.getSystemService(DisplayManager::class.java)
    )
    private val mainHandler = Handler(Looper.getMainLooper())
    private val originalPreferredModeId =
        activity.window.attributes.preferredDisplayModeId
    private var listening = false

    init {
        activity.lifecycle.addObserver(this)
    }

    override fun onResume(owner: LifecycleOwner) {
        if (!listening) {
            displayManager.registerDisplayListener(this, mainHandler)
            listening = true
        }
        requestBestModeForCurrentResolution()
    }

    override fun onPause(owner: LifecycleOwner) {
        if (listening) {
            displayManager.unregisterDisplayListener(this)
            listening = false
        }
        restoreOriginalModeIfSupported()
    }

    override fun onDisplayAdded(displayId: Int) = requestBestModeForCurrentResolution()

    override fun onDisplayChanged(displayId: Int) = requestBestModeForCurrentResolution()

    override fun onDisplayRemoved(displayId: Int) = requestBestModeForCurrentResolution()

    fun onConfigurationChanged() {
        requestBestModeForCurrentResolution()
    }

    fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        if (hasWindowFocus) requestBestModeForCurrentResolution()
    }

    private fun requestBestModeForCurrentResolution() {
        val display = activity.window.decorView.display ?: return
        val currentMode = display.mode ?: return
        val bestMode = display.supportedModes
            .asSequence()
            .filter { it.physicalWidth == currentMode.physicalWidth }
            .filter { it.physicalHeight == currentMode.physicalHeight }
            .maxByOrNull(Display.Mode::getRefreshRate)
            ?: return

        if (activity.window.attributes.preferredDisplayModeId != bestMode.modeId) {
            setPreferredMode(bestMode.modeId)
        }
    }

    private fun setPreferredMode(modeId: Int) {
        val attributes = activity.window.attributes
        if (attributes.preferredDisplayModeId == modeId) return
        attributes.preferredDisplayModeId = modeId
        activity.window.attributes = attributes
    }

    private fun restoreOriginalModeIfSupported() {
        val display = activity.window.decorView.display
        val restoreModeId = if (
            originalPreferredModeId == 0 ||
            display?.supportedModes?.any { it.modeId == originalPreferredModeId } == true
        ) {
            originalPreferredModeId
        } else {
            0
        }
        setPreferredMode(restoreModeId)
    }
}
