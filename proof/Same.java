import java.io.*; import java.net.*; import java.nio.file.*; import java.time.*; import java.util.*; import java.util.concurrent.*; import java.util.concurrent.atomic.*; import java.util.function.Function; import java.util.zip.*;
/** Same <old.jar> <new.jar> <stdlib.jar> <eng classes> <repo>: on a Java that knows the zones of one release only, every place's prayers, every day of 2026 to 2030, by the app before and after: every shown minute and every moment the same. Then all else the engine works out with a clock (Asks), in every zone. */
public class Same {
    static Object eng(String jar, String std, String cls, String name) throws Exception { URLClassLoader l = new URLClassLoader(new URL[]{Path.of(cls).toUri().toURL(), Path.of(jar).toUri().toURL(), Path.of(std).toUri().toURL()}, ClassLoader.getPlatformClassLoader()); return l.loadClass(name).getDeclaredConstructor().newInstance(); }
    @SuppressWarnings("unchecked") public static void main(String[] v) throws Exception {
        String repo = v[4]; long t0 = System.currentTimeMillis();
        Function<Object[], Object> old = (Function<Object[], Object>) eng(v[0], v[2], v[3], "Eng"), neu = (Function<Object[], Object>) eng(v[1], v[2], v[3], "Eng"), more0 = (Function<Object[], Object>) eng(v[0], v[2], v[3], "Asks"), more1 = (Function<Object[], Object>) eng(v[1], v[2], v[3], "Asks");
        for (Function<Object[], Object> e : List.of(old, neu)) System.out.println(e.apply(new Object[]{"load", repo + "/shared/src/main/assets/timetables", repo + "/app/src/main/assets/tzmap.bin"}));
        for (Function<Object[], Object> e : List.of(more0, more1)) System.out.println(e.apply(new Object[]{"load", repo + "/shared/src/main/assets/timetables"}));
        String ver = java.time.zone.ZoneRulesProvider.getVersions("Asia/Dubai").lastEntry().getKey(); System.out.println("zone data of this phone: " + ver);
        List<String[]> rows = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(new FileInputStream(repo + "/shared/src/main/assets/gazetteer.bin")), "UTF-8"))) { for (String l; (l = r.readLine()) != null; ) { String[] f = l.split("\t", -1); if (f.length >= 11) rows.add(f); } }
        long from = LocalDate.of(2026, 1, 1).toEpochDay(); int n = (int) (LocalDate.of(2031, 1, 1).toEpochDay() - from);
        AtomicLong places = new AtomicLong(), days = new AtomicLong(), times = new AtomicLong(), other = new AtomicLong(), asked = new AtomicLong(), told = new AtomicLong(); ConcurrentLinkedQueue<String> bad = new ConcurrentLinkedQueue<>(); ConcurrentHashMap<String, Object[]> first = new ConcurrentHashMap<>();
        ExecutorService pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors()); List<Future<?>> all = new ArrayList<>();
        for (String[] f : rows) all.add(pool.submit(() -> {
            double lat = Integer.parseInt(f[3]) / 1e5, lon = Integer.parseInt(f[4]) / 1e5, el = Double.parseDouble(f[10]); String cc = f[5].isEmpty() ? null : f[5], region = "AE".equals(cc) ? (f[6].equals("03") ? "AE-DU" : "AE-OTHER") : null;
            String map = (String) old.apply(new Object[]{"zone", lat, lon}); String zo = (String) old.apply(new Object[]{"stored", map, cc}), zn = (String) neu.apply(new Object[]{"stored", map, cc});
            if (!zo.equals(zn)) { bad.add(f[1] + ": zone " + zo + ", now " + zn); other.incrementAndGet(); return null; }
            Object[] a = {"days", lat, lon, el, zo, cc, region, from, n}; first.putIfAbsent(zo, a);
            int[] o = (int[]) old.apply(a), w = (int[]) neu.apply(a.clone()); places.incrementAndGet(); days.addAndGet(n); times.addAndGet(o.length);
            for (int i = 0; i < o.length; i++) if (o[i] != w[i]) { other.incrementAndGet(); if (bad.size() < 200) bad.add(f[1] + " " + zo + " " + LocalDate.ofEpochDay(from + i / 12) + " " + i % 12 + ": " + w[i] + " for " + o[i]); }
            return null; }));
        for (Future<?> x : all) x.get(); all.clear();
        System.out.println(ver + ": " + places + " places, " + days + " days, " + times + " figures (shown minutes and moments), not the same: " + other + "; " + (System.currentTimeMillis() - t0) / 1000 + " s");
        AtomicLong other2 = new AtomicLong(); Instant a0 = Instant.parse("2026-01-01T00:00:00Z"), a1 = Instant.parse("2031-01-01T00:00:00Z");
        first.forEach((zone, a) -> all.add(pool.submit(() -> {
            TreeSet<Long> at = new TreeSet<>(); for (long t = a0.getEpochSecond(); t < a1.getEpochSecond(); t += 5 * 86400 + 7 * 3600 + 61) at.add(t);
            var r = ZoneId.of(zone).getRules(); for (var c = r.nextTransition(a0); c != null && c.getInstant().isBefore(a1); c = r.nextTransition(c.getInstant())) for (int m = -26 * 60; m <= 26 * 60; m += m > -150 && m < 150 ? 10 : 130) at.add(c.getInstant().getEpochSecond() + m * 60L);
            for (long t : at) { Object[] q = {"all", a[1], a[2], a[3], a[4], a[5], a[6], t}; String[] o = (String[]) more0.apply(q), w = (String[]) more1.apply(q.clone()); asked.incrementAndGet();
                for (int i = 0; i < o.length; i++) { told.addAndGet(o[i].length()); if (!o[i].equals(w[i])) { other2.incrementAndGet(); if (bad.size() < 200) { int k = 0; while (k < Math.min(o[i].length(), w[i].length()) && o[i].charAt(k) == w[i].charAt(k)) k++; int s = Math.max(0, k - 60); bad.add(zone + " " + Instant.ofEpochSecond(t) + " part " + i + ": ..." + w[i].substring(s, Math.min(w[i].length(), k + 60)) + "  FOR  ..." + o[i].substring(s, Math.min(o[i].length(), k + 60))); } } } }
            return null; })));
        for (Future<?> x : all) x.get(); pool.shutdown();
        System.out.println(ver + ": " + first.size() + " zones, " + asked + " moments, " + told + " letters of answers (state, coming events, du'a times, Sun's path, Moon's rise, set and height, the watch face, what is sent to the watch, clocks), not the same: " + other2 + "; " + (System.currentTimeMillis() - t0) / 1000 + " s");
        bad.stream().limit(40).forEach(s -> System.out.println("NOT THE SAME " + s)); if (!bad.isEmpty()) System.exit(3);
    }
}
