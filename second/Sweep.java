import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.Function;
import java.util.zip.*;

/** Sweep <old.jar> <new.jar> <stdlib.jar> <eng classes> <repo> <shard> <shards> <out> : every place, every day of 2026 to 2030, old engine against new. */
public class Sweep {
    static final int NONE = Integer.MIN_VALUE;
    static final String[] P = {"Fajr", "Shuruq", "Dhuhr", "Asr", "Maghrib", "Isha"};
    static Function<Object[], Object> eng(String jar, String std, String cls) throws Exception {
        URLClassLoader l = new URLClassLoader(new URL[]{Path.of(cls).toUri().toURL(), Path.of(jar).toUri().toURL(), Path.of(std).toUri().toURL()}, ClassLoader.getPlatformClassLoader());
        @SuppressWarnings("unchecked") Function<Object[], Object> f = (Function<Object[], Object>) l.loadClass("Eng").getDeclaredConstructor().newInstance();
        return f;
    }
    static String t(int m) { return m == NONE ? "none" : (m < 0 || m >= 1440 ? m + "=" : "") + String.format("%02d:%02d", Math.floorMod(m, 1440) / 60, Math.floorMod(m, 60)); }
    static String at(int m, ZoneId z) { return m == NONE ? "none" : Instant.ofEpochSecond(m * 60L).atZone(z).toLocalDateTime().toString(); }

