package app.lumentv;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The parsed guide saved in a compact binary file, so starting the app doesn't mean unzipping and
 * re-reading tens of megabytes of XML. It is only used when the playlist and guide files are unchanged.
 */
final class GuideCache {
    private static final int MAGIC = 0x4C554D47, VERSION = 1;

    /** A fingerprint of the files the cache was built from. */
    static long signature(List<File> files) {
        long h = 17;
        for (File f : files) h = h * 31 + f.length() * 7 + f.lastModified();
        return h;
    }

    static void write(File file, long sig, Epg epg) {
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file), 1 << 16))) {
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeLong(sig);
            out.writeInt(epg.programmes);
            out.writeInt(epg.byId.size());
            for (Map.Entry<String, List<Program>> e : epg.byId.entrySet()) {
                out.writeUTF(e.getKey());
                out.writeInt(e.getValue().size());
                for (Program p : e.getValue()) {
                    out.writeLong(p.start);
                    out.writeLong(p.end);
                    out.writeUTF(cut(p.title, 300));
                    out.writeUTF(p.desc == null ? "" : cut(p.desc, 600));
                }
            }
            out.writeInt(epg.nameToId.size());
            for (Map.Entry<String, String> e : epg.nameToId.entrySet()) {
                out.writeUTF(e.getKey());
                out.writeUTF(e.getValue());
            }
        } catch (Exception e) {
            file.delete();
        }
    }

    /** Returns the cached guide, or null if there is none or it was built from different files. */
    static Epg read(File file, long sig) {
        if (!file.exists()) return null;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file), 1 << 16))) {
            if (in.readInt() != MAGIC || in.readInt() != VERSION || in.readLong() != sig) return null;
            Epg epg = new Epg();
            epg.programmes = in.readInt();
            int channels = in.readInt();
            for (int i = 0; i < channels; i++) {
                String id = in.readUTF();
                int n = in.readInt();
                List<Program> l = new ArrayList<>(n);
                for (int j = 0; j < n; j++) {
                    Program p = new Program();
                    p.start = in.readLong();
                    p.end = in.readLong();
                    p.title = in.readUTF();
                    String d = in.readUTF();
                    p.desc = d.isEmpty() ? null : d;
                    l.add(p);
                }
                epg.byId.put(id, l);
            }
            int names = in.readInt();
            for (int i = 0; i < names; i++) epg.nameToId.put(in.readUTF(), in.readUTF());
            return epg;
        } catch (Exception e) {
            return null;
        }
    }

    private static String cut(String s, int max) { return s.length() <= max ? s : s.substring(0, max); }
}
