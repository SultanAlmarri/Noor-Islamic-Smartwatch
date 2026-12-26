package com.noor.prayer

import com.noor.prayer.alerts.AlarmSound
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** (26 December 2026) Undo of a deletion gives every alarm back exactly as it was, and where it stood. */
class AlarmsBackTest {
    /** As many as there can be, no two alike in anything. */
    private val all = AlertSettings(alarms = (1..PrayerAlarm.MAX).map { i ->
        PrayerAlarm(if (i % 2 == 0) i else PrayerAlarm.MAX - i, Prayer.entries[i % 6], i * 7, after = i % 3 == 0, enabled = i % 4 != 0, days = i, label = "Name $i",
            sound = AlarmSound.entries[i % 5], customId = if (i % 5 == 2 || i % 5 == 4) "fx.sparrow" else null, vibrate = i % 2 == 0, snoozeMinutes = i,
            short = i % 2 == 1, volumePercent = 40 + i, skipDate = if (i == 5) LocalDate.of(2026, 12, 27) else null, snoozeRepeat = if (i % 2 == 0) 5 else 3) }.mapIndexed { k, a -> a.copy(id = k * 7 % PrayerAlarm.MAX + 1) })
    private val order = all.alarms.map { it.id }

    @Test fun eachNumberOnce() = assertEquals((1..PrayerAlarm.MAX).toList(), order.sorted())

    @Test fun allOfThem() = assertEquals(all, all.withoutAlarms(order.toSet()).also { assertEquals(0, it.alarms.size) }.withAlarmsBack(all.alarms, order))

    @Test fun oneAndSome() {
        for (ids in order.map { setOf(it) } + listOf(setOf(1, 2, 3), order.filter { it % 3 == 0 }.toSet(), order.drop(1).toSet()))
            assertEquals(all, all.withoutAlarms(ids).withAlarmsBack(all.alarms.filter { it.id in ids }, order), "$ids")
    }

    @Test fun twiceIsOnce() { val gone = all.alarms.take(4); assertEquals(all, all.withoutAlarms(gone.map { it.id }.toSet()).withAlarmsBack(gone, order).withAlarmsBack(gone, order)) }

    /** What was changed meanwhile stays changed. */
    @Test fun nothingElseIsTouched() {
        val gone = all.alarms[3]; val other = all.alarms[9]
        val now = all.withoutAlarms(setOf(gone.id)).withAlarm(other.copy(label = "New", enabled = !other.enabled)).copy(enabled = true)
        val back = now.withAlarmsBack(listOf(gone), order)
        assertEquals(now.alarms.toSet() + gone, back.alarms.toSet()); assertEquals(order, back.alarms.map { it.id }); assertEquals(true, back.enabled)
    }

    /** A new alarm that has taken the number keeps it; the old one comes back under another. */
    @Test fun aNumberTakenMeanwhile() {
        val gone = all.alarms.filter { it.id in 1..3 }
        val now = all.withoutAlarms(setOf(1, 2, 3)).withAlarm(PrayerAlarm(0, Prayer.ASR, 9, after = true, label = "new"))
        assertEquals(1, now.alarms.single { it.label == "new" }.id, "the new one has the first free number")
        val back = now.withAlarmsBack(gone, order)
        assertEquals(PrayerAlarm.MAX, back.alarms.size, "as many as there can be"); assertEquals(PrayerAlarm.MAX, back.alarms.map { it.id }.toSet().size)
        assertEquals("new", back.alarms.single { it.id == 1 }.label); for (id in listOf(2, 3)) assertEquals(gone.single { it.id == id }, back.alarms.single { it.id == id })
        val room = all.withoutAlarms(setOf(1, 2, 3, 4)).withAlarm(PrayerAlarm(0, Prayer.ASR, 9, after = true, label = "new")).withAlarmsBack(gone, order)
        assertEquals(gone.single { it.id == 1 }.copy(id = 4), room.alarms.single { it.id == 4 })
    }
}
