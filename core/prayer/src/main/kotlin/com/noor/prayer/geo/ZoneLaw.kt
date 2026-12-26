package com.noor.prayer.geo

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.zone.ZoneOffsetTransition
import java.time.zone.ZoneRules
import java.time.zone.ZoneRulesProvider
import java.util.NavigableMap
import java.util.TreeMap
import java.util.concurrent.ConcurrentHashMap

/**
 * (26 December 2026) The clock of a place, also where the phone's or the watch's own time-zone data is older than the law the
 * place keeps: Cairo has had summer time again since 2023, Mexico none since 2022, Amman and Damascus neither since; on a phone
 * whose data was never renewed their times stood an hour out for part of the year or all of it. Minhad carries the newest laws
 * itself ([ZoneLawData]).
 *
 * Every zone made from a place's name comes from [of]. It is the device's own zone, the very same object as before, wherever
 * that keeps the same clock, and always where the device's data is as new as Minhad's, or its age cannot be read. Only where
 * the two differ is it Minhad's, under a name of its own ("Minhad/Africa/Cairo": Android takes no rules for a name it knows).
 * That name never leaves the app: what is saved, sent to the watch or asked of a weather service is [plain].
 *
 * **The phone's own clock is left as it is, right or wrong** ([isThePhones]): in Cairo itself, on such a phone, Minhad shows the times
 * by the phone's clock, as every clock on it does.
 */
object ZoneLaw {
    const val VERSION = ZoneLawData.VERSION
    private const val OWN = "Minhad/"
    /** Where [ZoneLawData] begins. */
    private val FIRST: Instant = Instant.parse("2020-01-01T00:00:00Z")
    /** What the device's clock and Minhad's are compared over: from this year on, to the end of the device's own data in its oldest form. */
    private val FROM: Instant = Instant.parse("2026-01-01T00:00:00Z")
    private val TO: Instant = Instant.parse("2038-01-01T00:00:00Z")
    private const val LAST_YEAR = 2100

    /** What the device knows of zones; a test's is an older one. */
    open class Device {
        /** The release of its data ("2022a"); null when it cannot be read. */
        open val version: String? get() = runCatching { ZoneRulesProvider.getVersions("Asia/Dubai").lastEntry().key }.getOrNull()
        /** Whether that is known to be older than Minhad's; where it is not, the device's zones are taken without a look. */
        val isOlder: Boolean by lazy { version?.let { it < VERSION && Regex("20[0-9][0-9][a-z]+").matches(it) } ?: false }
        open fun zone(name: String): ZoneId? = runCatching { ZoneId.of(name) }.getOrNull()
    }
    @Volatile var device = Device()
        set(value) { field = value; same.clear() }

    /** Whether the device keeps a zone's clock as Minhad's data has it, by the zone's name; whether it takes two for one, by both names. */
    private val same = ConcurrentHashMap<String, Boolean>()

    /** The zone named [name], on a device whose own clock is [own]'s (its own, when null). Throws, as [ZoneId.of], where neither knows the name. */
    fun of(name: String, own: ZoneId? = null): ZoneId = find(name, own) ?: ZoneId.of(name)

    /**
     * The zone of a place chosen by hand and saved with [zoneId], in the country [countryCode]; null where no one knows it. (Until
     * 25 December 2026 a place in Ukraine could be saved with the phone's own zone: [KnownZones.nameOf].)
     */
    fun saved(zoneId: String, countryCode: String?, own: ZoneId? = null): ZoneId? = find(KnownZones.nameOf(zoneId, countryCode), own)

    /** Whether [of] has a zone for [name] here. */
    fun knows(name: String): Boolean = KnownZones.of(name) != null || name in Law.names

    /** The zone's own name in the world's list, for whatever leaves the app or is kept. */
    fun plain(zone: ZoneId): String = zone.id.removePrefix(OWN)

