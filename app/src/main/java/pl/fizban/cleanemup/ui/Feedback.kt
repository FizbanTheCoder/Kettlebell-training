package pl.fizban.cleanemup.ui

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import pl.fizban.cleanemup.data.Store
import pl.fizban.cleanemup.engine.Cue

/** Beeps + vibration for timer cues. */
object Feedback {
    private var tone: ToneGenerator? = null

    fun play(ctx: Context, cues: List<Cue>) {
        for (c in cues) play(ctx, c)
    }

    fun play(ctx: Context, cue: Cue) {
        val s = Store.settings
        val (toneType, toneMs, vibMs) = when (cue) {
            Cue.TICK -> Triple(ToneGenerator.TONE_PROP_BEEP, 150, 80L)
            Cue.WARN -> Triple(ToneGenerator.TONE_PROP_BEEP2, 250, 150L)
            Cue.GO -> Triple(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 700, 600L)
            Cue.REST -> Triple(ToneGenerator.TONE_PROP_ACK, 300, 200L)
            Cue.READY -> Triple(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 700, 600L)
            Cue.FINISH -> Triple(ToneGenerator.TONE_CDMA_CALL_SIGNAL_ISDN_NORMAL, 1200, 900L)
        }
        if (s.sound) {
            try {
                if (tone == null) tone = ToneGenerator(AudioManager.STREAM_ALARM, 100)
                tone?.startTone(toneType, toneMs)
            } catch (e: Exception) {
            }
        }
        if (s.vibrate) {
            try {
                val vib: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
                    ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                vib?.vibrate(VibrationEffect.createOneShot(vibMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } catch (e: Exception) {
            }
        }
    }
}
