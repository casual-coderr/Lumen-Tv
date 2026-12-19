package app.lumentv;

import android.content.Context;
import android.net.wifi.WifiManager;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Tiny HTTP server so playlists can be entered from a phone instead of the remote.
 * Only runs while the Setup screen is open. Every request that shows or changes anything needs the
 * six-digit code on the TV, so other devices on the network (and web pages open on them) can't use it.
 * Traffic is plain HTTP: it is meant for your home network.
 */
final class WebSetup {
    interface Callback {
        void onSave(String playlistUrl, String epgUrl, String pastedPlaylist);
        void onRefresh();
        String currentPlaylistUrl();
        String currentEpgUrl();
        String status();
        /** The code or its availability changed; redraw the Setup screen. */
        void onCodeChanged();
    }

    private static final int MAX_TRIES = 5;
    private static final long LOCK_MS = 30_000;

    private final Context ctx;
    private final Callback cb;
    private volatile ServerSocket server;
    int port;
    private final SecureRandom random = new SecureRandom();
    private volatile String code = "";
    private int wrong;
    private long lockedUntil;

    WebSetup(Context ctx, Callback cb) { this.ctx = ctx; this.cb = cb; }

    boolean running() { return server != null; }

    void start() {
        if (server != null) return;
        for (int p = 8080; p < 8090; p++) {
            try {
                server = new ServerSocket(p);
                port = p;
                break;
            } catch (Exception ignored) { }
        }
        final ServerSocket s = server;
        if (s == null) return;
        newCode();
        wrong = 0;
        Thread t = new Thread(new Runnable() { @Override public void run() {
            while (!s.isClosed()) {
                try {
                    Socket c = s.accept();
                    c.setSoTimeout(8000);
                    handle(c);
                } catch (Exception ignored) { }
            }
        }}, "lumen-setup");
        t.setDaemon(true);
        t.start();
    }

    void stop() {
        ServerSocket s = server;
        server = null;
        if (s != null) try { s.close(); } catch (Exception ignored) { }
    }

    /** The six digits to type on the phone, shown on the TV. */
    String code() { return code; }

    private void newCode() { code = String.format(Locale.US, "%06d", random.nextInt(1_000_000)); }

    /** Checks a code from the phone. Repeated wrong guesses replace the code and pause for a while. */
    private synchronized String check(String given) {
        if (System.currentTimeMillis() < lockedUntil) return "Too many wrong codes. Wait half a minute.";
        if (given.equals(code)) { wrong = 0; return null; }
        if (given.isEmpty()) return "";
        if (++wrong >= MAX_TRIES) {
            wrong = 0;
            lockedUntil = System.currentTimeMillis() + LOCK_MS;
            newCode();
            cb.onCodeChanged();
            return "Too many wrong codes. The TV now shows a new one.";
        }
        return "That code doesn't match the one on the TV.";
    }

