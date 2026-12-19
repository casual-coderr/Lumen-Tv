package app.lumentv;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Extra categories defined in assets/collections.txt and collections.local.txt (tvg-id lists and name keywords). */
final class Collections {
    private static final class Rule {
        final Set<String> ids = new HashSet<>();
        final List<String> keywords = new ArrayList<>();
    }

    private final Map<String, Rule> rules = new LinkedHashMap<>();

    Collections(Context c) {
        read(c, "collections.txt");
        read(c, "collections.local.txt");   // personal additions, not in git; usually absent
    }

    private void read(Context c, String asset) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open(asset), "UTF-8"))) {
            Rule cur = null;
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.charAt(0) == '#') continue;
                if (line.charAt(0) == '[' && line.endsWith("]")) {
                    String name = line.substring(1, line.length() - 1).trim();
                    cur = rules.get(name);
                    if (cur == null) rules.put(name, cur = new Rule());
                } else if (cur != null) {
                    if (line.charAt(0) == '~') cur.keywords.add(line.substring(1).trim().toLowerCase(Locale.ROOT));
                    else cur.ids.add(line);
                }
            }
        } catch (Exception ignored) { }
    }

    /** Tags matching channels and returns the names of the collections that ended up non-empty. */
    List<String> apply(List<Channel> channels) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Channel ch : channels) {
            String lower = ch.name.toLowerCase(Locale.ROOT);
            for (Map.Entry<String, Rule> e : rules.entrySet()) {
                Rule r = e.getValue();
                // an id without "@feed" in the file (e.g. "DR1.dk") also matches every feed of that channel ("DR1.dk@SD")
                int at = ch.tvgId.indexOf('@');
                boolean hit = !ch.tvgId.isEmpty() && (r.ids.contains(ch.tvgId) || (at > 0 && r.ids.contains(ch.tvgId.substring(0, at))));
                for (int i = 0; !hit && i < r.keywords.size(); i++) hit = lower.contains(r.keywords.get(i));
                if (!hit) continue;
                if (ch.tags == null) ch.tags = new ArrayList<>(2);
                ch.tags.add(e.getKey());
                Integer n = counts.get(e.getKey());
                counts.put(e.getKey(), n == null ? 1 : n + 1);
            }
        }
        List<String> out = new ArrayList<>();
        for (String name : rules.keySet()) if (counts.containsKey(name)) out.add(name);   // file order, not match order
        return out;
    }
}
