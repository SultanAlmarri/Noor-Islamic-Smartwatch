import com.noor.prayer.*; import java.nio.file.*; import java.time.*; import java.util.*;
/** The watch's own reckoning on a Java whose zone data is Android 13's (2022a): what the phone sent, and what was chosen on the watch. */
public class AsShipped {
  static final String[][] P = {{"Kyiv","50.4501","30.5234","Europe/Kyiv","UA"},{"Ciudad Juarez","31.7202","-106.4608","America/Ciudad_Juarez","MX"},{"Coyhaique","-45.5752","-72.0662","America/Coyhaique","CL"},{"Qostanay","53.2144","63.6246","Asia/Qostanay","KZ"},{"Kanton","-2.8108","-171.6756","Pacific/Kanton","KI"},
    {"Dubai","25.2048","55.2708","Asia/Dubai","AE"},{"London","51.5074","-0.1278","Europe/London","GB"},{"Simferopol","44.9572","34.1108","Europe/Simferopol","UA"}};
  static final String[] SENT = {"2027-01-15T10:00:00Z","2027-07-15T10:00:00Z"};
  public static void main(String[] a) throws Exception {
    Path d = Path.of(a[1]); Files.createDirectories(d);
    if (a[0].equals("write")) { for (String[] p : P) for (String s : SENT) { long at = Instant.parse(s).toEpochMilli();
        String z = ZoneId.of(p[3]).getRules().getOffset(Instant.ofEpochMilli(at)).getId();
        WatchConfig c = WatchConfig.Companion.decode("v=1\nlat="+p[1]+"\nlon="+p[2]+"\nzone="+p[3]+"\nzoneOffset="+z+"\nplaceEn="+p[0]+"\nprofile=mwl\nh24=true\nupdated="+at+"\ncc="+p[4]+"\n");
        if (!c.getZoneId().equals(p[3])) throw new IllegalStateException(p[3]);
        Files.writeString(d.resolve(p[0]+"-"+s.substring(0,10)+".txt"), c.encode()); }
      return; }
    StringBuilder o = new StringBuilder();
    for (String[] p : P) {
      for (String s : SENT) line(o, p[0]+", sent "+s.substring(0,10), WatchConfig.Companion.decode(Files.readString(d.resolve(p[0]+"-"+s.substring(0,10)+".txt"))));
      LocalSetup hand = LocalSetup.Companion.decode("v=1\nlat="+p[1]+"\nlon="+p[2]+"\nzone="+p[3]+"\nnameEn="+p[0]+"\ncc="+p[4]+"\ngps=false\n");
      WatchConfig c = hand.toConfig(Instant.parse(SENT[0]).toEpochMilli(), ZoneId.systemDefault(), true, id -> null);
      line(o, p[0]+", chosen on the watch", WatchConfig.Companion.decode(c.encode()));
    }
    Files.writeString(Path.of(a[2]), o.toString());
    System.out.println("zone data "+java.time.zone.ZoneRulesProvider.getVersions("Asia/Dubai").keySet()+", the watch's clock "+ZoneId.systemDefault()+": "+a[2]);
  }
  static void line(StringBuilder o, String what, WatchConfig c) {
    for (LocalDate d = LocalDate.of(2027,1,1); d.getYear() == 2027; d = d.plusDays(1)) { o.append(what).append('\t').append(d);
      for (Prayer p : Prayer.values()) { Instant i = c.day(d).instant(p); o.append('\t').append(i == null ? "none" : i.atZone(c.getZone()).toLocalTime().toString().substring(0,5) + " " + i.getEpochSecond()); }
      o.append('\n'); } }
}
