package com.dayboxed.app.ui.components

import android.content.Context
import android.database.ContentObserver
import android.media.AudioAttributes
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

class HapticManager(context: Context) {
    private val appContext = context.applicationContext
    private val initializationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val vibrator = AtomicReference<Vibrator?>()
    private val primitiveSupport = AtomicInteger(0)
    private val touchFeedbackEnabled = AtomicBoolean(false)

    private val legacyAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val settingsObserver = object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) {
            initializationScope.launch {
                refreshTouchFeedbackSetting()
            }
        }
    }

    private var lastTickTimeMs: Long? = null

    init {
        initializationScope.launch {
            val activeVibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                appContext.getSystemService(Vibrator::class.java)
            }
            vibrator.set(activeVibrator)

            appContext.contentResolver.registerContentObserver(
                Settings.System.getUriFor(HAPTIC_FEEDBACK_ENABLED_KEY),
                false,
                settingsObserver
            )
            refreshTouchFeedbackSetting()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && activeVibrator != null) {
                val supported = activeVibrator.arePrimitivesSupported(*PRIMITIVE_IDS)
                primitiveSupport.set(
                    supported.indices.fold(0) { bits, index ->
                        if (supported[index]) bits or (1 shl index) else bits
                    }
                )
            }
        }
    }

    fun subtleTick() {
        if (!touchFeedbackEnabled.get() || !allowTick()) return
        val effect = if (supports(PRIMITIVE_TICK)) {
            VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.30f)
                .compose()
        } else {
            predefinedOrOneShot(
                VibrationEffect.EFFECT_TICK,
                scale = 0.32f,
                durationMs = 10
            )
        }
        play(effect)
    }

    fun crispClick() {
        val effect = if (supports(PRIMITIVE_CLICK)) {
            VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.56f)
                .compose()
        } else {
            predefinedOrOneShot(
                VibrationEffect.EFFECT_CLICK,
                scale = 0.56f,
                durationMs = 18
            )
        }
        play(effect)
    }

    fun success() {
        val effect = if (supports(PRIMITIVE_QUICK_RISE) && supports(PRIMITIVE_CLICK)) {
            VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.46f)
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.42f, 55)
                .compose()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
        } else {
            VibrationEffect.createWaveform(
                longArrayOf(0, 18, 55, 20),
                intArrayOf(0, amplitude(0.42f), 0, amplitude(0.46f)),
                -1
            )
        }
        play(effect)
    }

    fun error() {
        val effect = if (supports(PRIMITIVE_THUD)) {
            VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.66f)
                .compose()
        } else {
            predefinedOrOneShot(
                VibrationEffect.EFFECT_HEAVY_CLICK,
                scale = 0.66f,
                durationMs = 30
            )
        }
        play(effect)
    }

    fun tick() = subtleTick()

    fun selection() = crispClick()

    fun confirm() = success()

    fun reject() = error()

    private fun supports(primitive: Int): Boolean {
        val index = PRIMITIVE_IDS.indexOf(primitive)
        return index >= 0 && (primitiveSupport.get() and (1 shl index)) != 0
    }

    private fun allowTick(): Boolean {
        val now = SystemClock.elapsedRealtime()
        synchronized(this) {
            val last = lastTickTimeMs
            if (last != null && now - last < TICK_INTERVAL_MS) return false
            lastTickTimeMs = now
        }
        return true
    }

    private fun refreshTouchFeedbackSetting() {
        touchFeedbackEnabled.set(
            Settings.System.getInt(
                appContext.contentResolver,
                HAPTIC_FEEDBACK_ENABLED_KEY,
                1
            ) != 0
        )
    }

    private fun predefinedOrOneShot(
        effectId: Int,
        scale: Float,
        durationMs: Long
    ): VibrationEffect =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VibrationEffect.createPredefined(effectId)
        } else {
            VibrationEffect.createOneShot(durationMs, amplitude(scale))
        }

    private fun amplitude(scale: Float): Int =
        (scale * MAX_AMPLITUDE).roundToInt().coerceIn(1, MAX_AMPLITUDE)

    @Suppress("DEPRECATION")
    private fun play(effect: VibrationEffect) {
        if (!touchFeedbackEnabled.get()) return
        val activeVibrator = vibrator.get() ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activeVibrator.vibrate(
                effect,
                VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_TOUCH)
                    .build()
            )
        } else {
            activeVibrator.vibrate(effect, legacyAttributes)
        }
    }

    companion object {
        private const val TICK_INTERVAL_MS = 45L
        private const val MAX_AMPLITUDE = 255
        private const val HAPTIC_FEEDBACK_ENABLED_KEY = "haptic_feedback_enabled"
        private const val PRIMITIVE_TICK = VibrationEffect.Composition.PRIMITIVE_TICK
        private const val PRIMITIVE_CLICK = VibrationEffect.Composition.PRIMITIVE_CLICK
        private const val PRIMITIVE_QUICK_RISE = VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
        private const val PRIMITIVE_THUD = VibrationEffect.Composition.PRIMITIVE_THUD
        private val PRIMITIVE_IDS = intArrayOf(
            PRIMITIVE_TICK,
            PRIMITIVE_CLICK,
            PRIMITIVE_QUICK_RISE,
            PRIMITIVE_THUD
        )

        @Volatile
        private var instance: HapticManager? = null

        fun getInstance(context: Context): HapticManager =
            instance ?: synchronized(this) {
                instance ?: HapticManager(context.applicationContext).also { instance = it }
            }
    }
}

@Composable
fun rememberHapticsManager(): HapticManager {
    val context = LocalContext.current.applicationContext
    return remember(context) { HapticManager.getInstance(context) }
}
