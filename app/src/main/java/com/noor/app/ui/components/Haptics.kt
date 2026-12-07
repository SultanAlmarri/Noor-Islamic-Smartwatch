package com.noor.app.ui.components

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * (0.35) Minhad's felt vocabulary (the owner, 7 December 2026: "the app is really missing some vibrations. Like
 * professional apps ... but don't make it so much that it becomes really annoying"). Five feelings, each for one kind of
 * moment (docs/HAPTICS.md says where each is used):
 *
 * - [TICK]: a selection moving: a wheel's detent, a segment or a chip chosen, a slider passing a ten, a day or month
 *   settling, the sky's finger passing a prayer.
 * - [CLICK]: a switch, or a control that changes something (the home screen's bell).
 * - [CONFIRM]: something succeeded: the place found, the Qibla aligned, a payment, the alarm stopped.
 * - [REJECT]: it could not be done (the place could not be found).
 * - [HEAVY]: a long press that starts something (lifting a piece of the watch face, choosing alarms).
 *
 * Until 0.34 the app asked Android's view for TextHandleMove, ContextClick or CLOCK_TICK, which a Samsung Galaxy plays
 * faintly or not at all. These are played on the vibrator itself, with the strongest means the phone has ([Haptics.plan]).
 */
enum class Feel { TICK, CLICK, CONFIRM, REJECT, HEAVY }

object Haptics {
    /**
     * The in-app switch (Settings → Vibration, on by default), mirrored here from the settings by [com.noor.app.NoorApplication]
     * so that a touch never waits for the disk.
     */
    @Volatile var inApp: Boolean = true

    /** One step of a composition: an Android primitive at a strength, after a pause from the step before. */
    data class Step(val primitive: Int, val scale: Float, val delayMs: Int = 0)

    /** What a feeling is made of on one phone. */
    sealed interface Plan {
        /** Android 11+: `VibrationEffect.Composition`, when the phone says it plays every primitive used. */
        data class Primitives(val steps: List<Step>) : Plan
        /** Android 10+: one of Android's predefined effects (tuned by the phone's maker; Android has a fallback for each). */
        data class Predefined(val effect: Int) : Plan
        /** Android 8 and 9: the view's own touch feedback. */
        data class ViewConstant(val constant: Int) : Plan
    }

    // Android's numbers (VibrationEffect.Composition, VibrationEffect, HapticFeedbackConstants), written out so that
    // the choice below is plain arithmetic, the same on the JVM's tests as on any phone.
    internal const val P_CLICK = 1
    internal const val P_THUD = 2
    internal const val P_TICK = 7
    internal const val E_CLICK = 0
    internal const val E_DOUBLE_CLICK = 1
    internal const val E_TICK = 2
    internal const val E_HEAVY_CLICK = 5
    internal const val V_LONG_PRESS = 0
    internal const val V_VIRTUAL_KEY = 1
    internal const val V_CLOCK_TICK = 4
    internal const val V_CONFIRM = 16
    internal const val V_REJECT = 17

    /** Two ticks closer than this are one: a wheel spun fast buzzes otherwise. */
    internal const val TICK_GAP_MS = 45L

    /**
     * The feeling's make-up on a phone of [sdk] whose vibrator plays the primitives [supports] says it does. Composition
     * first (Android 11+), when every primitive of the feeling is supported; else the predefined effect (Android 10+);
     * else the view's feedback. [Feel.HEAVY] is Android's own heavy click wherever there is one, as Android plays a long
     * press: the maker's tuning of it is the best there is.
     */
    fun plan(feel: Feel, sdk: Int, supports: (IntArray) -> Boolean): Plan {
        if (sdk >= 30) {
            val steps = when (feel) {
                Feel.TICK -> listOf(Step(P_TICK, 1f))
                Feel.CLICK -> listOf(Step(P_CLICK, 0.8f))
                // Two taps, the second the stronger: "done".
                Feel.CONFIRM -> listOf(Step(P_CLICK, 0.5f), Step(P_CLICK, 1f, 60))
                // A low thud where there is one (Android 12+), else two firm taps further apart: "no".
                Feel.REJECT -> if (sdk >= 31 && supports(intArrayOf(P_THUD))) listOf(Step(P_THUD, 1f)) else listOf(Step(P_CLICK, 1f), Step(P_CLICK, 1f, 110))
                Feel.HEAVY -> null
            }
            if (steps != null && supports(steps.map { it.primitive }.distinct().toIntArray())) return Plan.Primitives(steps)
        }
        if (sdk >= 29) return Plan.Predefined(when (feel) {
            Feel.TICK -> E_TICK
            Feel.CLICK -> E_CLICK
            Feel.CONFIRM -> E_DOUBLE_CLICK
            Feel.REJECT, Feel.HEAVY -> E_HEAVY_CLICK
        })
        return Plan.ViewConstant(when (feel) {
            Feel.TICK -> V_CLOCK_TICK
            Feel.CLICK -> V_VIRTUAL_KEY
            Feel.CONFIRM, Feel.REJECT, Feel.HEAVY -> V_LONG_PRESS
        })
    }

    /**
     * Whether anything may be felt: the in-app switch on, the phone's own touch feedback on (Settings → Sound and
     * vibration: "Touch interactions" on a Galaxy; Android's `HAPTIC_FEEDBACK_ENABLED`, 1 when it was never set), and a
     * vibrator there. (Battery saver and the phone's touch-vibration strength are Android's own to apply: the effects
     * are played as touch feedback, which Android silences when its battery saver says so, and scales to the user's
     * "touch feedback" strength on Android 13+.)
     */
    fun allowed(inApp: Boolean, systemTouch: Int, hasVibrator: Boolean): Boolean = inApp && systemTouch != 0 && hasVibrator

    private val plans = arrayOfNulls<Plan>(Feel.entries.size)
    @Volatile private var lastTick = -1_000_000L

    /** Tests: forgets the plans worked out for this phone (another Android version, another vibrator) and the last tick. */
    internal fun forget() { plans.fill(null); lastTick = -1_000_000L }

    /** Plays [feel] under the finger on [view], if the user allows it (see [allowed]). */
    fun play(view: View, feel: Feel) {
        if (!inApp) return
        val context = view.context
        val touch = runCatching { android.provider.Settings.System.getInt(context.contentResolver, android.provider.Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) }.getOrDefault(1)
        val vibrator = vibrator(context)
        if (!allowed(inApp, touch, vibrator?.hasVibrator() == true)) return
        if (feel == Feel.TICK) {
            val now = SystemClock.uptimeMillis()
            if (now - lastTick < TICK_GAP_MS) return
            lastTick = now
        }
        val plan = plans[feel.ordinal] ?: plan(feel, Build.VERSION.SDK_INT) { ids -> Build.VERSION.SDK_INT >= 30 && vibrator!!.areAllPrimitivesSupported(*ids) }
            .also { plans[feel.ordinal] = it }
        runCatching { perform(view, vibrator!!, plan) }
    }

    /** The phone's own light touch for a plain tap (a page opened, a tab): only while the in-app switch is on. */
    fun systemTap(view: View, constant: Int = HapticFeedbackConstants.CONTEXT_CLICK) {
        if (inApp) view.performHapticFeedback(constant)
    }

    private fun perform(view: View, vibrator: Vibrator, plan: Plan) {
        when (plan) {
            is Plan.ViewConstant -> view.performHapticFeedback(plan.constant)
            is Plan.Predefined -> if (Build.VERSION.SDK_INT >= 29) vibrate(vibrator, VibrationEffect.createPredefined(plan.effect))
            is Plan.Primitives -> if (Build.VERSION.SDK_INT >= 30) {
                val c = VibrationEffect.startComposition()
                for (s in plan.steps) c.addPrimitive(s.primitive, s.scale, s.delayMs)
                vibrate(vibrator, c.compose())
            }
        }
    }

    /** As touch feedback: Android applies its own touch-vibration setting, strength and battery saver to it. */
    private fun vibrate(vibrator: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= 33) vibrator.vibrate(effect, android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_TOUCH))
        else @Suppress("DEPRECATION") vibrator.vibrate(effect, android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
    }

    private fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)

    /**
     * Compose's kinds of feedback in the vocabulary, for the calls that still name them (Material's own, and code that
     * predates 0.35): Confirm, Reject, a long press, a toggle and a segment's tick are felt; the rest (a text handle, a
     * context click, a frequent tick) stay the phone's own light touch.
     */
    fun feelOf(type: HapticFeedbackType): Feel? = when (type) {
        HapticFeedbackType.Confirm -> Feel.CONFIRM
        HapticFeedbackType.Reject -> Feel.REJECT
        HapticFeedbackType.LongPress, HapticFeedbackType.GestureThresholdActivate -> Feel.HEAVY
        HapticFeedbackType.ToggleOn, HapticFeedbackType.ToggleOff -> Feel.CLICK
        HapticFeedbackType.SegmentTick -> Feel.TICK
        else -> null
    }
}

