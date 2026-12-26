package com.noor.prayer.geo

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.zone.ZoneOffsetTransition
import java.time.zone.ZoneRules
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap

/**
 * (26 December 2026) The law a place's clock goes by, also where the phone's or the watch's own time-zone data is older than it:
 * Cairo has had summer time again since 2023, Mexico none since 2022, Amman and Damascus neither since; on a phone whose data was
 * never renewed their times stood an hour out for part of the year or all of it. Minhad carries the newest laws itself
 * ([ZoneLawData]); PlaceClock.kt, which every page, widget and tile asks for the hour at a place, asks [rules].
 *
 * They are the device's own rules, as before, wherever those keep the same clock, and always where the device's data is as new as
 * Minhad's or its age cannot be read. Only where the two differ are they Minhad's.
 *
 * **The phone's own clock is left as it is, right or wrong** ([isThePhones]): in Cairo itself, on such a phone, Minhad shows the times
 * by the phone's clock, as every clock on it does.
 */
object ZoneLaw {
    const val VERSION = ZoneLawData.VERSION
    /** Where [ZoneLawData] begins. */
    private val FIRST: Instant = Instant.parse("2020-01-01T00:00:00Z")
    /** What the device's clock and Minhad's are compared over: from this year on, to the end of the device's own data in its oldest form. */
    private val FROM: Instant = Instant.parse("2026-01-01T00:00:00Z")
    private val TO: Instant = Instant.parse("2038-01-01T00:00:00Z")
    private const val LAST_YEAR = 2100
    private val RELEASE = Regex("20[0-9][0-9][a-z]+")

    /** What the phone or the watch knows of zones itself. [release] is that of its data ("2022a"; null: it cannot be read), which the apps give; a test plays an older one. */
    open class Device(release: () -> String? = { null }) {
        /** Whether it is known to be older than Minhad's: where it is not, the device's rules are taken without a look. */
        val isOlder: Boolean by lazy { runCatching(release).getOrNull()?.let { RELEASE.matches(it) && it < VERSION } ?: false }
        open fun rules(zone: ZoneId): ZoneRules = zone.rules

        /** By a zone's name: Minhad's law, where this device's data keeps another clock there. */
        internal val newer = ConcurrentHashMap<String, Optional<Law>>()
        /** Whether two zones have one clock to this device, by both names. */
        internal val alike = ConcurrentHashMap<String, Boolean>()
    }
    @Volatile var device = Device()

    /** What a clock in [zone] goes by. */
    internal fun rules(zone: ZoneId): ZoneRules = newer(zone)?.rules ?: device.rules(zone)

    /** Minhad's law for [zone], where that and not the device's own data is what a clock there goes by. */
    internal fun newer(zone: ZoneId): Law? {
        val d = device
        if (!d.isOlder) return null
        val law = d.newer.getOrPut(zone.id) { Optional.ofNullable(Law.of(zone.id)?.takeUnless { alike(it.rules, d.rules(zone)) }) }.orElse(null)
        return law?.takeUnless { isThePhones(d, zone) }
    }

    /** Whether [zone] is the phone's own clock: the same zone, or another of the same country that the device believes to keep the same clock. */
    private fun isThePhones(d: Device, zone: ZoneId): Boolean {
        val own = ZoneId.systemDefault()
        if (KnownZones.same(own.id, zone.id)) return true
        val country = ZoneCountries.of(KnownZones.today(zone.id))
        return country != null && country == ZoneCountries.of(KnownZones.today(own.id)) && d.alike.getOrPut("${zone.id} ${own.id}") { alike(d.rules(own), d.rules(zone)) }
    }

    private fun alike(a: ZoneRules, b: ZoneRules): Boolean = a == b || (a.getOffset(FROM) == b.getOffset(FROM) && changes(a) == changes(b))

    /** When a clock's distance from UTC changes, and to what, from [FROM] to [TO]. */
    private fun changes(r: ZoneRules): List<Pair<Instant, ZoneOffset>> = buildList {
        var t: ZoneOffsetTransition? = r.nextTransition(FROM)
        while (t != null && t.instant < TO) { if (t.offsetBefore != t.offsetAfter) add(t.instant to t.offsetAfter); t = r.nextTransition(t.instant) }
    }

    /** One line of [ZoneLawData]. */
    internal class Law private constructor(first: ZoneOffset, changes: List<Pair<Instant, ZoneOffset>>, rule: YearlyRule?) {
        /** Whether the clocks are changed every year by a rule that has no end. ([rules] has each change up to [LAST_YEAR], and no such rule.) */
        val yearly = rule != null
        val rules: ZoneRules = run {
            // (The time that is not summer time: without a yearly rule, the one the zone has come to rest on.)
            val standard = rule?.standard ?: changes.lastOrNull()?.second ?: first; var before = first
            ZoneRules.of(standard, first, emptyList(), changes.map { (at, after) -> ZoneOffsetTransition.of(at.atOffset(before).toLocalDateTime(), before, after).also { before = after } }, emptyList())
        }

        companion object {
            /** The law of the zone [name], by its name of today or its old one. */
            fun of(name: String): Law? = line(KnownZones.today(name))?.let(::read)

            /** The line whose zones have [name] among them. */
            private fun line(name: String): String? {
                val all = ZoneLawData.LAWS; var i = all.indexOf(name)
                while (i >= 0) {
                    val end = i + name.length
                    if ((i == 0 || all[i - 1] == '\n' || all[i - 1] == ' ') && (all[end] == ' ' || all[end] == '|'))
                        return all.substring(all.lastIndexOf('\n', i) + 1, all.indexOf('\n', end).let { if (it < 0) all.length else it })
                    i = all.indexOf(name, end)
                }
                return null
            }
            /** Every zone there is a law for. */
            val names: Set<String> by lazy { ZoneLawData.LAWS.lineSequence().flatMapTo(HashSet()) { it.substringBefore('|').split(' ') } }

            fun read(line: String): Law {
                val (_, off, said, rule) = line.split('|')
                val first = offset(off.toInt()); val out = ArrayList<Pair<Instant, ZoneOffset>>()
                fun add(at: Instant, to: ZoneOffset) { if (to != (out.lastOrNull()?.second ?: first)) out += at to to }
                for (c in said.split(' ')) if (c.isNotEmpty()) c.split(':').let { (at, to) -> add(Instant.ofEpochSecond(at.toLong(36) * 60), offset(to.toInt())) }
                val yearly = if (rule.isEmpty()) null else YearlyRule.read(rule); val since = out.lastOrNull()?.first ?: FIRST
                if (yearly != null) for (y in 2020..LAST_YEAR) for ((at, to) in yearly.changes(y)) if (at > since) add(at, to)
                return Law(first, out, yearly)
            }
            private fun offset(minutes: Int) = ZoneOffset.ofTotalSeconds(minutes * 60)
        }
    }
}
