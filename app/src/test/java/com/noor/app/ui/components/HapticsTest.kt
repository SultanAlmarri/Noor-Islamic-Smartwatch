package com.noor.app.ui.components

import android.content.Context
import android.os.VibrationAttributes
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.View
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.noor.app.ui.components.Haptics.Plan
import com.noor.app.ui.components.Haptics.Step
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.shadows.ShadowVibrator
import java.time.Duration

/**
 * (0.35) Minhad's felt vocabulary (docs/HAPTICS.md): which effect each feeling becomes on which Android and vibrator,
 * that nothing is felt when the user said no (Minhad's switch, the phone's touch feedback) or there is no vibrator, that
 * a wheel spun fast does not buzz, and that the effects are played as touch feedback. Robolectric's vibrator records
 * what was asked of it: nothing here is felt, and a phone's motor is not tested (that needs the owner's Galaxy).
 */
@RunWith(RobolectricTestRunner::class)
// (One Android version for the whole class: a second one in the same process loads Robolectric's native runtime again,
// which fails. Android 8 to 10 are covered by the plan's own checks above, which are plain arithmetic.)
@Config(sdk = [34])
class HapticsTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val all: (IntArray) -> Boolean = { true }
    private val none: (IntArray) -> Boolean = { false }

    @Before fun fresh() { Haptics.forget(); Haptics.inApp = true; ShadowVibrator.reset() }
    @After fun back() { Haptics.inApp = true }

    @Test fun theChoiceByAndroidVersionAndVibrator() {
        // Android 11+ with every primitive: compositions.
        assertEquals(Plan.Primitives(listOf(Step(Haptics.P_TICK, 1f))), Haptics.plan(Feel.TICK, 34, all))
        assertEquals(Plan.Primitives(listOf(Step(Haptics.P_CLICK, 0.8f))), Haptics.plan(Feel.CLICK, 30, all))
        assertEquals(Plan.Primitives(listOf(Step(Haptics.P_CLICK, 0.5f), Step(Haptics.P_CLICK, 1f, 60))), Haptics.plan(Feel.CONFIRM, 34, all))
        // Reject: a thud from Android 12 where there is one; two firm taps otherwise.
        assertEquals(Plan.Primitives(listOf(Step(Haptics.P_THUD, 1f))), Haptics.plan(Feel.REJECT, 31, all))
        assertEquals(Plan.Primitives(listOf(Step(Haptics.P_CLICK, 1f), Step(Haptics.P_CLICK, 1f, 110))), Haptics.plan(Feel.REJECT, 30, all))
        assertEquals(Plan.Primitives(listOf(Step(Haptics.P_CLICK, 1f), Step(Haptics.P_CLICK, 1f, 110))),
            Haptics.plan(Feel.REJECT, 34) { ids -> Haptics.P_THUD !in ids })
        // A long press: Android's heavy click wherever there is one, primitives or not.
        assertEquals(Plan.Predefined(Haptics.E_HEAVY_CLICK), Haptics.plan(Feel.HEAVY, 34, all))
        // A vibrator without the primitives (many phones): the predefined effects.
        assertEquals(Plan.Predefined(Haptics.E_TICK), Haptics.plan(Feel.TICK, 34, none))
        assertEquals(Plan.Predefined(Haptics.E_CLICK), Haptics.plan(Feel.CLICK, 33, none))
        assertEquals(Plan.Predefined(Haptics.E_DOUBLE_CLICK), Haptics.plan(Feel.CONFIRM, 31, none))
        assertEquals(Plan.Predefined(Haptics.E_HEAVY_CLICK), Haptics.plan(Feel.REJECT, 30, none))
        // Only some of them: a feeling is a composition only when all of its own are there.
        assertEquals(Plan.Predefined(Haptics.E_TICK), Haptics.plan(Feel.TICK, 34) { ids -> Haptics.P_TICK !in ids })
        assertEquals(Plan.Primitives(listOf(Step(Haptics.P_CLICK, 0.8f))), Haptics.plan(Feel.CLICK, 34) { ids -> Haptics.P_TICK !in ids })
        // Android 10: predefined, whatever the vibrator says (no compositions before 11; never asked).
        for (f in Feel.entries) assertTrue(f.name, Haptics.plan(f, 29) { error("not asked before Android 11") } is Plan.Predefined)
        // Android 8 and 9: the view's own feedback.
        assertEquals(Plan.ViewConstant(Haptics.V_CLOCK_TICK), Haptics.plan(Feel.TICK, 28, all))
        assertEquals(Plan.ViewConstant(Haptics.V_VIRTUAL_KEY), Haptics.plan(Feel.CLICK, 26, all))
        assertEquals(Plan.ViewConstant(Haptics.V_LONG_PRESS), Haptics.plan(Feel.CONFIRM, 26, all))
        // Android's numbers, as written in Haptics.
        assertEquals(android.os.VibrationEffect.Composition.PRIMITIVE_CLICK, Haptics.P_CLICK)
        assertEquals(android.os.VibrationEffect.Composition.PRIMITIVE_THUD, Haptics.P_THUD)
        assertEquals(android.os.VibrationEffect.Composition.PRIMITIVE_TICK, Haptics.P_TICK)
        assertEquals(android.os.VibrationEffect.EFFECT_CLICK, Haptics.E_CLICK)
        assertEquals(android.os.VibrationEffect.EFFECT_DOUBLE_CLICK, Haptics.E_DOUBLE_CLICK)
        assertEquals(android.os.VibrationEffect.EFFECT_TICK, Haptics.E_TICK)
        assertEquals(android.os.VibrationEffect.EFFECT_HEAVY_CLICK, Haptics.E_HEAVY_CLICK)
        assertEquals(android.view.HapticFeedbackConstants.LONG_PRESS, Haptics.V_LONG_PRESS)
        assertEquals(android.view.HapticFeedbackConstants.VIRTUAL_KEY, Haptics.V_VIRTUAL_KEY)
        assertEquals(android.view.HapticFeedbackConstants.CLOCK_TICK, Haptics.V_CLOCK_TICK)
        assertEquals(android.view.HapticFeedbackConstants.CONFIRM, Haptics.V_CONFIRM)
        assertEquals(android.view.HapticFeedbackConstants.REJECT, Haptics.V_REJECT)
    }

    @Test fun theUserSaysWhetherAnythingIsFelt() {
        assertTrue(Haptics.allowed(inApp = true, systemTouch = 1, hasVibrator = true))
        assertFalse("Minhad's switch off", Haptics.allowed(inApp = false, systemTouch = 1, hasVibrator = true))
        assertFalse("the phone's touch feedback off", Haptics.allowed(inApp = true, systemTouch = 0, hasVibrator = true))
        assertFalse("no vibrator", Haptics.allowed(inApp = true, systemTouch = 1, hasVibrator = false))
    }

    @Test fun composeKindsInTheVocabulary() {
        assertEquals(Feel.CONFIRM, Haptics.feelOf(HapticFeedbackType.Confirm))
        assertEquals(Feel.REJECT, Haptics.feelOf(HapticFeedbackType.Reject))
        assertEquals(Feel.HEAVY, Haptics.feelOf(HapticFeedbackType.LongPress))
        assertEquals(Feel.CLICK, Haptics.feelOf(HapticFeedbackType.ToggleOn))
        assertEquals(Feel.TICK, Haptics.feelOf(HapticFeedbackType.SegmentTick))
        // The phone's own light touches stay its own.
        assertNull(Haptics.feelOf(HapticFeedbackType.TextHandleMove))
        assertNull(Haptics.feelOf(HapticFeedbackType.ContextClick))
        assertNull(Haptics.feelOf(HapticFeedbackType.SegmentFrequentTick))
    }

    private fun vibrator(): ShadowVibrator = shadowOf(context.getSystemService(VibratorManager::class.java).defaultVibrator)

    private fun played(): List<Int> = vibrator().let { v -> (v.primitiveSegmentsInPrimitiveEffects ?: emptyList()).ifEmpty { v.primitiveEffects ?: emptyList() }.map { it.id } }

    /** The predefined effects of the last vibration (Robolectric keeps Android 13+'s segments without a getter for them). */
    private fun predefined(): List<Int> {
        val f = ShadowVibrator::class.java.getDeclaredField("vibrationEffectSegments").apply { isAccessible = true }
        return (f.get(null) as List<*>).filter { it!!.javaClass.simpleName == "PrebakedSegment" }
            .map { it!!.javaClass.getMethod("getEffectId").invoke(it) as Int }
    }

    @Test fun onAndroid14WithPrimitives() {
        val view = View(context)
        vibrator().setSupportedPrimitives(listOf(Haptics.P_CLICK, Haptics.P_TICK, Haptics.P_THUD))
        Haptics.play(view, Feel.CONFIRM)
        assertEquals(listOf(Haptics.P_CLICK, Haptics.P_CLICK), played())
        // As touch feedback: Android applies the phone's touch-vibration setting, its strength and battery saver.
        assertEquals(VibrationAttributes.USAGE_TOUCH, (vibrator().vibrationAttributesFromLastVibration as VibrationAttributes).usage)
        ShadowVibrator.reset(); vibrator().setSupportedPrimitives(listOf(Haptics.P_CLICK, Haptics.P_TICK, Haptics.P_THUD))
        Haptics.play(view, Feel.REJECT)
        assertEquals(listOf(Haptics.P_THUD), played())

        // A wheel spun fast: two ticks closer than 45 ms are one.
        ShadowVibrator.reset(); vibrator().setSupportedPrimitives(listOf(Haptics.P_CLICK, Haptics.P_TICK, Haptics.P_THUD))
        Haptics.play(view, Feel.TICK)
        assertEquals(listOf(Haptics.P_TICK), played())
        ShadowVibrator.reset(); vibrator().setSupportedPrimitives(listOf(Haptics.P_CLICK, Haptics.P_TICK, Haptics.P_THUD))
        ShadowSystemClock.advanceBy(Duration.ofMillis(10))
        Haptics.play(view, Feel.TICK)
        assertTrue("the second tick, 10 ms later, is not played", played().isEmpty())
        ShadowSystemClock.advanceBy(Duration.ofMillis(60))
        Haptics.play(view, Feel.TICK)
        assertEquals(listOf(Haptics.P_TICK), played())
    }

    @Test fun withoutPrimitivesThePredefinedEffects() {
        val view = View(context)
        vibrator().setSupportedPrimitives(emptyList())
        Haptics.play(view, Feel.HEAVY)
        assertEquals(listOf(Haptics.E_HEAVY_CLICK), predefined())
        Haptics.play(view, Feel.CLICK)
        assertEquals(listOf(Haptics.E_CLICK), predefined())
        assertTrue(played().isEmpty())
    }

    @Test fun nothingWhenTheUserSaidNo() {
        val view = View(context)
        vibrator().setSupportedPrimitives(listOf(Haptics.P_CLICK, Haptics.P_TICK, Haptics.P_THUD))
        // Minhad's own switch.
        Haptics.inApp = false
        Haptics.play(view, Feel.CLICK)
        assertTrue(played().isEmpty()); assertFalse(vibrator().isVibrating)
        // The phone's own touch feedback (a Galaxy's "Touch interactions").
        Haptics.inApp = true
        Settings.System.putInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 0)
        Haptics.play(view, Feel.CONFIRM)
        assertTrue(played().isEmpty()); assertFalse(vibrator().isVibrating)
        // On again: felt.
        Settings.System.putInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1)
        Haptics.play(view, Feel.CLICK)
        assertEquals(listOf(Haptics.P_CLICK), played())
        // A phone without a vibrator: nothing asked of it.
        ShadowVibrator.reset()
        vibrator().setHasVibrator(false)
        Haptics.play(view, Feel.CLICK)
        assertTrue(played().isEmpty())
        vibrator().setHasVibrator(true)
    }

    @Test fun theAppsHapticFeedbackFollowsTheSwitch() {
        val view = View(context)
        vibrator().setSupportedPrimitives(listOf(Haptics.P_CLICK, Haptics.P_TICK, Haptics.P_THUD))
        var platformCalls = 0
        val feedback = NoorHapticFeedback(view, object : androidx.compose.ui.hapticfeedback.HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) { platformCalls++ }
        })
        // A Compose kind in the vocabulary is played on the vibrator...
        feedback.performHapticFeedback(HapticFeedbackType.Confirm)
        assertEquals(listOf(Haptics.P_CLICK, Haptics.P_CLICK), played())
        assertEquals(0, platformCalls)
        // ...the others are the phone's own, while the switch is on;
        feedback.performHapticFeedback(HapticFeedbackType.ContextClick)
        assertEquals(1, platformCalls)
        // with it off, nothing at all.
        Haptics.inApp = false
        ShadowVibrator.reset()
        feedback.performHapticFeedback(HapticFeedbackType.ContextClick)
        feedback.performHapticFeedback(HapticFeedbackType.Confirm)
        feedback.feel(Feel.CLICK)
        assertEquals(1, platformCalls)
        assertTrue(played().isEmpty())
    }
}
