package app.lumentv;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Plain data holders. Kept in one file so the data layer is easy to read. */
final class Channel {
    String name = "";
    String logo = "";
    String group = "Other";          // first category, shown under the name
    List<String> groups;             // every category from group-title (split on ";"), or null
    String url = "";
    String tvgId = "";
    String epgId;   // resolved against the guide after both are loaded
    int num;        // 1-based position in the playlist
    List<String> tags;   // extra categories from assets/collections.txt, or null
}

final class Program {
    long start, end;   // epoch millis
    String title, desc;
}

final class Epg {
    final Map<String, List<Program>> byId = new HashMap<>();
    final Map<String, String> nameToId = new HashMap<>();
    int programmes;

    static String norm(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = Character.toLowerCase(s.charAt(i));
            if (Character.isLetterOrDigit(c)) b.append(c);
        }
        return b.toString();
    }

    /**
     * Name keys used to pair playlist channels with guide channels: quality and region tags like
     * "(576p)" or "[Geo-blocked]" are dropped, and variants without trailing "HD", "SD" or "TV" are
     * added ("Sun TV HD" also matches "Sun").
     */
    static List<String> keys(String name) {
        String k = norm(name.replaceAll("\\([^)]*\\)|\\[[^\\]]*\\]", " "));
        List<String> out = new ArrayList<>(3);
        if (!k.isEmpty()) out.add(k);
        String v = k;
        while (v.length() > 5 && (v.endsWith("hd") || v.endsWith("sd") || v.endsWith("tv"))) {
            v = v.substring(0, v.length() - 2);
            out.add(v);
        }
        return out;
    }

    List<Program> of(Channel c) {
        if (c == null || c.epgId == null) return null;
        return byId.get(c.epgId);
    }

    Program now(Channel c, long t) {
        List<Program> l = of(c);
        if (l == null) return null;
        for (int i = 0; i < l.size(); i++) {
            Program p = l.get(i);
            if (p.start <= t && t < p.end) return p;
        }
        return null;
    }

    Program next(Channel c, long t) {
        List<Program> l = of(c);
        if (l == null) return null;
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).start > t) return l.get(i);
        }
        return null;
    }

    /** Programs overlapping [from, to), with "no information" fillers (title == null) in the gaps. */
    List<Program> blocks(Channel c, long from, long to) {
        List<Program> out = new ArrayList<>();
        List<Program> l = of(c);
        long cursor = from;
        if (l != null) {
            for (int i = 0; i < l.size(); i++) {
                Program p = l.get(i);
                if (p.end <= from) continue;
                if (p.start >= to) break;
                if (p.start > cursor) out.add(filler(cursor, p.start));
                out.add(p);
                cursor = Math.max(cursor, p.end);
            }
        }
        if (cursor < to) out.add(filler(cursor, to));
        return out;
    }

    private static Program filler(long a, long b) {
        Program p = new Program();
        p.start = a;
        p.end = b;
        return p;
    }
}
