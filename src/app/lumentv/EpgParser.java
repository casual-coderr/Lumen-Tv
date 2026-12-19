package app.lumentv;

import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.zip.GZIPInputStream;

/**
 * Streams an XMLTV guide (plain or gzip) and keeps only programmes for channels in the playlist,
 * within a window around "now", so even very large guide files stay cheap in memory.
 */
final class EpgParser {
    private static final long PAST = 3L * 3600_000, FUTURE = 36L * 3600_000;

    /**
     * @param tvgIds      tvg-ids in the playlist
     * @param keyCountry  playlist name keys (see Epg.keys) mapped to their country code, "" when unknown
     */
    static Epg parse(InputStream raw, Set<String> tvgIds, Map<String, String> keyCountry) throws Exception {
        Fuzzy fuzzy = new Fuzzy(keyCountry);
        Set<String> exact = new HashSet<>();          // playlist keys that have an exact guide name
        Map<String, Float> best = new HashMap<>();    // playlist key -> score of its current fuzzy pairing
        BufferedInputStream in = new BufferedInputStream(raw, 1 << 16);
        in.mark(2);
        int b0 = in.read(), b1 = in.read();
        in.reset();
        InputStream src = (b0 == 0x1f && b1 == 0x8b) ? new GZIPInputStream(in, 1 << 16) : in;

        Epg epg = new Epg();
        Set<String> keep = new HashSet<>();
        XmlPullParser p = Xml.newPullParser();
        p.setInput(src, null);
        long now = System.currentTimeMillis();
        String chId = null;
        List<String> names = new ArrayList<>();
        Program cur = null;
        String curCh = null;
        SimpleDateFormat fmt = new SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US);
        SimpleDateFormat fmtUtc = new SimpleDateFormat("yyyyMMddHHmmss", Locale.US);
        fmtUtc.setTimeZone(TimeZone.getTimeZone("UTC"));

        for (int ev = p.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = p.next()) {
            if (ev == XmlPullParser.START_TAG) {
                String n = p.getName();
                if (n.equals("channel")) {
                    chId = p.getAttributeValue(null, "id");
                    names.clear();
                } else if (n.equals("display-name") && chId != null) {
                    names.add(p.nextText());
                } else if (n.equals("programme")) {
                    cur = null;
                    curCh = p.getAttributeValue(null, "channel");
                    if (curCh != null && keep.contains(curCh)) {
                        long s = time(p.getAttributeValue(null, "start"), fmt, fmtUtc);
                        long e = time(p.getAttributeValue(null, "stop"), fmt, fmtUtc);
                        if (e > now - PAST && s < now + FUTURE && e > s) {
                            cur = new Program();
                            cur.start = s;
                            cur.end = e;
                        }
                    }
                } else if (cur != null && n.equals("title") && cur.title == null) {
                    cur.title = p.nextText().trim();
                } else if (cur != null && n.equals("desc") && cur.desc == null) {
                    cur.desc = p.nextText().trim();
                }
            } else if (ev == XmlPullParser.END_TAG) {
                String n = p.getName();
                if (n.equals("channel") && chId != null) {
                    boolean want = tvgIds.contains(chId);
                    int dot = chId.lastIndexOf('.');
                    String gc = dot >= 0 && chId.length() - dot - 1 == 2 ? chId.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
                    Map<String, Float> hits = new HashMap<>();
                    for (String nm : names) {
                        List<String> ks = Epg.keys(nm);
                        for (int i = 0; i < ks.size(); i++) {
                            String k = ks.get(i);
                            if (keyCountry.containsKey(k)) { want = true; exact.add(k); }
                            if (i == 0) epg.nameToId.put(k, chId);   // exact name wins over the "HD"-less variant
                            else epg.nameToId.putIfAbsent(k, chId);
                            fuzzy.match(k, gc, hits);
                        }
                    }
                    for (Map.Entry<String, Float> h : hits.entrySet()) {   // close-but-not-identical names, 80%+ similar
                        String pk = h.getKey();
                        Float prev = best.get(pk);
                        if (exact.contains(pk) || (prev != null && prev >= h.getValue())) continue;
                        best.put(pk, h.getValue());
                        epg.nameToId.put(pk, chId);
                        want = true;
                    }
                    if (want) keep.add(chId);
                    chId = null;
                } else if (n.equals("programme") && cur != null) {
                    if (cur.title == null || cur.title.isEmpty()) cur.title = "Untitled";
                    List<Program> l = epg.byId.get(curCh);
                    if (l == null) { l = new ArrayList<>(); epg.byId.put(curCh, l); }
                    l.add(cur);
                    epg.programmes++;
                    cur = null;
                }
            }
        }
        for (List<Program> l : epg.byId.values()) {
            Collections.sort(l, new Comparator<Program>() {
                @Override public int compare(Program a, Program b) { return Long.compare(a.start, b.start); }
            });
        }
        return epg;
    }

    private static long time(String s, SimpleDateFormat withZone, SimpleDateFormat utc) {
        if (s == null) return 0;
        try {
            s = s.trim();
            if (s.length() <= 14) return utc.parse(s.length() == 14 ? s : (s + "00000000000000").substring(0, 14)).getTime();
            return withZone.parse(s).getTime();
        } catch (Exception e) {
            return 0;
        }
    }
}
