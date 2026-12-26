import com.noor.prayer.*;
import com.noor.prayer.authority.*;
import com.noor.prayer.geo.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.function.Function;

/** One engine (old or new), loaded by its own class loader; asked through JDK types only. */
public class Eng implements Function<Object[], Object> {
    static final int NONE = Integer.MIN_VALUE;
    final Map<String, Timetable> tables = new HashMap<>();
    TimeZoneMap map;
    java.lang.reflect.Method clock;
    { try { clock = PrayerDay.class.getMethod("getClock"); } catch (NoSuchMethodException e) { clock = null; } }

    static java.lang.reflect.Method offsetAt, newer; static { try { Class<?> k = Class.forName("com.noor.prayer.geo.PlaceClockKt"); offsetAt = k.getMethod("offsetAt", ZoneId.class, Instant.class); newer = k.getMethod("getByNewerLaw", ZoneId.class); } catch (ReflectiveOperationException e) { } }
    static ZoneId zoneOf(String name) { return new WatchConfig(new GeoPoint(0, 0, 0), name, "x", null, false, "mwl", null, HighLatitudeRule.ANGLE_BASED, Map.of(), 0, "en", false, true, 0L, null, null, null, Map.of()).getZone(); }

    Authority auth(String cc, String region, GeoPoint p) {
        City n = Places.INSTANCE.nearest(p);
        return Authorities.INSTANCE.forPlace(cc != null ? cc : n.getCountryCode(), region != null ? region : n.getRegion());
    }
    WatchConfig config(Object[] a) {
        GeoPoint p = new GeoPoint((Double) a[1], (Double) a[2], (Double) a[3]);
        Authority au = auth((String) a[5], (String) a[6], p);
        CalculationProfile pr = au.getProfile();
        Timetable t = au.getTimetableId() != null && PrayerEngine.INSTANCE.referencePointFor(pr, p) != null ? tables.get(au.getTimetableId()) : null;
        return new WatchConfig(p, (String) a[4], "x", null, false, pr.getId(), null, HighLatitudeRule.ANGLE_BASED, Map.of(), 0, "en", false, true, 0L, (String) a[5], t, null, Map.of());
    }
    @Override public Object apply(Object[] a) {
        try {
            switch ((String) a[0]) {
                case "load": {
                    for (String id : new String[]{"iacad_dubai", "muis_singapore"}) tables.put(id, Timetable.Companion.parse(id, Files.readString(Path.of((String) a[1], id + ".csv"))));
                    map = TimeZoneMap.Companion.read(new java.io.ByteArrayInputStream(Files.readAllBytes(Path.of((String) a[2]))));
                    String older = "as the phone has it";
                    try { Class<?> dev = Class.forName("com.noor.prayer.geo.ZoneLaw$Device"), law = Class.forName("com.noor.prayer.geo.ZoneLaw"); String has = java.time.zone.ZoneRulesProvider.getVersions("Asia/Dubai").lastEntry().getKey();
                        Object d = null; for (java.lang.reflect.Constructor<?> k : dev.getConstructors()) if (k.getParameterCount() == 1) d = k.newInstance((kotlin.jvm.functions.Function0<String>) () -> has);
                        law.getMethod("setDevice", dev).invoke(law.getField("INSTANCE").get(null), d); older = "with the newest laws, the phone's data " + has + " older: " + dev.getMethod("isOlder").invoke(d);
                    } catch (ClassNotFoundException x) { }
                    return tables.toString() + " clock=" + (clock != null) + " " + older;
                }
                case "zone": return map.zoneAt((Double) a[1], (Double) a[2]);
                case "zones": return map.getZones();
                /* The zone's name as the app stores it for a place chosen by hand (WorldStore.zoneAt, KnownZones.saved), and the zone it then takes. */
                case "stored": { String z = KnownZones.INSTANCE.saved((String) a[1], (String) a[2]); if (z != null) return z;
                    return ZoneId.systemDefault().getId(); }
                /* A zone's clock as the app has it, from 30 December 2025 to 2 January 2031, asked every half hour; with "*" before it where it goes by Minhad's own law. */
                case "clock": {
                    ZoneId z = zoneOf((String) a[1]); StringBuilder b = new StringBuilder(newer != null && (Boolean) newer.invoke(null, z) ? "*" : " "); ZoneOffset had = null;
                    for (long t = Instant.parse("2025-12-30T00:00:00Z").getEpochSecond(), to = Instant.parse("2031-01-02T00:00:00Z").getEpochSecond(); t < to; t += 1800) { Instant i = Instant.ofEpochSecond(t);
                        ZoneOffset o = offsetAt != null ? (ZoneOffset) offsetAt.invoke(null, z, i) : z.getRules().getOffset(i); if (!o.equals(had)) { b.append(t).append(o.getId()).append(' '); had = o; } }
                    return b.toString();
                }
                case "country": return ZoneCountries.INSTANCE.of((String) a[1]);
                case "profile": {
                    GeoPoint p = new GeoPoint((Double) a[1], (Double) a[2], (Double) a[3]);
                    Authority au = auth((String) a[5], (String) a[6], p); CalculationProfile r = au.getProfile();
                    StringBuilder o = new StringBuilder(), m = new StringBuilder();
                    for (Prayer q : Prayer.values()) { o.append(o.length() > 0 ? "," : "").append(r.offset(q, p.getLatitude())); m.append(r.rounding(q) == Rounding.UP ? "U" : "N"); }
                    return r.getId() + ";" + r.getFajrAngle() + ";" + r.getIshaAngle() + ";" + r.getIshaMinutesAfterMaghrib() + ";" + r.getIshaMinutesAfterMaghribRamadan() + ";" + r.getMaghribAngle() + ";" + r.getSeasonalTwilight()
                        + ";" + r.getAsrSchool() + ";" + r.getHorizonExtraDeg() + ";" + r.getElevationAffectsHorizon() + ";" + o + ";" + m + ";" + (au.getTimetableId() != null && PrayerEngine.INSTANCE.referencePointFor(r, p) != null);
                }
                /* For each day six of: shown minute, moment in epoch minutes. */
                case "days": {
                    WatchConfig c = config(a); long from = (Long) a[7]; int n = (Integer) a[8]; int[] out = new int[n * 12];
                    Prayer[] ps = Prayer.values();
                    for (int i = 0; i < n; i++) {
                        PrayerDay d = c.day(LocalDate.ofEpochDay(from + i));
                        Map<?, ?> shown = clock != null ? (Map<?, ?>) clock.invoke(d) : d.getMinutes();
                        for (int k = 0; k < 6; k++) {
                            Object m = shown.get(ps[k]); Instant at = d.instant(ps[k]);
                            out[i * 12 + k] = m == null ? NONE : (Integer) m;
                            out[i * 12 + 6 + k] = at == null ? NONE : (int) (at.getEpochSecond() / 60);
                        }
                    }
                    return out;
                }
                case "seconds": {
                    WatchConfig c = config(a); LocalDate day = LocalDate.ofEpochDay((Long) a[7]); PrayerDay d = c.day(day); double[] s = new double[7];
                    s[6] = day.atStartOfDay().toEpochSecond(ZoneId.of((String) a[4]).getRules().getOffset(day.atTime(12, 0)));
                    for (Prayer q : Prayer.values()) s[q.ordinal()] = d.getSeconds().get(q);
                    return s;
                }
                case "ramadan": return HijriDate.Companion.of(LocalDate.ofEpochDay((Long) a[1]), 0).isRamadan();
            }
        } catch (Exception e) { throw new RuntimeException(Arrays.toString(a), e); }
        throw new IllegalArgumentException((String) a[0]);
    }
}
