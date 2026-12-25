package com.noor.prayer.geo

import com.noor.prayer.GeoPoint
import kotlin.math.abs

/**
 * Coordinates typed or pasted by the user (0.9.7). Accepts what people copy from maps and GPS apps:
 * - decimal degrees: "25.2048, 55.2708", "25.2048 55.2708", "-33.8688,151.2093"
 * - with hemispheres: "25.2048° N, 55.2708° E", "N 25.2048 E 55.2708", "33.8688S 151.2093E"
 * - degrees, minutes and seconds: "25°12'17.3\"N 55°16'14.9\"E", "25 12 17.3 N 55 16 14.9 E", degrees and minutes
 * - decimal commas: "25,2048 55,2708", "25,2048, 55,2708", "25,2048; 55,2708"
 * - map links: "https://maps.google.com/?q=25.2048,55.2708", ".../@25.2048,55.2708,15z", "geo:25.2048,55.2708"
 * - Arabic-Indic digits, the Arabic decimal and thousands separators and the Arabic comma.
 * Latitude comes first unless the hemispheres say otherwise. Anything ambiguous or out of range is refused (null):
 * prayer times are never computed for a position the user did not mean.
 */
object Coordinates {
    fun parse(input: String): GeoPoint? {
        val s = normalize(input)
        if (s.isBlank()) return null
        // (25 December 2026) A link names the place itself before the middle of the map: "!3d25.1972!4d55.2744" in a Google
        // place's link before its "@", and Android's own pin "geo:0,0?q=25.2048,55.2708(Dubai)" by its q. The comma of a
        // link may be written %2C.
        val link = s.replace("%2C", ",", ignoreCase = true)
        for (r in LINKS) r.find(link)?.let { return checked(it.groupValues[1].toDouble(), it.groupValues[2].toDouble()) }
        if (s.contains("://")) return null
        val typed = decimalCommas(s)
        // Split into two halves, each a number of up to three parts (degrees, minutes, seconds) and a hemisphere.
        val tokens = Regex("""[NSEW]|-?[0-9]+(?:\.[0-9]+)?""").findAll(typed.uppercase().replace(Regex("""[°º'′"″]"""), " ")).map { it.value }.toList()
        if (tokens.isEmpty()) return null
        val rest = typed.uppercase().replace(Regex("""[NSEW]|-?[0-9]+(?:\.[0-9]+)?|[°º'′"″,;\s]"""), "")
        if (rest.isNotEmpty()) return null
        val halves = split(tokens) ?: return null
        val a = value(halves.first) ?: return null
        val b = value(halves.second) ?: return null
        val (lat, lon) = when {
            a.second in EW && b.second in NS -> b.first to a.first
            a.second in NS && b.second in NS -> return null
            a.second in EW && b.second in EW -> return null
            a.second in EW || b.second in NS -> return null
            else -> a.first to b.first
        }
        return checked(lat, lon)
    }

    /**
     * (25 December 2026) [s] with its decimal commas as points. A comma tight between two digits is the decimal mark, as
     * most of Europe writes it, when it is there in both numbers or the numbers are parted by something else ("52,52 13,40",
     * "25, 55,27"): read as minutes, 52,52 was 52 degrees 52 minutes, some 40 km from the place typed. "25,55" stays two
     * numbers and "25,12,17 55,16,14" degrees, minutes and seconds; "25,20,55,27" may be either and is refused.
     */
    private fun decimalCommas(s: String): String {
        if ('.' in s) return s
        val tight = Regex("""[0-9],(?=[0-9])""").findAll(s).count()
        val parted = Regex(""",\s|;""").containsMatchIn(s)
        if (tight == 0 || (tight < 2 && !parted)) return s
        val points = Regex("""(?<=[0-9]),(?=[0-9])""").replace(s, ".")
        return if (Regex("""-?[0-9]+(?:\.[0-9]+)?""").findAll(points).count() == 2) points else s
    }

    /** The places a link may name, the most telling first: the pin, the map's middle, a search, a geo: address. */
    private val LINKS: List<Regex> = "(-?[0-9]+(?:\\.[0-9]+)?)".let { n ->
        listOf(Regex("!3d$n!4d$n"), Regex("@$n,$n"), Regex("[?&](?:q|query|ll|center)=\\s*$n\\s*,\\s*$n"), Regex("geo:\\s*$n\\s*,\\s*$n"))
    }

