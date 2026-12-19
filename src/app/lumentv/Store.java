package app.lumentv;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Small SharedPreferences wrapper: sources, favorites, recents and the last watched channel. */
final class Store {
    private final SharedPreferences sp;

    Store(Context c) { sp = c.getSharedPreferences("lumen", Context.MODE_PRIVATE); }

    /** Playlist addresses, one per line. */
    String playlistUrl() { return sp.getString("playlistUrl", ""); }
    List<String> playlistUrls() {
        List<String> out = new ArrayList<>();
        for (String s : playlistUrl().split("\\s+")) if (!s.isEmpty() && !out.contains(s)) out.add(s);
        return out;
    }
    String epgUrl() { return sp.getString("epgUrl", ""); }
    /** @param playlistUrls one or more addresses separated by new lines or spaces */
    void setSources(String playlistUrls, String epgUrl) {
        StringBuilder b = new StringBuilder();
        for (String s : playlistUrls.split("\\s+")) {
            if (s.isEmpty() || ("\n" + b + "\n").contains("\n" + s + "\n")) continue;
            if (b.length() > 0) b.append('\n');
            b.append(s);
        }
        sp.edit().putString("playlistUrl", b.toString()).putString("epgUrl", epgUrl.trim()).apply();
    }

    long lastRefresh() { return sp.getLong("lastRefresh", 0); }
    void setLastRefresh(long t) { sp.edit().putLong("lastRefresh", t).apply(); }

    String lastChannel() { return sp.getString("last", ""); }
    void setLastChannel(String url) { sp.edit().putString("last", url).apply(); }

    Set<String> favorites() { return new HashSet<>(sp.getStringSet("favs", new HashSet<String>())); }
    boolean isFavorite(String url) { return sp.getStringSet("favs", new HashSet<String>()).contains(url); }
    boolean toggleFavorite(String url) {
        Set<String> s = favorites();
        boolean now = !s.remove(url);
        if (now) s.add(url);
        sp.edit().putStringSet("favs", s).apply();
        return now;
    }

    List<String> recents() {
        String v = sp.getString("recents", "");
        List<String> out = new ArrayList<>();
        if (!v.isEmpty()) for (String s : v.split("\n")) out.add(s);
        return out;
    }
    void addRecent(String url) {
        List<String> l = recents();
        l.remove(url);
        l.add(0, url);
        while (l.size() > 20) l.remove(l.size() - 1);
        StringBuilder b = new StringBuilder();
        for (String s : l) { if (b.length() > 0) b.append('\n'); b.append(s); }
        sp.edit().putString("recents", b.toString()).apply();
    }
}
