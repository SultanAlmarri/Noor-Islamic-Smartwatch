import java.io.*; import java.nio.*; import java.nio.file.*; import java.time.*; import java.time.zone.*; import java.util.*; import java.util.concurrent.*; import java.util.regex.*;
/** java.time's zones from IANA's own compiled files (zic -b fat) and from nowhere else: <tzif.dir> as the release <tzif.version>; and the newest, <tzif.now>, under "now/<name>". */
public class TzifZones extends ZoneRulesProvider {
    static final Path DIR = Path.of(System.getProperty("tzif.dir")), NOW = Path.of(System.getProperty("tzif.now")); static final String V = System.getProperty("tzif.version");
    final Set<String> ids = new HashSet<>(); final ConcurrentHashMap<String, ZoneRules> kept = new ConcurrentHashMap<>();
    public TzifZones() { try { for (Path d : List.of(DIR, NOW)) try (var w = Files.walk(d)) { w.filter(Files::isRegularFile).forEach(p -> ids.add((d == NOW ? "now/" : "") + d.relativize(p).toString().replace('\\', '/'))); } } catch (IOException e) { throw new UncheckedIOException(e); } ids.add("UTC"); }
    protected Set<String> provideZoneIds() { return ids; }
    protected NavigableMap<String, ZoneRules> provideVersions(String z) { return new TreeMap<>(Map.of(V, provideRules(z, false))); }
    protected ZoneRules provideRules(String z, boolean c) { return kept.computeIfAbsent(z, k -> { try { return k.equals("UTC") ? ZoneRules.of(ZoneOffset.UTC) : read(k.startsWith("now/") ? NOW.resolve(k.substring(4)) : DIR.resolve(k)); } catch (IOException e) { throw new UncheckedIOException(e); } }); }
    static ZoneRules read(Path p) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(p)); int at = 0; int[] h = null;
        for (int round = 0; round < 2; round++) { h = new int[6]; for (int i = 0; i < 6; i++) h[i] = b.getInt(at + 20 + 4 * i); at += 44; if (round == 0) at += h[3] * 5 + h[4] * 6 + h[5] + h[2] * 8 + h[1] + h[0]; }
        int n = h[3], types = h[4]; int kinds = at + 8 * n, ty = kinds + n; ZoneOffset[] off = new ZoneOffset[types]; for (int i = 0; i < types; i++) off[i] = ZoneOffset.ofTotalSeconds(b.getInt(ty + 6 * i));
        ZoneOffset now = off[0], first = null; List<ZoneOffsetTransition> l = new ArrayList<>(); long from = Instant.parse("1980-01-01T00:00:00Z").getEpochSecond(), last = Long.MIN_VALUE;
        for (int i = 0; i < n; i++) { long t = b.getLong(at + 8 * i); ZoneOffset o = off[b.get(kinds + i)]; last = t; if (t <= from) { now = o; continue; } if (first == null) first = now; if (!o.equals(now)) { l.add(ZoneOffsetTransition.of(LocalDateTime.ofEpochSecond(t, 0, now), now, o)); now = o; } }
        // (After 2037 the files have a rule in words; no day after 2030 is asked for.)
        return ZoneRules.of(first == null ? now : first, first == null ? now : first, List.of(), l, List.of());
    }
}
