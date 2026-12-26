package com.noor.prayer.geo

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.zone.ZoneRules

/*
 * (26 December 2026) The clock of a place: which day and which hour it is there at a moment, and at which moment a clock there
 * shows an hour. Minhad asks these few functions, in the phone's app, the watch's and the engine alike, and nowhere java.time
 * itself (OneClockTest reads the sources): so that one spot can put right what a phone's old time-zone data has wrong.
 *
 * What a clock shows is given without its zone ([LocalDateTime]): whoever counts on from it and wants a moment again has to ask
 * again, for the clocks may have been changed in between.
 */

/** When the clocks of [zone] change, and by how much: as the phone knows it, or by the newer law Minhad has ([ZoneLaw]). */
private fun rules(zone: ZoneId): ZoneRules = ZoneLaw.rules(zone)

/**
 * Whether a clock in this zone goes by Minhad's newer law here and now, and not by the phone's own data. Whatever keeps a result by
 * its zone keeps it by this too: when the phone itself comes to the place, or leaves it, the same zone has another clock.
 */
val ZoneId.byNewerLaw: Boolean get() = ZoneLaw.newer(this) != null

/** How far the clock of this zone is ahead of UTC at the moment [t]. */
fun ZoneId.offsetAt(t: Instant): ZoneOffset = rules(this).getOffset(t)

/** How far it is ahead of UTC while it shows [t]; of an hour it shows twice, or skips, as before the change. */
fun ZoneId.offsetAt(t: LocalDateTime): ZoneOffset = rules(this).getOffset(t)

/** What a clock in [zone] shows at this moment. */
fun Instant.clockIn(zone: ZoneId): LocalDateTime = LocalDateTime.ofEpochSecond(epochSecond, nano, zone.offsetAt(this))

/** Which day it is in [zone] at this moment. */
fun Instant.dayIn(zone: ZoneId): LocalDate = LocalDate.ofEpochDay(Math.floorDiv(epochSecond + zone.offsetAt(this).totalSeconds, 86_400L))

/** Which day it is in [zone] now. */
fun todayIn(zone: ZoneId): LocalDate = Instant.now().dayIn(zone)

/** The moment a clock in [zone] shows this: of an hour that comes twice the first, for one that is skipped as long after the jump. */
fun LocalDateTime.momentIn(zone: ZoneId): Instant = toInstant(zone.offsetAt(this))

/** The moment this day begins in [zone]: at its 0:00, or, where the clocks jump over that (Cairo, in April), with the jump. */
fun LocalDate.startIn(zone: ZoneId): Instant {
    val midnight = atStartOfDay()
    return rules(zone).getTransition(midnight)?.takeIf { it.isGap }?.instant ?: midnight.momentIn(zone)
}

/** The moment a clock in [zone] shows the same hour as at this one, [days] days on; of an hour that comes twice, the one with this moment's distance from UTC. */
fun Instant.daysOn(days: Long, zone: ZoneId): Instant {
    val then = clockIn(zone).plusDays(days); val now = zone.offsetAt(this)
    return if (now in rules(zone).getValidOffsets(then)) then.toInstant(now) else then.momentIn(zone)
}

/** Whether the clock of this zone is on summer time at the moment [t]. */
fun ZoneId.onSummerTime(t: Instant): Boolean = rules(this).isDaylightSavings(t)

/** Whether it is changed every year, from the moment [t] on, by a rule that has no end. */
fun ZoneId.changesEveryYear(t: Instant): Boolean =
    ZoneLaw.newer(this)?.yearly ?: rules(this).let { it.nextTransition(t) != null && it.transitionRules.isNotEmpty() }