    /** "http://192.168.1.20:8080", or null when there is no network address or the server isn't running. */
    String address() {
        String ip = null;
        try {
            WifiManager w = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            int a = w.getConnectionInfo().getIpAddress();
            if (a != 0) ip = (a & 0xff) + "." + ((a >> 8) & 0xff) + "." + ((a >> 16) & 0xff) + "." + ((a >> 24) & 0xff);
        } catch (Exception ignored) { }
        if (ip == null) {
            try {
                for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                    for (InetAddress ia : Collections.list(ni.getInetAddresses())) {
                        if (!ia.isLoopbackAddress() && ia instanceof Inet4Address) ip = ia.getHostAddress();
                    }
                }
            } catch (Exception ignored) { }
        }
        return ip == null || server == null ? null : "http://" + ip + ":" + port;
    }

    private void handle(Socket c) throws Exception {
        try {
            InputStream in = c.getInputStream();
            ByteArrayOutputStream head = new ByteArrayOutputStream();
            int b;
            while ((b = in.read()) >= 0) {   // read up to the blank line that ends the headers
                head.write(b);
                int n = head.size();
                if (n >= 4) {
                    byte[] a = head.toByteArray();
                    if (a[n - 4] == '\r' && a[n - 3] == '\n' && a[n - 2] == '\r' && a[n - 1] == '\n') break;
                }
                if (n > 16384) return;
            }
            String h = head.toString("ISO-8859-1");
            String requestLine = h.substring(0, Math.max(0, h.indexOf('\r')));
            int len = 0;
            for (String line : h.split("\r\n")) {
                if (line.toLowerCase().startsWith("content-length:")) len = Integer.parseInt(line.substring(15).trim());
            }
            if (len > 8_000_000) return;
            byte[] body = new byte[len];
            for (int off = 0; off < len; ) {
                int n = in.read(body, off, len - off);
                if (n < 0) break;
                off += n;
            }
            String target = requestLine.split(" ").length > 1 ? requestLine.split(" ")[1] : "/";
            int q = target.indexOf('?');
            String path = q < 0 ? target : target.substring(0, q);
            boolean post = requestLine.startsWith("POST");
            Map<String, String> f = form(post ? new String(body, "UTF-8") : q < 0 ? "" : target.substring(q + 1));
            String given = f.containsKey("k") ? f.get("k").trim() : "";
            String denied = check(given);
            String note = "";
            if (denied == null && post) {
                if (path.equals("/save")) {
                    String pl = f.containsKey("playlist") ? f.get("playlist").trim() : "";
                    String ep = f.containsKey("epg") ? f.get("epg").trim() : "";
                    String tx = f.containsKey("text") ? f.get("text").trim() : "";
                    if (pl.isEmpty() && tx.isEmpty()) note = "Add a playlist URL or paste a playlist.";
                    else if (!tx.isEmpty() && !M3uParser.looksLikePlaylist(new ByteArrayInputStream(tx.getBytes("UTF-8"))))
                        note = "The pasted text isn't a playlist. Nothing was changed.";
                    else { cb.onSave(pl, ep, tx); note = "Saved. Your TV is loading the channels."; }
                } else if (path.equals("/refresh")) {
                    cb.onRefresh();
                    note = "Refreshing.";
                }
            }
            byte[] page = (denied == null ? page(note) : codePage(denied)).getBytes("UTF-8");
            OutputStream out = c.getOutputStream();
            out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + page.length
                    + "\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").getBytes("ISO-8859-1"));
            out.write(page);
            out.flush();
        } finally {
            try { c.close(); } catch (Exception ignored) { }
        }
    }

    private static Map<String, String> form(String body) throws Exception {
        Map<String, String> m = new HashMap<>();
        for (String kv : body.split("&")) {
            int eq = kv.indexOf('=');
            if (eq > 0) m.put(URLDecoder.decode(kv.substring(0, eq), "UTF-8"), URLDecoder.decode(kv.substring(eq + 1), "UTF-8"));
        }
        return m;
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String head() {
        return "<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<title>Lumen setup</title><style>"
                + "body{background:#000;color:#fff;font:17px -apple-system,Segoe UI,Roboto,sans-serif;margin:0;padding:32px 20px;max-width:560px;margin:auto}"
                + "h1{font-weight:600;font-size:32px;margin:0 0 6px}p{color:#8e8e93;margin:0 0 24px}"
                + "label{display:block;color:#8e8e93;font-size:13px;margin:18px 0 6px}"
                + "input,textarea{width:100%;box-sizing:border-box;background:#1c1c1e;border:0;border-radius:12px;color:#fff;padding:14px;font:inherit}"
                + "textarea{height:120px}button{margin-top:22px;width:100%;background:#fff;color:#000;border:0;border-radius:12px;padding:14px;font:inherit;font-weight:600}"
                + "button.g{background:#1c1c1e;color:#fff;margin-top:10px}.n{color:#30d158;margin-bottom:12px}"
                + "</style><h1>Lumen</h1>";
    }

    private static String codePage(String note) {
        return head() + "<p>Enter the code shown on your TV.</p>"
                + (note.isEmpty() ? "" : "<div class=n>" + esc(note) + "</div>")
                + "<form method=get action=/><input name=k inputmode=numeric maxlength=6 autocomplete=off>"
                + "<button>Continue</button></form>";
    }

    private String page(String note) {
        String key = "<input type=hidden name=k value=" + code + ">";
        String status = cb.status();
        return head() + "<p>Send your playlist to the TV.</p>"
                + (note.isEmpty() ? "" : "<div class=n>" + esc(note) + "</div>")
                + (status.isEmpty() ? "" : "<p>" + esc(status) + "</p>")
                + "<form method=post action=/save>" + key
                + "<label>Playlist URLs (.m3u / .m3u8), one per line</label><textarea name=playlist style='height:90px' autocapitalize=off>" + esc(cb.currentPlaylistUrl()) + "</textarea>"
                + "<label>Guide URL (XMLTV, optional)</label><input name=epg value=\"" + esc(cb.currentEpgUrl()) + "\" inputmode=url autocapitalize=off>"
                + "<label>Or paste a playlist (merged with the URLs above)</label><textarea name=text></textarea>"
                + "<button>Save and load</button></form>"
                + "<form method=post action=/refresh>" + key + "<button class=g>Refresh now</button></form>";
    }
}