    /**
     * Any script's digits to ASCII (Arabic, Persian, Bengali, ...), any space to a plain one, writing-direction marks out;
     * the Arabic decimal separator to '.', the Arabic comma to ','.
     * (26 December 2026) A position in Bengali digits stopped the app: Android's \d is every script's digit, the PC's (and
     * so every test's) only 0-9, and such digits went on to toDouble, which knows only 0-9. Patterns here say [0-9].
     */
    fun normalize(s: String): String {
        val b = StringBuilder(s.length)
        for (ch in s) when (ch) {
            in '٠'..'٩' -> b.append('0' + (ch - '٠'))
            in '۰'..'۹' -> b.append('0' + (ch - '۰'))
            '٫' -> b.append('.')
            '،', '٬' -> b.append(',')
            '−', '–' -> b.append('-')
            else -> when {
                ch.isDigit() -> b.append('0' + Character.digit(ch, 10))
                ch.isWhitespace() -> b.append(' ')
                ch.category == CharCategory.FORMAT -> {}
                else -> b.append(ch)
            }
        }
        return b.toString().trim()
    }

    private fun checked(lat: Double, lon: Double): GeoPoint? =
        if (abs(lat) <= 90.0 && abs(lon) <= 180.0 && !(lat == 0.0 && lon == 0.0)) GeoPoint(lat, lon) else null

    private val NS = setOf("N", "S")
    private val EW = setOf("E", "W")

    private fun isLetter(t: String) = t.length == 1 && t[0] in "NSEW"

    /** Two groups of number tokens, each with its hemisphere letter (before or after) if any. */
    private fun split(tokens: List<String>): Pair<List<String>, List<String>>? {
        val letters = tokens.indices.filter { isLetter(tokens[it]) }
        val numbers = tokens.count { !isLetter(it) }
        if (numbers !in 2..6) return null
        return when (letters.size) {
            0 -> if (numbers % 2 != 0) null else tokens.take(numbers / 2) to tokens.drop(numbers / 2)
            // "N 25 12 E 55 16" (letters first), "25 12 N 55 16 E" (letters last), or one of each.
            2 -> if (letters[0] == 0) tokens.subList(0, letters[1]) to tokens.subList(letters[1], tokens.size)
                 else tokens.subList(0, letters[0] + 1) to tokens.subList(letters[0] + 1, tokens.size)
            else -> null
        }
    }

    /** Degrees from up to three numbers (degrees, minutes, seconds), signed by the hemisphere; with that letter. */
    private fun value(group: List<String>): Pair<Double, String>? {
        val letters = group.filter { isLetter(it) }
        if (letters.size > 1 || (letters.size == 1 && group.first() != letters[0] && group.last() != letters[0])) return null
        val letter = letters.firstOrNull() ?: ""
        val nums = group.filter { !isLetter(it) }.map { it.toDouble() }
        if (nums.isEmpty() || nums.size > 3) return null
        if (nums.size > 1 && nums[0] != Math.floor(nums[0])) return null
        if (nums.size > 1 && nums.drop(1).any { it < 0 || it >= 60 }) return null
        if (nums.size > 1 && nums.dropLast(1).drop(1).any { it != Math.floor(it) }) return null
        val deg = nums[0]
        // (Bug hunt, 10 December 2026) The sign from the text: "-0 7 39" is -0.0 degrees, which is not < 0, and London's
        // longitude came out east of Greenwich.
        val minus = deg < 0 || group.first { !isLetter(it) }.trimStart().startsWith("-")
        var v = abs(deg) + nums.getOrElse(1) { 0.0 } / 60.0 + nums.getOrElse(2) { 0.0 } / 3600.0
        if (minus || letter == "S" || letter == "W") v = -v
        if (minus && (letter == "S" || letter == "W")) return null
        return v to letter
    }

    /** "25.20480° N, 55.27080° E" (or Arabic letters), five decimals: about a metre. */
    fun format(p: GeoPoint, arabic: Boolean = false): String {
        val ns = if (p.latitude >= 0) (if (arabic) "ش" else "N") else (if (arabic) "ج" else "S")
        val ew = if (p.longitude >= 0) (if (arabic) "ق" else "E") else (if (arabic) "غ" else "W")
        return "%.5f° %s, %.5f° %s".format(java.util.Locale.ROOT, abs(p.latitude), ns, abs(p.longitude), ew)
    }

    /** "25.20480, 55.27080": what maps and GPS apps accept. */
    fun decimal(p: GeoPoint): String = "%.5f, %.5f".format(java.util.Locale.ROOT, p.latitude, p.longitude)
}
