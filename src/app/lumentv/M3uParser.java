package app.lumentv;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses extended M3U playlists (#EXTINF with tvg-id, tvg-logo, group-title attributes). */
final class M3uParser {
    private static final Pattern ATTR = Pattern.compile("([\\w-]+)=\"([^\"]*)\"");

    static List<Channel> parse(InputStream in) throws IOException {
        List<Channel> out = new ArrayList<>();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"), 1 << 16);
        Channel pending = null;
        String extGroup = null;
        String line;
        while ((line = r.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty()) continue;
            if (line.charAt(0) == '﻿') line = line.substring(1);
            if (line.startsWith("#EXTINF")) {
                pending = new Channel();
                int comma = lastTopLevelComma(line);
                String head = comma >= 0 ? line.substring(0, comma) : line;
                if (comma >= 0) pending.name = line.substring(comma + 1).trim();
                Matcher m = ATTR.matcher(head);
                while (m.find()) {
                    String k = m.group(1).toLowerCase();
                    String v = m.group(2).trim();
                    if (k.equals("tvg-id")) pending.tvgId = v;
                    else if (k.equals("tvg-logo")) pending.logo = v;
                    else if (k.equals("group-title") && !v.isEmpty()) setGroups(pending, v);
                    else if (k.equals("tvg-name") && pending.name.isEmpty()) pending.name = v;
                }
                if (extGroup != null && pending.group.equals("Other")) pending.group = extGroup;
            } else if (line.startsWith("#EXTGRP:")) {
                extGroup = line.substring(8).trim();
            } else if (line.charAt(0) == '#') {
                // other directives (#EXTM3U, #EXTVLCOPT, ...) are ignored
            } else {
                Channel c = pending != null ? pending : new Channel();
                c.url = line;
                if (c.name.isEmpty()) c.name = line;
                c.num = out.size() + 1;
                out.add(c);
                pending = null;
            }
        }
        return out;
    }

    /** True when there is at least one stream address, so a web page or error message is not taken for a playlist. */
    static boolean looksLikePlaylist(InputStream in) throws IOException {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"), 1 << 16);
        String line;
        boolean first = true;
        while ((line = r.readLine()) != null) {
            line = line.replace("\uFEFF", "").trim();
            if (line.isEmpty()) continue;
            if (first && line.charAt(0) == '<') return false;   // HTML or XML
            first = false;
            if (line.charAt(0) != '#' && line.matches("[A-Za-z][A-Za-z0-9+.-]*://\\S.*")) return true;
        }
        return false;
    }

    /** group-title may hold several categories separated by ";" (iptv-org does this). */
    private static void setGroups(Channel c, String v) {
        List<String> l = new ArrayList<>();
        for (String g : v.split(";")) { g = g.trim(); if (!g.isEmpty() && !l.contains(g)) l.add(g); }
        if (l.isEmpty()) return;
        c.group = l.get(0);
        c.groups = l;
    }

    /** The comma that separates attributes from the display name, ignoring commas inside quotes. */
    private static int lastTopLevelComma(String s) {
        boolean quoted = false;
        int idx = -1;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"') quoted = !quoted;
            else if (c == ',' && !quoted) { idx = i; break; }
        }
        return idx;
    }
}
