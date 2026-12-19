package app.lumentv;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pairs guide channel names with playlist channel names when they are close but not identical
 * ("Puthiya Thalaimurai" / "Puthiya Thalimurai"). A pair needs a similarity of at least 85%, the same numbers in both
 * names (so "Star Sports 1" never matches "Star Sports 2"), and compatible countries when both are known.
 */
final class Fuzzy {
    static final float MIN = 0.85f;   // 80% let through wrong pairs like "Sur TV" / "Sun TV" on real data
    private static final int MIN_LEN = 8;     // shorter names are too easy to confuse; they must match exactly

    private final Map<String, String> country;                       // playlist key -> country code or ""
    private final Map<Character, List<String>> byFirst = new HashMap<>();

    /** @param keyCountry playlist name keys (see Epg.keys) with their country code, "" when unknown */
    Fuzzy(Map<String, String> keyCountry) {
        country = keyCountry;
        for (String k : keyCountry.keySet()) {
            if (k.length() < MIN_LEN) continue;
            List<String> l = byFirst.get(k.charAt(0));
            if (l == null) { l = new ArrayList<>(); byFirst.put(k.charAt(0), l); }
            l.add(k);
        }
    }

    /** Adds every playlist key that is at least MIN similar to {@code guideKey} to {@code out} with its score. */
    void match(String guideKey, String guideCountry, Map<String, Float> out) {
        if (guideKey.length() < MIN_LEN) return;
        List<String> cands = byFirst.get(guideKey.charAt(0));
        if (cands == null) return;
        String digits = digits(guideKey);
        for (String pk : cands) {
            int max = Math.max(pk.length(), guideKey.length());
            int allowed = (int) (max * (1 - MIN) + 1e-6);
            if (Math.abs(pk.length() - guideKey.length()) > allowed) continue;
            String pc = country.get(pk);
            if (pc != null && !pc.isEmpty() && !guideCountry.isEmpty() && !pc.equals(guideCountry)) continue;
            if (!digits(pk).equals(digits)) continue;
            int d = distance(pk, guideKey, allowed);
            if (d <= allowed) out.put(pk, 1f - d / (float) max);
        }
    }

    static String digits(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) if (Character.isDigit(s.charAt(i))) b.append(s.charAt(i));
        return b.toString();
    }

    /** Levenshtein distance, giving up (returning max + 1) once it can't come in under {@code max}. */
    static int distance(String a, String b, int max) {
        int n = a.length(), m = b.length();
        int[] prev = new int[m + 1], cur = new int[m + 1];
        for (int j = 0; j <= m; j++) prev[j] = j;
        for (int i = 1; i <= n; i++) {
            cur[0] = i;
            int rowMin = cur[0];
            for (int j = 1; j <= m; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
                if (cur[j] < rowMin) rowMin = cur[j];
            }
            if (rowMin > max) return max + 1;
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[m];
    }
}