    public static void main(String[] v) throws Exception {
        String repo = v[4]; int shard = Integer.parseInt(v[5]), shards = Integer.parseInt(v[6]);
        Function<Object[], Object> old = eng(v[0], v[2], v[3]), neu = eng(v[1], v[2], v[3]);
        for (Function<Object[], Object> e : List.of(old, neu)) System.out.println(e.apply(new Object[]{"load", repo + "/shared/src/main/assets/timetables", repo + "/app/src/main/assets/tzmap.bin"}));
        System.out.println("zone data of this Java: " + java.time.zone.ZoneRulesProvider.getVersions("UTC").keySet());
        List<String[]> rows = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(v.length > 8 ? new FileInputStream(v[8]) : new GZIPInputStream(new FileInputStream(repo + "/shared/src/main/assets/gazetteer.bin")), "UTF-8"))) {
            for (String l; (l = r.readLine()) != null; ) { String[] f = l.split("\t", -1); if (f.length >= 11) rows.add(f); }
        }
        PrintWriter out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(v[7] + "/sweep-" + shard + ".tsv"), "UTF-8"));
        if (shard == 0) { PrintWriter z = new PrintWriter(v[7] + "/mapzones.txt"); for (String s : (String[]) neu.apply(new Object[]{"zones"})) z.println(s); z.close(); }
        long from = LocalDate.of(2026, 1, 1).toEpochDay(); int n = (int) (LocalDate.of(2031, 1, 1).toEpochDay() - from);
        AtomicLong days = new AtomicLong(), changed = new AtomicLong(), places = new AtomicLong(), zoneApart = new AtomicLong();
        ConcurrentHashMap<String, AtomicLong> odd = new ConcurrentHashMap<>();
        ExecutorService pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors()); List<Future<?>> all = new ArrayList<>();
        for (int i = shard; i < rows.size(); i += shards) { final int idx = i; final String[] f = rows.get(i);
            all.add(pool.submit(() -> { StringBuilder b = new StringBuilder();
                double lat = Integer.parseInt(f[3]) / 1e5, lon = Integer.parseInt(f[4]) / 1e5, el = Double.parseDouble(f[10]);
                String cc = f[5].isEmpty() ? null : f[5], region = "AE".equals(cc) ? (f[6].equals("03") ? "AE-DU" : "AE-OTHER") : null;
                String zo = (String) old.apply(new Object[]{"zone", lat, lon}), zm = (String) neu.apply(new Object[]{"zone", lat, lon});
                if (!zo.equals(zm)) b.append("MAP\t" + idx + "\t" + f[1] + "\t" + zo + "\t" + zm + "\n");
                String zn = "UA".equals(cc) && !"UA".equals(neu.apply(new Object[]{"country", zm})) ? "Europe/Kyiv" : zm; // (KnownZones.saved)
                if (!zn.equals(zo)) b.append("ZONE\t" + idx + "\t" + f[1] + "\t" + cc + "\t" + zo + "\t" + zn + "\n");
                if (!zm.equals(f[9])) { zoneApart.incrementAndGet(); b.append("LIST\t" + idx + "\t" + f[1] + "\t" + cc + "\t" + f[9] + "\t" + zm + "\n"); }
                Object[] ao = {"days", lat, lon, el, zo, cc, region, from - 1, n + 2}, an = ao.clone(); an[4] = zn;
                int[] o = (int[]) old.apply(ao), w = (int[]) neu.apply(an);
                ZoneId z = ZoneId.of(zn); String head = idx + "\t" + f[1] + "\t" + cc + "\t" + lat + "\t" + lon + "\t" + zn; String prof = null;
                for (int d = 1; d <= n; d++) { LocalDate day = LocalDate.ofEpochDay(from - 1 + d);
                    boolean diff = false;
                    for (int k = 0; k < 6; k++) if (o[d * 12 + k] != w[d * 12 + k] || o[d * 12 + 6 + k] != w[d * 12 + 6 + k]) { diff = true; changed.incrementAndGet();
                        b.append("DIFF\t" + head + "\t" + day + "\t" + P[k] + "\t" + t(o[d * 12 + k]) + "\t" + t(w[d * 12 + k]) + "\t" + at(o[d * 12 + 6 + k], z) + "\t" + at(w[d * 12 + 6 + k], z) + "\n"); }
                    boolean sample = (idx * 1826L + d) % 40009 == 0;
                    if (diff || sample) { if (prof == null) prof = (String) neu.apply(new Object[]{"profile", lat, lon, el, zn, cc, region});
                        double[] s = (double[]) neu.apply(new Object[]{"seconds", lat, lon, el, zn, cc, region, day.toEpochDay()}); StringBuilder q = new StringBuilder();
                        for (int k = 0; k < 6; k++) q.append(k > 0 ? "," : "").append(Double.isNaN(s[k]) ? "none" : String.format(Locale.ROOT, "%.2f", s[k] + s[6]));
                        q.append("\t"); for (int k = 0; k < 6; k++) q.append(k > 0 ? "," : "").append(w[d * 12 + 6 + k] == NONE ? "none" : w[d * 12 + 6 + k]);
                        b.append((diff ? "CHECK\t" : "SAMPLE\t") + head + "\t" + day + "\t" + el + "\t" + neu.apply(new Object[]{"ramadan", day.toEpochDay()}) + "\t" + prof + "\t" + q + "\n"); }
                    /* What must hold of any day, asked of both engines. */
                    for (int e = 0; e < 2; e++) { int[] a = e == 0 ? o : w; String who = e == 0 ? "old" : "new"; List<String> bad = new ArrayList<>();
                        int noon = a[d * 12 + 8]; LocalDateTime nl = noon == NONE ? null : Instant.ofEpochSecond(noon * 60L).atZone(z).toLocalDateTime();
                        if (nl == null || !nl.toLocalDate().equals(day) || nl.getHour() < 10 || nl.getHour() > 15) bad.add("noon not of its day");
                        int last = NONE; for (int k = 0; k < 6; k++) { int m = a[d * 12 + 6 + k]; if (m == NONE) continue; if (last != NONE && m < last) bad.add("out of order"); last = m; }
                        if (last != NONE && d < n + 1) for (int k = 0; k < 6; k++) { int m = a[(d + 1) * 12 + 6 + k]; if (m == NONE) continue; if (m < last) bad.add("runs past the next day's first"); break; }
                        for (int k = 0; k < 6; k++) { int m = a[d * 12 + 6 + k], y = a[(d - 1) * 12 + 6 + k], x = a[(d + 1) * 12 + 6 + k];
                            if (m == NONE && y != NONE && x != NONE) bad.add(P[k] + " missing between two days that have it");
                            if (m != NONE && k == 2 && y != NONE && Math.abs(m - y - 1440) > 2) bad.add("noon jumps");
                            if (m != NONE && y != NONE && x != NONE && Math.abs(lat) < 60 && Math.abs(2 * m - y - x) > 8) bad.add(P[k] + " leaps");
                            int s = a[d * 12 + k]; if (m != NONE) { LocalDateTime l = Instant.ofEpochSecond(m * 60L).atZone(z).toLocalDateTime(); if (l.getHour() * 60 + l.getMinute() != Math.floorMod(s, 1440)) bad.add(P[k] + " shown is not its moment"); } }
                        for (String s : bad) { long c = odd.computeIfAbsent(who + ": " + s, q -> new AtomicLong()).incrementAndGet(); if (c <= 400 || e == 1 && c <= 4000) b.append("ODD\t" + who + "\t" + s + "\t" + head + "\t" + day + "\n"); }
                    }
                }
                days.addAndGet(n); places.incrementAndGet(); synchronized (out) { out.print(b); }
                return null; })); }
        for (Future<?> q : all) q.get(); pool.shutdown(); out.close();
        System.out.println("places " + places + ", days " + days + " in each engine, times that differ " + changed + ", list's zone other than the map's " + zoneApart);
        new TreeMap<>(odd).forEach((k, c) -> System.out.println("ODD " + k + ": " + c));
    }
}