    /** Whether the clocks of [zone] change every year by a rule that has no end. */
    fun everyYear(zone: ZoneId): Boolean =
        if (zone.id.startsWith(OWN)) Law.of(plain(zone))?.yearly == true else zone.rules.transitionRules.isNotEmpty()

    private fun find(name: String, own: ZoneId?): ZoneId? {
        val here = KnownZones.of(name)?.let { device.zone(it) }
        if (here != null && (!device.isOlder || same.getOrPut(name) { Law.of(name)?.isKeptBy(here.rules) ?: true })) return here
        if (here == null && name !in Law.names) return null
        val clock = own ?: ZoneId.systemDefault()
        return if (isThePhones(name, here, clock)) here ?: clock else Ours.zone(name)
    }

    /**
     * Whether [name], which is [here] on this device, is the phone's own clock: the same zone, or another of the same country that the
     * device believes to keep the same clock as [own].
     */
    private fun isThePhones(name: String, here: ZoneId?, own: ZoneId): Boolean {
        if (own.id == name || own.id == here?.id || KnownZones.same(own.id, name) || FORMER[name] == own.id) return true
        val country = ZoneCountries.of(name) ?: return false
        return here != null && ZoneCountries.of(own.id) == country && same.getOrPut("$name ${own.id}") { alike(own.rules, here.rules) }
    }
    /** (Its old name on a device that lacks the new one; not in [KnownZones], for the old data lacks its new hours as well.) */
    private val FORMER = mapOf("America/Nuuk" to "America/Godthab")

    private fun alike(a: ZoneRules, b: ZoneRules): Boolean = a == b || (a.getOffset(FROM) == b.getOffset(FROM) && changes(a) == changes(b))

    /** When a clock's distance from UTC changes, and to what, from [FROM] to [TO]. */
    private fun changes(r: ZoneRules): List<Pair<Instant, ZoneOffset>> = buildList {
        var t: ZoneOffsetTransition? = r.nextTransition(FROM)
        while (t != null && t.instant < TO) { if (t.offsetBefore != t.offsetAfter) add(t.instant to t.offsetAfter); t = r.nextTransition(t.instant) }
    }

    /** One line of [ZoneLawData]. */
    internal class Law private constructor(private val first: ZoneOffset, private val changes: List<Pair<Instant, ZoneOffset>>, rule: YearlyRule?) {
        val yearly = rule != null
        /** (The time that is not summer time: without a yearly rule, the one the zone has come to rest on.) */
        private val standard = rule?.standard ?: changes.lastOrNull()?.second ?: first

        fun isKeptBy(r: ZoneRules): Boolean = alike(rules(), r)

        fun rules(): ZoneRules {
            var before = first
            return ZoneRules.of(standard, first, emptyList(), changes.map { (at, after) -> ZoneOffsetTransition.of(at.atOffset(before).toLocalDateTime(), before, after).also { before = after } }, emptyList())
        }

        companion object {
            fun of(name: String): Law? = line(name)?.let(::read)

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

    /** Minhad's own rules, under names of its own; made known to java.time when the first is needed. */
    private object Ours : ZoneRulesProvider() {
        private val names = Law.names.mapTo(HashSet()) { OWN + it }
        private val kept = ConcurrentHashMap<String, ZoneRules>()
        // (Refused where the names are there already: a second copy of this class in one process, as in the tests of the screens.)
        init { runCatching { registerProvider(this) } }
        fun zone(name: String): ZoneId = ZoneId.of(OWN + name)
        override fun provideZoneIds(): Set<String> = names
        override fun provideRules(zoneId: String, forCaching: Boolean): ZoneRules = kept.getOrPut(zoneId) { Law.of(zoneId.removePrefix(OWN))!!.rules() }
        override fun provideVersions(zoneId: String): NavigableMap<String, ZoneRules> = TreeMap<String, ZoneRules>().apply { put(VERSION, provideRules(zoneId, false)) }
    }
}
