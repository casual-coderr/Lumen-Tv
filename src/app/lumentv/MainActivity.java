package app.lumentv;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.List;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;

/** One activity, four layers: video, then Browse / Guide / Setup overlays, plus a channel banner. */
public class MainActivity extends Activity {
    static final int PLAY = 0, BROWSE = 1, GUIDE = 2, SETUP = 3, SEARCH = 4;

    Store store;
    Library lib;
    WebSetup web;
    Channel current;
    private List<Channel> playList;
    String playName;
    private TunerStrip tuner;
    private int mode = PLAY;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private SurfaceView surface;
    private boolean surfaceReady;
    private ExoPlayer player;
    private int attempts;
    private BrowseView browse;
    private GuideView guide;
    private SetupView setup;
    private SearchView search;
    private boolean pendingOk;
    private InfoBanner banner;
    private TextView toastView, statusView;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Ui.init(this);
        ImageLoader.dir = new java.io.File(getCacheDir(), "logos");
        ImageLoader.dir.mkdirs();
        store = new Store(this);
        lib = new Library(this, store);
        web = new WebSetup(this, new WebSetup.Callback() {
            @Override public void onSave(final String pl, final String ep, final String text) {
                ui.post(new Runnable() { @Override public void run() {
                    if (!text.isEmpty()) lib.savePastedPlaylist(text);   // pasted text is merged with any URLs
                    store.setSources(pl, ep);
                    lib.refresh();
                }});
            }
            @Override public void onRefresh() { ui.post(new Runnable() { @Override public void run() { lib.refresh(); } }); }
            @Override public String currentPlaylistUrl() { return store.playlistUrl(); }
            @Override public String currentEpgUrl() { return store.epgUrl(); }
            @Override public String status() { return lib.status.isEmpty() ? lib.summary() : lib.status; }
            @Override public void onCodeChanged() { ui.post(new Runnable() { @Override public void run() { setup.invalidate(); } }); }
        });

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        surface = new SurfaceView(this);
        root.addView(surface, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        surface.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder h) { surfaceReady = true; if (current != null && player == null) play(); }
            @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) { }
            @Override public void surfaceDestroyed(SurfaceHolder h) { surfaceReady = false; release(); }
        });

        banner = new InfoBanner(this, this);
        banner.setAlpha(0f);
        root.addView(banner, new FrameLayout.LayoutParams(-1, (int) Ui.dp(190), Gravity.BOTTOM));

        tuner = new TunerStrip(this, this);
        tuner.setVisibility(View.GONE);
        root.addView(tuner, new FrameLayout.LayoutParams(-1, (int) Ui.dp(250), Gravity.BOTTOM));

        browse = new BrowseView(this, this);
        guide = new GuideView(this, this);
        setup = new SetupView(this, this);
        search = new SearchView(this, this);
        for (View v : new View[]{browse, guide, setup, search}) {
            v.setVisibility(View.GONE);
            root.addView(v, new FrameLayout.LayoutParams(-1, -1));
        }

        statusView = pill(20, 0x00000000);
        statusView.setVisibility(View.GONE);
        root.addView(statusView, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        toastView = pill(17, 0xCC2C2C2E);
        toastView.setAlpha(0f);
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        tl.topMargin = (int) Ui.dp(28);
        root.addView(toastView, tl);
        setContentView(root);

        lib.listener = new Runnable() { @Override public void run() { ui.post(new Runnable() { @Override public void run() { onLibraryChanged(); } }); } };
        browse.reload();
        lib.loadCached();
        lib.refreshIfStale();
        ui.postDelayed(tick, 30000);
    }

    private TextView pill(float sp, int bg) {
        TextView t = new TextView(this);
        t.setTypeface(Ui.regular);
        t.setTextColor(Color.WHITE);
        t.setTextSize(sp);
        t.setPadding((int) Ui.dp(18), (int) Ui.dp(9), (int) Ui.dp(18), (int) Ui.dp(9));
        GradientDrawable g = new GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(Ui.dp(22));
        t.setBackground(g);
        return t;
    }

    private final Runnable tick = new Runnable() { @Override public void run() {
        banner.invalidate();
        browse.invalidate();
        guide.invalidate();
        ui.postDelayed(this, 30000);
    }};

    // ---------- library ----------

    private List<Channel> shownChannels;

    private String shownError = "";

    private void onLibraryChanged() {
        if (!lib.error.equals(shownError)) {
            shownError = lib.error;
            if (!shownError.isEmpty()) toast(shownError);
        }
        // Rebuild the tabs only when the channel list itself changed, so a guide arriving later doesn't reset your place.
        if (shownChannels != lib.channels) { shownChannels = lib.channels; browse.reload(); }
        else browse.invalidate();
        setup.invalidate();
        guide.invalidate();
        banner.invalidate();
        if (current == null && !lib.channels.isEmpty() && mode != SETUP) {
            Channel last = null;
            for (Channel c : lib.channels) if (c.url.equals(store.lastChannel())) last = c;
            if (last != null) tune(last, null);
            else openBrowse();
        } else if (current == null && lib.channels.isEmpty() && !lib.hasPlaylist() && !lib.busy && mode == PLAY) {
            openSetup();   // first run
        } else if (current == null && mode == SETUP && !lib.channels.isEmpty() && !lib.busy) {
            openBrowse();  // playlist just arrived from the phone
        }
    }

    // ---------- playback ----------

    void tune(Channel c, List<Channel> list) {
        hideTuner();
        current = c;
        if (list != null) playList = list;
        store.setLastChannel(c.url);
        store.addRecent(c.url);
        attempts = 0;
        banner.set(c);
        showBanner();
        play();
    }

    /** Position of c in l: the same object if present (playlists can repeat a URL), else the first with the same URL. */
    static int indexOf(List<Channel> l, Channel c) {
        if (c == null) return -1;
        int byUrl = -1;
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i) == c) return i;
            if (byUrl < 0 && l.get(i).url.equals(c.url)) byUrl = i;
        }
        return byUrl;
    }

    private void step(int dir) {
        List<Channel> l = playList != null && !playList.isEmpty() ? playList : lib.channels;
        if (l.isEmpty() || current == null) return;
        int i = Math.max(0, indexOf(l, current));
        tune(l.get((i + dir + l.size()) % l.size()), l);
    }

    private void play() {
        release();
        if (current == null || !surfaceReady) return;
        setStatus("Tuning…");
        try {
            DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                    .setUserAgent(Net.UA).setAllowCrossProtocolRedirects(true)
                    .setConnectTimeoutMs(15000).setReadTimeoutMs(20000);
            final ExoPlayer p = new ExoPlayer.Builder(this)
                    .setMediaSourceFactory(new DefaultMediaSourceFactory(http)).build();
            player = p;
            p.setVideoSurfaceView(surface);
            p.addListener(new Player.Listener() {
                @Override public void onPlaybackStateChanged(int state) {
                    if (player != p) return;
                    if (state == Player.STATE_BUFFERING) setStatus(p.getCurrentPosition() > 0 ? "Buffering…" : "Tuning…");
                    else if (state == Player.STATE_READY) { setStatus(null); attempts = 0; }
                    else if (state == Player.STATE_ENDED) retry();
                }
                @Override public void onVideoSizeChanged(VideoSize v) {
                    fit((int) (v.width * v.pixelWidthHeightRatio), v.height);
                }
                @Override public void onPlayerError(PlaybackException e) {
                    if (player == p) retry();
                }
            });
            p.setMediaItem(MediaItem.fromUri(current.url));
            p.setPlayWhenReady(true);
            p.prepare();
        } catch (Exception e) {
            retry();
        }
    }

    private void retry() {
        final Channel c = current;
        release();
        if (attempts++ < 2) {
            setStatus("Reconnecting…");
            ui.postDelayed(new Runnable() { @Override public void run() { if (current == c && player == null) play(); } }, 2000);
        } else {
            setStatus("This channel isn't playing");
        }
    }

    private void release() {
        ExoPlayer m = player;
        player = null;
        if (m != null) try { m.release(); } catch (Exception ignored) { }
    }

    /** Letterbox the video to its aspect ratio inside the screen. */
    private void fit(int vw, int vh) {
        if (vw <= 0 || vh <= 0) return;
        float sw = root.getWidth(), sh = root.getHeight();
        float s = Math.min(sw / vw, sh / vh);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (vw * s), (int) (vh * s), Gravity.CENTER);
        surface.setLayoutParams(lp);
    }

    private void setStatus(String s) {
        if (s == null) { statusView.setVisibility(View.GONE); return; }
        statusView.setText(s);
        statusView.setVisibility(mode == PLAY ? View.VISIBLE : View.GONE);
    }

    // ---------- overlays ----------

    void showBanner() {
        if (mode != PLAY) return;
        banner.animate().cancel();
        banner.animate().alpha(1f).setDuration(150).start();
        ui.removeCallbacks(hideBanner);
        ui.postDelayed(hideBanner, 5000);
    }

    private final Runnable hideBanner = new Runnable() { @Override public void run() { banner.animate().alpha(0f).setDuration(300).start(); } };

    private void show(View v) {
        banner.animate().cancel();
        banner.setAlpha(0f);
        statusView.setVisibility(View.GONE);
        for (View o : new View[]{browse, guide, setup, search}) o.setVisibility(o == v ? View.VISIBLE : View.GONE);
        v.setAlpha(0f);
        v.animate().alpha(1f).setDuration(140).start();
    }

    void openBrowse() {
        mode = BROWSE;
        web.stop();
        browse.onShow();
        show(browse);
    }

    void openGuide(List<Channel> channels) { openGuide(channels, current); }

    void openGuide(List<Channel> channels, Channel focus) {
        mode = GUIDE;
        guide.open(channels, focus);
        show(guide);
    }

    void openSetup() {
        mode = SETUP;
        web.start();
        setup.open();
        show(setup);
    }

    void openSearch() {
        mode = SEARCH;
        web.stop();
        search.open();
        show(search);
    }

    void openSettings() { openSetup(); }

    void closeOverlay() {
        mode = PLAY;
        web.stop();
        for (View o : new View[]{browse, guide, setup, search}) o.setVisibility(View.GONE);
        showBanner();
    }

    void toast(String s) {
        toastView.setText(s);
        toastView.animate().cancel();
        toastView.setAlpha(1f);
        toastView.animate().alpha(0f).setStartDelay(1600).setDuration(300).start();
    }

    // ---------- keys ----------

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        boolean ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER;
        if (ok) {   // short press = select, long press = toggle favorite
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                if (e.getRepeatCount() == 0) { pendingOk = true; if (mode == PLAY && tunerOpen()) armTuner(); }
                else if (e.getRepeatCount() == 1 && pendingOk) { pendingOk = false; longOk(); }
            } else if (pendingOk) {
                pendingOk = false;
                if (mode != PLAY) routeKey(code);
                else if (tunerOpen()) confirmTuner();
                else openBrowse();
            }
            return true;
        }
        if (mode == PLAY && tunerOpen()) {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
            if (tunerKey(code)) return true;
        }
        if (e.getAction() != KeyEvent.ACTION_DOWN) return mode != PLAY || super.dispatchKeyEvent(e);
        if (code == KeyEvent.KEYCODE_BACK) {
            if (mode == PLAY) finish();
            else if (mode == BROWSE && browse.zone == 1) { browse.zone = 0; browse.invalidate(); }   // Back climbs to the tab bar first
            else if (mode == SEARCH) openBrowse();
            else if (mode == SETUP && current == null) { if (lib.channels.isEmpty()) finish(); else openBrowse(); }
            else if (current != null) closeOverlay();
            else if (mode == BROWSE) finish();
            else openBrowse();
            return true;
        }
        if (mode != PLAY) return routeKey(code) || super.dispatchKeyEvent(e);

        return playKey(e, code);
    }

    // ---------- tuner strip ----------

    private final Runnable tunerConfirm = new Runnable() { @Override public void run() { confirmTuner(); } };

    private boolean tunerOpen() { return tuner.getVisibility() == View.VISIBLE; }

    /** Left/Right while a channel is playing: show the strip and rest on the previous or next channel. */
    private void tunerStep(int dir) {
        List<Channel> l = playList != null && !playList.isEmpty() ? playList : lib.channels;
        if (l.isEmpty() || current == null) return;
        if (!tunerOpen()) {
            tuner.open(l, Math.max(0, indexOf(l, current)), playName);
            banner.animate().cancel();
            banner.setAlpha(0f);
            ui.removeCallbacks(hideBanner);
            tuner.setAlpha(0f);
            tuner.setVisibility(View.VISIBLE);
            tuner.animate().alpha(1f).setDuration(140).start();
        }
        tuner.move(dir);
        armTuner();
    }

    private void armTuner() {
        ui.removeCallbacks(tunerConfirm);
        ui.postDelayed(tunerConfirm, TunerStrip.TOTAL_MS);
        tuner.restartTimer();
    }

    /** Load the highlighted channel now (OK, or the countdown ran out). */
    private void confirmTuner() {
        if (!tunerOpen()) return;
        Channel c = tuner.selected();
        List<Channel> l = tuner.list();
        if (c == null || c == current) { hideTuner(); showBanner(); }
        else tune(c, l);
    }

    private void hideTuner() {
        ui.removeCallbacks(tunerConfirm);
        if (tuner == null || !tunerOpen()) return;
        tuner.animate().cancel();
        tuner.setVisibility(View.GONE);
    }

    private boolean tunerKey(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_CHANNEL_DOWN: tuner.move(-1); armTuner(); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_CHANNEL_UP: tuner.move(1); armTuner(); return true;
            case KeyEvent.KEYCODE_DPAD_UP: armTuner(); return true;   // keep the strip open
            case KeyEvent.KEYCODE_DPAD_DOWN: {   // guide, opened on the highlighted channel
                Channel c = tuner.selected();
                List<Channel> l = tuner.list();
                hideTuner();
                openGuide(l, c);
                return true;
            }
            case KeyEvent.KEYCODE_BACK: hideTuner(); return true;   // cancel, stay on the current channel
            default: hideTuner(); return false;                     // any other key dismisses it and does its normal job
        }
    }

    private boolean routeKey(int code) {
        if (mode == BROWSE) return browse.onKey(code);
        if (mode == GUIDE) {
            if (code == KeyEvent.KEYCODE_GUIDE) { closeOverlay(); return true; }
            return guide.onKey(code);
        }
        if (mode == SEARCH) return search.onKey(code);
        if (mode == SETUP) return setup.onKey(code);
        return false;
    }

    private void longOk() {
        if (mode == BROWSE) browse.onLongOk();
        else if (mode == SEARCH) search.onLongOk();
        else if (mode == GUIDE) guide.onLongOk();
        else if (mode == PLAY) {   // the highlighted tile if the strip is open, else what is playing
            Channel c = tunerOpen() ? tuner.selected() : current;
            if (c == null) return;
            toast(store.toggleFavorite(c.url) ? "Added to Favorites" : "Removed from Favorites");
            if (tunerOpen()) { tuner.invalidate(); armTuner(); }
            else showBanner();
        }
    }

    private boolean playKey(KeyEvent e, int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_CHANNEL_DOWN: tunerStep(-1); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_CHANNEL_UP: tunerStep(1); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_GUIDE:
            case KeyEvent.KEYCODE_MENU:
                openGuide(playList != null && !playList.isEmpty() ? playList : lib.channels);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_INFO:
                showBanner();
                return true;
            default:
                return super.dispatchKeyEvent(e);
        }
    }

    // ---------- lifecycle ----------

    @Override protected void onStart() {
        super.onStart();
        if (mode == SETUP) web.start();
        lib.refreshIfStale();
        if (current != null && surfaceReady && player == null) play();
    }

    @Override protected void onStop() {
        super.onStop();
        hideTuner();
        release();
        web.stop();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        ui.removeCallbacksAndMessages(null);
        lib.listener = null;
    }
}
