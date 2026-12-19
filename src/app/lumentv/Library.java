package app.lumentv;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Owns the playlists and guide: merges any number of playlist sources, loads cached copies first so the
 * channels show up fast, downloads fresh ones in the background, and resolves channels to guide ids.
 */
final class Library {
    volatile List<Channel> channels = new ArrayList<>();
    volatile List<String> groups = new ArrayList<>();
    volatile Epg epg = new Epg();
    volatile String status = "";
    volatile boolean busy;
    volatile String error = "";   // what went wrong in the last refresh, "" if nothing
    volatile Runnable listener;   // called from a worker thread

    private static final long STALE_MS = 12L * 3600_000;

    private final Store store;
    private final Collections collections;
    private final List<String> tabs;
    private final File dir, epgFile, epgCache, pastedFile;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private volatile boolean queued;

    Library(Context c, Store store) {
        this.store = store;
        collections = new Collections(c);
        tabs = readTabs(c);
        dir = c.getFilesDir();
        epgFile = new File(dir, "guide.xml");
        epgCache = new File(dir, "guide.cache");
        pastedFile = new File(dir, "pasted.m3u");
        File legacy = new File(dir, "playlist.m3u");   // before there were several sources
        List<String> urls = store.playlistUrls();
        if (legacy.exists()) legacy.renameTo(urls.isEmpty() ? pastedFile : source(urls.get(0)));
        for (int i = 0; i < urls.size(); i++) {   // cached copies used to be numbered by position
            File numbered = new File(dir, "src_" + i + ".m3u");
            if (numbered.exists()) numbered.renameTo(source(urls.get(i)));
        }
    }

    /** The cached copy of one playlist, named after its address so it can't be confused with another's. */
    private File source(String url) { return new File(dir, "src_" + Integer.toHexString(url.hashCode()) + ".m3u"); }

    /** Playlist files in merge order: one per saved URL, then the pasted playlist. */
    private List<File> sourceFiles() {
        List<File> l = new ArrayList<>();
        for (String u : store.playlistUrls()) if (source(u).length() > 0) l.add(source(u));
        if (pastedFile.length() > 0) l.add(pastedFile);
        return l;
    }

    boolean hasPlaylist() { return !sourceFiles().isEmpty(); }

    /** Channels first, straight from the saved files; the guide follows without holding them up. */
    void loadCached() {
        io.execute(new Runnable() { @Override public void run() {
            loadPlaylistFiles();
            changed();
            loadEpg(false);
            changed();
        }});
    }

    /** Refreshes in the background when the last successful refresh was over 12 hours ago (called on launch and resume). */
    void refreshIfStale() {
        if (busy || queued) return;
        if (store.playlistUrl().isEmpty() && store.epgUrl().isEmpty()) return;
        if (System.currentTimeMillis() - store.lastRefresh() < STALE_MS) return;
        refresh();
    }

    /** Re-downloads the sources from the saved URLs. A pasted playlist (no URL) is just re-read. */
    void refresh() {
        queued = true;
        io.execute(new Runnable() { @Override public void run() {
            queued = false;
            busy = true;
            status = "Updating playlist…";
            error = "";
            changed();
            List<String> urls = store.playlistUrls();
            String playlistError = null, guideError = null;
            for (String url : urls) {
                File fresh = new File(source(url).getPath() + ".new");
                try {
                    Net.download(url, fresh);
                    if (!isPlaylist(fresh)) throw new IOException("that link didn't return a playlist");
                    replace(fresh, source(url));
                } catch (Exception e) {
                    playlistError = "Playlist: " + reason(e);   // keep the older copy of that source, if any
                } finally {
                    fresh.delete();
                }
            }
            deleteSources(urls);   // sources that were removed
            loadPlaylistFiles();

            String eu = store.epgUrl();
            if (!eu.isEmpty()) {
                status = summary() + " · updating guide…";
                changed();
                File fresh = new File(epgFile.getPath() + ".new");
                try {
                    Net.download(eu, fresh);
                    if (!isGuide(fresh)) throw new IOException("that link didn't return a guide");
                    replace(fresh, epgFile);
                    guideError = loadEpg(true);
                } catch (Exception e) {
                    guideError = "Guide: " + reason(e);
                } finally {
                    fresh.delete();
                }
            } else {
                epgFile.delete();
                epgCache.delete();
                epg = new Epg();
                resolve();
            }
            error = playlistError != null && guideError != null ? playlistError + " · " + guideError
                    : playlistError != null ? playlistError : guideError != null ? guideError : "";
            status = error;
            if (error.isEmpty()) store.setLastRefresh(System.currentTimeMillis());
            busy = false;
            changed();
        }});
    }

    private static String reason(Exception e) { return e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName(); }

    private static void replace(File from, File to) throws IOException {
        if (to.exists()) to.delete();
        if (!from.renameTo(to)) throw new IOException("could not save " + to.getName());
    }