/**
 * The app's [HapticFeedback] (provided by [com.noor.app.ui.theme.NoorTheme] for every screen): the vocabulary's feelings
 * through [Haptics.play]; the kinds outside it through the platform's own, while the in-app switch is on.
 */
class NoorHapticFeedback(private val view: View, private val platform: HapticFeedback) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        val f = Haptics.feelOf(hapticFeedbackType)
        if (f != null) Haptics.play(view, f) else if (Haptics.inApp) platform.performHapticFeedback(hapticFeedbackType)
    }

    fun play(feel: Feel) = Haptics.play(view, feel)
}

/** Plays [feel]: `LocalHapticFeedback.current.feel(Feel.TICK)`. (Outside Minhad's theme: the nearest Compose kind.) */
fun HapticFeedback.feel(feel: Feel) {
    if (this is NoorHapticFeedback) play(feel)
    else performHapticFeedback(when (feel) {
        Feel.TICK -> HapticFeedbackType.SegmentTick
        Feel.CLICK -> HapticFeedbackType.ToggleOn
        Feel.CONFIRM -> HapticFeedbackType.Confirm
        Feel.REJECT -> HapticFeedbackType.Reject
        Feel.HEAVY -> HapticFeedbackType.LongPress
    })
}

/**
 * 0.18: the phone's own light touch under the finger for a plain tap that opens or does something ([onClick] after it).
 * (0.35) Only the phone's own light touch, as before: Minhad does not vibrate for a page opened (nor does Apple); the
 * moments that matter use [withFeel]. It follows the phone's "touch feedback" setting and Minhad's own switch.
 */
@Composable
fun withTick(onClick: () -> Unit): () -> Unit {
    val haptics = LocalHapticFeedback.current
    val action by rememberUpdatedState(onClick)
    return remember(haptics) { { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); action() } }
}

/** The same for a choice that takes a value (a switch, a check box): (0.35) a [Feel.CLICK], felt. */
@Composable
fun <T> withTick(onChange: (T) -> Unit): (T) -> Unit {
    val haptics = LocalHapticFeedback.current
    val action by rememberUpdatedState(onChange)
    return remember(haptics) { { v: T -> haptics.feel(Feel.CLICK); action(v) } }
}

/** (0.35) [onClick] with [feel] first: `withFeel(Feel.TICK) { onSelect(value) }` for a segment chosen. */
@Composable
fun withFeel(feel: Feel, onClick: () -> Unit): () -> Unit {
    val haptics = LocalHapticFeedback.current
    val action by rememberUpdatedState(onClick)
    return remember(haptics, feel) { { haptics.feel(feel); action() } }
}
