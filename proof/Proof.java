import java.io.*; import java.net.*; import java.nio.file.*; import java.time.*; import java.util.*; import java.util.concurrent.*; import java.util.concurrent.atomic.*; import java.util.function.Function; import java.util.zip.*;
/** Proof <old.jar> <new.jar> <stdlib.jar> <eng classes> <repo> <out> <step>: on a Java that knows the zones of one release only, every place's prayers, every day of 2026 to 2030, by the app before and after, against the app with the newest data. */
public class Proof {
    static final int NONE = Integer.MIN_VALUE;
    static Function<Object[], Object> eng(String jar, String std, String cls) throws Exception { URLClassLoader l = new URLClassLoader(new URL[]{Path.of(cls).toUri().toURL(), Path.of(jar).toUri().toURL(), Path.of(std).toUri().toURL()}, ClassLoader.getPlatformClassLoader());
        @SuppressWarnings("unchecked") Function<Object[], Object> f = (Function<Object[], Object>) l.loadClass("Eng").getDeclaredConstructor().newInstance(); return f; }
    static class Z { final AtomicInteger places = new AtomicInteger(), same = new AtomicInteger(); final AtomicLong days = new AtomicLong(), changed = new AtomicLong(); final Set<Integer> by = ConcurrentHashMap.newKeySet(); final Set<String> cc = ConcurrentHashMap.newKeySet(); volatile String was, is; }
    /** A zone's clock in the days the proof is about, and a day on either side. */
    static String clock(ZoneId z) { Instant at = Instant.parse("2025-12-30T00:00:00Z"), to = Instant.parse("2031-01-02T00:00:00Z"); var r = z.getRules(); StringBuilder b = new StringBuilder(r.getOffset(at).getId()); for (var t = r.nextTransition(at); t != null && t.getInstant().isBefore(to); t = r.nextTransition(t.getInstant())) b.append(' ').append(t.getInstant()).append(t.getOffsetAfter()); return b.toString(); }
    public static void main(String[] v) throws Exception {
        String repo = v[4]; int step = Integer.parseInt(v[6]), sample = 50, truth = 10; AtomicInteger seen = new AtomicInteger(), clocksWrong = new AtomicInteger(), reckoned = new AtomicInteger(); long t0 = System.currentTimeMillis();
        Function<Object[], Object> old = eng(v[0], v[2], v[3]), neu = eng(v[1], v[2], v[3]);
        for (Function<Object[], Object> e : List.of(old, neu)) System.out.println(e.apply(new Object[]{"load", repo + "/shared/src/main/assets/timetables", repo + "/app/src/main/assets/tzmap.bin"}));
        String ver = java.time.zone.ZoneRulesProvider.getVersions("Asia/Dubai").lastEntry().getKey(); System.out.println("zone data of this phone: " + ver + ", its own clock " + ZoneId.systemDefault());
        List<String[]> rows = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(new FileInputStream(repo + "/shared/src/main/assets/gazetteer.bin")), "UTF-8"))) { for (String l; (l = r.readLine()) != null; ) { String[] f = l.split("\t", -1); if (f.length >= 11) rows.add(f); } }
        long from = LocalDate.of(2026, 1, 1).toEpochDay(); int n = (int) (LocalDate.of(2031, 1, 1).toEpochDay() - from);
        ConcurrentSkipListMap<String, Z> zones = new ConcurrentSkipListMap<>(); AtomicLong places = new AtomicLong(), days = new AtomicLong(), wrong = new AtomicLong(), wasWrong = new AtomicLong(), changedPlaces = new AtomicLong(), moments = new AtomicLong(), needless = new AtomicLong();
        ConcurrentLinkedQueue<String> bad = new ConcurrentLinkedQueue<>(); ExecutorService pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors()); List<Future<?>> all = new ArrayList<>();
        for (int i = 0; i < rows.size(); i += step) { final String[] f = rows.get(i); final int idx = i / step; all.add(pool.submit(() -> {
            double lat = Integer.parseInt(f[3]) / 1e5, lon = Integer.parseInt(f[4]) / 1e5, el = Double.parseDouble(f[10]); String cc = f[5].isEmpty() ? null : f[5], region = "AE".equals(cc) ? (f[6].equals("03") ? "AE-DU" : "AE-OTHER") : null;
            String map = (String) old.apply(new Object[]{"zone", lat, lon}); String zo = (String) old.apply(new Object[]{"stored", map, cc}), zn = (String) neu.apply(new Object[]{"stored", map, cc});
            Object[] a = {"days", lat, lon, el, zo, cc, region, from, n}, b = a.clone(), t = a.clone(); b[4] = zn; t[4] = "now/" + ("UA".equals(cc) && !"UA".equals(neu.apply(new Object[]{"country", map})) ? "Europe/Kyiv" : map);
            ZoneId was = (ZoneId) old.apply(new Object[]{"used", zo}), is = (ZoneId) neu.apply(new Object[]{"used", zn}), must = (ZoneId) old.apply(new Object[]{"used", t[4]});
            // The app reckons a day from the place, its settings and the zone's clock alone. So: is the clock the newest law's, for every place; and where it is
            // the same clock as before nothing can change (tried all the same, day by day, for every [sample]th place).
            if (!clock(is).equals(clock(must))) { clocksWrong.incrementAndGet(); bad.add(f[1] + " " + map + ": " + is + " has not the clock of the newest law"); }
            boolean moved = !clock(is).equals(clock(was));
            Z z = zones.computeIfAbsent(map, k -> new Z()); z.places.incrementAndGet(); z.was = zo; z.is = is.getId(); if (cc != null) z.cc.add(cc); boolean ch = false; places.incrementAndGet(); z.days.addAndGet(n);
            if (!moved && idx % sample != 0) { z.same.incrementAndGet(); if (is.getId().startsWith("Minhad/")) needless.incrementAndGet(); return null; }
            int[] o = (int[]) old.apply(a), w = (int[]) neu.apply(b), q = idx % sample == 0 || seen.incrementAndGet() % truth == 0 ? (int[]) old.apply(t) : w; reckoned.incrementAndGet(); if (q != w) days.addAndGet(n);
            if (!moved && !Arrays.equals(o, w)) bad.add(f[1] + ": changed under the same clock");
            for (int d = 0; d < n; d++) { boolean dw = false, dn = false; for (int k = 0; k < 6; k++) { int so = o[d * 12 + k], sw = w[d * 12 + k], sq = q[d * 12 + k], mo = o[d * 12 + 6 + k], mw = w[d * 12 + 6 + k], mq = q[d * 12 + 6 + k];
                    if (sw != sq || mw != mq) { dn = true; if (bad.size() < 200) bad.add(f[1] + " " + map + " " + LocalDate.ofEpochDay(from + d) + " " + k + ": " + sw + " for " + sq + ", moment " + mw + " for " + mq); }
                    if (so != sw || mo != mw) { dw = true; if (so != NONE && sw != NONE) z.by.add(sw - so); if (mo != mw) moments.incrementAndGet(); } }
                if (dn) wrong.incrementAndGet(); if (dw) { z.changed.incrementAndGet(); wasWrong.incrementAndGet(); ch = true; } }
            if (ch) changedPlaces.incrementAndGet(); else { z.same.incrementAndGet(); if (z.is.startsWith("Minhad/")) needless.incrementAndGet(); }
            return null; })); }
        for (Future<?> x : all) x.get(); pool.shutdown();
        System.out.println(ver + ": places " + places + ", of them not on the newest law's clock after: " + clocksWrong + "; reckoned day by day " + reckoned + " places, " + days + " of those days also with the newest data itself: not alike " + wrong + "; places changed " + changedPlaces + ", days changed " + wasWrong + ", times whose moment changed " + moments + "; places on Minhad's own law that change nothing in these years " + needless + "; " + (System.currentTimeMillis() - t0) / 1000 + " s");
        PrintWriter out = new PrintWriter(v[5] + "/zones-" + ver + ".tsv", "UTF-8");
        zones.forEach((k, z) -> { out.println(k + "\t" + z.was + "\t" + z.is + "\t" + z.cc + "\t" + z.places + "\t" + z.same + "\t" + z.days + "\t" + z.changed + "\t" + new TreeSet<>(z.by)); if (z.changed.get() > 0) System.out.println("  " + k + " " + z.cc + ": " + (z.places.get() - z.same.get()) + " of " + z.places + " places, " + 100 * z.changed.get() / z.days.get() + "% of days, by " + new TreeSet<>(z.by) + " min; was " + z.was + ", is " + z.is); }); out.close();
        bad.stream().limit(40).forEach(s -> System.out.println("NOT AS IT SHOULD BE " + s));
        if (wrong.get() > 0 || clocksWrong.get() > 0 || !bad.isEmpty()) System.exit(3);
    }
}
