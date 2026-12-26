import com.noor.prayer.*;
import com.noor.prayer.astro.*;
import com.noor.prayer.authority.*;
import com.noor.prayer.dua.*;
import com.noor.prayer.face.*;
import com.noor.prayer.geo.*;
import com.noor.prayer.text.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.function.Function;

/** All the engine says at one moment in one place, written out letter by letter; one engine, old or new, by its own class loader. */
public class Asks implements Function<Object[], Object> {
    final Map<String, Timetable> tables = new HashMap<>(); final List<FaceDesign> faces = new ArrayList<>(); final Eng eng = new Eng();
    static final Method BUILD; static { Method b = null; for (Method m : FaceData.Companion.getClass().getMethods()) if (m.getName().equals("build")) b = m; BUILD = b; }

    @Override public Object apply(Object[] a) {
        try {
            if (a[0].equals("load")) {
                eng.apply(new Object[]{"tables", a[1]});
                for (Method m : FaceTemplates.class.getMethods()) if (m.getReturnType() == FaceDesign.class && m.getParameterCount() == 0) faces.add((FaceDesign) m.invoke(FaceTemplates.INSTANCE));
                return "asks: " + faces.size() + " faces, " + BUILD.getParameterCount() + " parameters";
            }
            Instant now = Instant.ofEpochSecond((Long) a[7]); WatchConfig c0 = eng.config(a);
            WatchConfig c = c0.copy(c0.getPoint(), c0.getZoneId(), c0.getPlaceEn(), c0.getPlaceAr(), c0.getFromGps(), c0.getProfileId(), c0.getAsrSchool(), c0.getHighLatitudeRule(), c0.getOffsets(), 0, "en", false, false, now.toEpochMilli(), c0.getCountryCode(), c0.getOfficial(), null, Map.of());
            ZoneId z = c.getZone(); GeoPoint p = c.getPoint(); LocalDate day = now.atZone(z).toLocalDate(); kotlin.jvm.functions.Function1<LocalDate, PrayerDay> of = c::day; List<String> out = new ArrayList<>();
            ScheduleState s = c.state(now); out.add(say(s)); out.add(say(c.events(now, 2)));
            StringBuilder d = new StringBuilder(say(DuaTimes.INSTANCE.windows(now, z, 0, of))); d.append(say(DuaTimes.INSTANCE.tonight(now, z, of))); for (DuaTime k : DuaTime.values()) d.append(say(DuaTimes.INSTANCE.next(k, now, z, 0, of))); out.add(d.toString());
            SunPath sun = SunPath.Companion.of(day, p, z, 6); out.add(say(sun) + sun.fraction(now) + " " + sun.elevationAt(now) + " " + sun.azimuthAt(now));
            out.add(say(Moon.INSTANCE.riseSet(day, z, p)) + say(MoonOrbit.INSTANCE.highest(day, z, p)) + say(MoonReport.Companion.of(now, p, z)));
            FaceDesign f = faces.get((int) (Math.floorMod(now.getEpochSecond() / 600, faces.size())));
            out.add(say(BUILD.invoke(FaceData.Companion, f, c, now, z, 0.5f, false, false, null, null)) + say(BUILD.invoke(FaceData.Companion, f, c, now, ZoneId.of("Asia/Dubai"), 0.5f, true, true, null, null)));
            String e = c.encode(); out.add(e + say(WatchConfig.Companion.decode(e).getZoneId()) + say(WatchConfig.Companion.knownZone("No/Such", "+05:45", now.toEpochMilli())) + say(WatchConfig.Companion.knownZone(c.getZoneId(), "+03:00", now.toEpochMilli())));
            return out.toArray(new String[0]);
        } catch (Exception e) { throw new RuntimeException(Arrays.toString(a), e); }
    }

    /** A thing written out: numbers and words as they are, everything of Minhad's own field by field. */
    static String say(Object o) { StringBuilder b = new StringBuilder(); say(o, b, 0); return b.toString(); }
    static void say(Object o, StringBuilder b, int deep) {
        if (o == null || o instanceof Number || o instanceof CharSequence || o instanceof Boolean || o instanceof Character || o instanceof Enum || o.getClass().getName().startsWith("java.time.")) { b.append(o).append(' '); return; }
        if (deep > 8) { b.append("... "); return; }
        if (o.getClass().isArray()) { b.append('['); for (int i = 0; i < Array.getLength(o); i++) say(Array.get(o, i), b, deep + 1); b.append(']'); return; }
        if (o instanceof kotlin.Lazy) { say(((kotlin.Lazy<?>) o).getValue(), b, deep + 1); return; }
        if (o instanceof Map) { b.append('{'); for (Map.Entry<?, ?> e : ((Map<?, ?>) o).entrySet()) { say(e.getKey(), b, deep + 1); b.append(": "); say(e.getValue(), b, deep + 1); } b.append('}'); return; }
        if (o instanceof Iterable) { b.append('('); for (Object x : (Iterable<?>) o) say(x, b, deep + 1); b.append(')'); return; }
        String n = o.getClass().getName(); if (o instanceof kotlin.Function || n.contains("Lambda")) { b.append("fun "); return; }
        b.append(o.getClass().getSimpleName()).append('<');
        for (Class<?> k = o.getClass(); k != null && !k.getName().startsWith("java.") && !k.getName().startsWith("kotlin.jvm"); k = k.getSuperclass()) for (Field f : k.getDeclaredFields()) { if (Modifier.isStatic(f.getModifiers())) continue; f.setAccessible(true); try { b.append(f.getName()).append('='); say(f.get(o), b, deep + 1); } catch (IllegalAccessException e) { throw new RuntimeException(e); } }
        b.append("> ");
    }
}