    private static boolean isPlaylist(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) { return M3uParser.looksLikePlaylist(in); }
    }

    /** XMLTV, plain or gzipped. */
    private static boolean isGuide(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            byte[] head = new byte[4096];
            int n = 0, r;
            while (n < head.length && (r = in.read(head, n, head.length - n)) > 0) n += r;
            if (n >= 2 && head[0] == 0x1f && head[1] == (byte) 0x8b) return true;
            String s = new String(head, 0, n, "ISO-8859-1");
            return s.contains("<tv") || s.contains("<!DOCTYPE tv");
        }
    }

    private void deleteSources(List<String> keep) {
        Set<String> names = new HashSet<>();
        for (String u : keep) names.add(source(u).getName());
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) if (f.getName().startsWith("src_") && !names.contains(f.getName())) f.delete();
    }

    /** Returns false, leaving the old one alone, if the text is not a playlist. */
    boolean savePastedPlaylist(String text) {
        try {
            byte[] bytes = text.getBytes("UTF-8");
            if (!M3uParser.looksLikePlaylist(new java.io.ByteArrayInputStream(bytes))) return false;
            try (FileOutputStream o = new FileOutputStream(pastedFile)) { o.write(bytes); }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    void clear() {
        deleteSources(new ArrayList<String>());
        pastedFile.delete();
        epgFile.delete();
        epgCache.delete();
        channels = new ArrayList<>();
        groups = new ArrayList<>();
        epg = new Epg();
        status = "";
        error = "";
        changed();
    }

    String summary() {
        int n = channels.size();
        if (n == 0) return "No channels";
        int withGuide = 0;
        for (Channel c : channels) if (c.epgId != null && epg.byId.containsKey(c.epgId)) withGuide++;
        String s = String.format(Locale.US, "%,d channels", n);
        if (epg.programmes > 0) s += String.format(Locale.US, " · guide for %,d", withGuide);
        return s;
    }

    /** The curated tab list from assets/tabs.txt, or empty if there isn't one. */
    private static List<String> readTabs(Context c) {
        List<String> out = new ArrayList<>();
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(c.getAssets().open("tabs.txt"), "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty() && line.charAt(0) != '#') out.add(line);
            }
        } catch (Exception ignored) { }
        return out;
    }

    /** Reads every playlist source and merges them, dropping streams that appear more than once. */
    private void loadPlaylistFiles() {
        List<File> files = sourceFiles();
        if (files.isEmpty()) {
            channels = new ArrayList<>();
            groups = new ArrayList<>();
            return;
        }
        List<Channel> l = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (File f : files) {
            try (InputStream in = new FileInputStream(f)) {
                for (Channel c : M3uParser.parse(in)) if (seen.add(c.url)) l.add(c);
            } catch (Exception e) {
                status = "Playlist: " + e.getMessage();
            }
        }
        for (int i = 0; i < l.size(); i++) l.get(i).num = i + 1;
        Set<String> g = new LinkedHashSet<>(collections.apply(l));   // custom categories first (Tamil, Danish...)
        Set<String> present = new LinkedHashSet<>();
        for (Channel c : l) {
            if (c.groups == null) { c.groups = new ArrayList<>(1); c.groups.add(c.group); }
            present.addAll(c.groups);
        }
        if (tabs.isEmpty()) g.addAll(present);                    // no tabs.txt: show every category
        else for (String t : tabs) if (present.contains(t)) g.add(t);
        groups = new ArrayList<>(g);
        channels = l;
        resolve();
    }

    /** Loads the guide from the fast cache when the files haven't changed, otherwise parses the XML and re-caches. */
    private String loadEpg(boolean forceParse) {
        if (!epgFile.exists() || channels.isEmpty()) return null;
        List<File> inputs = sourceFiles();
        inputs.add(epgFile);
        long sig = GuideCache.signature(inputs);
        if (!forceParse) {
            Epg cached = GuideCache.read(epgCache, sig);
            if (cached != null) { epg = cached; resolve(); return null; }
        }
        Set<String> ids = new HashSet<>();
        Map<String, String> names = new HashMap<>();   // name key -> country ("" if unknown or mixed)
        for (Channel c : channels) {
            if (!c.tvgId.isEmpty()) ids.add(c.tvgId);
            String cc = countryOf(c.tvgId);
            for (String k : Epg.keys(c.name)) {
                String old = names.get(k);
                names.put(k, old == null || old.equals(cc) ? cc : "");
            }
        }
        String failed = null;
        try (InputStream in = new FileInputStream(epgFile)) {
            epg = EpgParser.parse(in, ids, names);
            GuideCache.write(epgCache, sig, epg);
        } catch (Exception e) {
            failed = "Guide: " + reason(e);
            status = failed;
        }
        resolve();
        return failed;
    }

    /** "SunTV.in@SD" -> "in"; "" when the id has no two-letter country suffix. */
    private static String countryOf(String tvgId) {
        int at = tvgId.indexOf('@'), dot = tvgId.lastIndexOf('.', at < 0 ? tvgId.length() : at);
        int end = at < 0 ? tvgId.length() : at;
        return dot >= 0 && end - dot - 1 == 2 ? tvgId.substring(dot + 1, end).toLowerCase(Locale.ROOT) : "";
    }

    /** Points each channel at its guide entry: by tvg-id first, then by matching display name. */
    private void resolve() {
        Epg e = epg;
        for (Channel c : channels) {
            if (!c.tvgId.isEmpty() && e.byId.containsKey(c.tvgId)) c.epgId = c.tvgId;
            else {
                c.epgId = null;
                for (String k : Epg.keys(c.name)) {
                    String id = e.nameToId.get(k);
                    if (id != null) { c.epgId = id; break; }
                }
            }
        }
    }

    private void changed() {
        Runnable r = listener;
        if (r != null) r.run();
    }
}
