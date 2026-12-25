package local.termclock;

import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.view.MotionEvent;
import android.view.View;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Moves only while the lock screen is lit and visible; otherwise it is redrawn only when something shown has changed. */
final class TermView extends View {
    private static final long DECODE_MS = 520, BLINK_MS = 530, FLOW_MS = 1200, STEP_MS = FLOW_MS / (Term.BAR + 8);
    private final Term term = new Term();
    boolean unplugged;
    int demo = -1;                                        // preview only: pretend battery level
    private boolean attached, armed, failed, charging, running;
    boolean preview;
    private boolean tap, busy;
    private int page, grip;                               // grip: 0 = not decided, 1 = swiping pages, 2 = leave this touch alone
    private float shift;
    private MotionEvent last;
    private long sampled, opened;
    private float downX, downY;
    private long checked;
    private long started = -100000, flowStart = -100000;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if ("android.intent.action.BATTERY_CHANGED".equals(a)) battery(i);
            else if ("android.intent.action.SCREEN_OFF".equals(a)) { armed = true; page = 0; rest(); }
            else { if ("android.intent.action.SCREEN_ON".equals(a)) wake(); refresh(); }
        }
    };
    private final Runnable tick = new Runnable() { @Override public void run() { refresh(); schedule(); } };

    TermView(Context c) {
        super(c);
        String v = prop("ro.crdroid.build.version");                       // hidden from ordinary apps, such as the preview
        term.os = "crDroid" + (v.isEmpty() || v.equals("?") ? "" : " " + v) + ", Android " + prop("ro.build.version.release");
        String k = System.getProperty("os.version", "?"); term.kernel = k.length() > 32 ? k.substring(0, k.lastIndexOf('-', 32) > 0 ? k.lastIndexOf('-', 32) : 32) : k;
        try { term.mono = c.getSharedPreferences("termclock", 0).getBoolean("grey", true); } catch (Throwable e) { L.log("theme not read: " + e); }
        refresh();
    }

    private static String prop(String n) {
        try { return (String) Class.forName("android.os.SystemProperties").getMethod("get", String.class).invoke(null, n); } catch (Throwable e) { return "?"; }
    }

    private final Runnable noteLoader = new Runnable() { @Override public void run() { loadNotes(); } };

    /** Called from any thread when a notification comes or goes. Ignored while nobody is looking; waking the screen reloads the list. */
    void notesChanged() { if (running) { removeCallbacks(noteLoader); postDelayed(noteLoader, 400); } }

    private void loadNotes() { if (attached && !preview) try { Notes.load(this, DateFormat.is24HourFormat(getContext())); } catch (Throwable e) { L.log("no notification log: " + e); } }

    void setNotes(List<Notes.Line> l) {
        boolean same = l.size() == term.notes.size();
        for (int i = 0; same && i < l.size(); i++) { Notes.Line a = l.get(i), b = term.notes.get(i); same = a.time.equals(b.time) && a.app.equals(b.app) && a.rest.equals(b.rest) && a.more.equals(b.more) && a.color == b.color; }
        if (same) return;
        term.notes = l; if (!l.isEmpty()) term.eye.lookAt(-1, 6, Math.max(SystemClock.uptimeMillis(), started + DECODE_MS) + 1700); invalidate();
    }

    void sampleNotes() {
        List<Notes.Line> l = new ArrayList<>(); String[][] s = {{"10:41", "whatsapp", ": 3 new", "com.whatsapp"}, {"10:38", "gmail", ": 1 new", "com.google.android.gm"}, {"10:12", "youtube", ": 2 new", "com.google.android.youtube"}};
        for (String[] x : s) { Notes.Line n = new Notes.Line(); n.time = x[0]; n.app = x[1]; n.rest = x[2]; n.color = AppColor.of(getContext().getPackageManager(), x[3], 0); l.add(n); } l.get(2).more = "  (+1 more)"; setNotes(l);
    }

    private void schedule() { removeCallbacks(tick); if (attached) postDelayed(tick, 60000 - System.currentTimeMillis() % 60000 + 20); }

    /** The name in the prompt. Change it with: adb shell settings put global termclock_prompt me@phone */
    private String who() {
        String s = null; try { s = Settings.Global.getString(getContext().getContentResolver(), "termclock_prompt"); } catch (Throwable e) { /* use the default */ }
        if (s == null || s.trim().isEmpty()) s = "user@" + prop("ro.product.device"); s = s.trim(); return s.length() > 24 ? s.substring(0, 24) : s;
    }

    private void refresh() {
        term.who = who(); Date d = new Date(); boolean h24 = DateFormat.is24HourFormat(getContext());
        String t = new SimpleDateFormat(h24 ? "HH:mm" : "hh:mm", Locale.ENGLISH).format(d);
        String day = new SimpleDateFormat("EEEE", Locale.ENGLISH).format(d).toLowerCase(Locale.ENGLISH);
        loadNotes();
        long m = SystemClock.elapsedRealtime() / 60000; String up = (m >= 1440 ? m / 1440 + "d " : "") + (m >= 60 ? m / 60 % 24 + "h " : "") + m % 60 + "m";
        if (t.equals(term.time) && day.equals(term.day) && up.equals(term.up)) return;
        term.time = t; term.day = day; term.up = up; term.date = new SimpleDateFormat("yyyy.MM.dd", Locale.ENGLISH).format(d);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo(); ((ActivityManager) getContext().getSystemService("activity")).getMemoryInfo(mi);
        term.ram = String.format(Locale.ENGLISH, "%.1f / %.1f GB", (mi.totalMem - mi.availMem) / 1073741824f, mi.totalMem / 1073741824f);
        setContentDescription(t + ", " + day); invalidate();
    }

    private void battery(Intent i) {
        int level = i.getIntExtra("level", 0) * 100 / Math.max(1, i.getIntExtra("scale", 100));
        if (demo >= 0) level = demo;
        term.millivolts = i.getIntExtra("voltage", 0);
        String temp = String.format(Locale.ENGLISH, "%.1f\u00B0C", i.getIntExtra("temperature", 0) / 10f);
        boolean plug = i.getIntExtra("plugged", 0) != 0 && !unplugged, now = plug && i.getIntExtra("status", 0) == 2;
        if (level == term.batt && temp.equals(term.temp) && plug == term.plugged && now == charging) return;
        if (now && !charging) flowStart = SystemClock.uptimeMillis();                       // just plugged in
        term.plugged = plug; charging = now;
        term.batt = level; term.temp = temp; invalidate();
    }

    void replay() { started = flowStart = opened = SystemClock.uptimeMillis(); start(); }

    private void open(int p) {
        page = (p + Term.PAGES) % Term.PAGES; term.powers = 0; sampled = 0; opened = SystemClock.uptimeMillis(); performHapticFeedback(4);
        if (ValueAnimator.areAnimatorsEnabled()) replay(); else start();
    }

    /** Fresh numbers for the htop and music pages, about once a second while they are open. */
    private void sample() {
        final int want = page; if (busy || want != Term.HTOP && want != Term.MUSIC || sampled > 0 && SystemClock.uptimeMillis() - sampled < 950) return;
        busy = true; sampled = SystemClock.uptimeMillis(); final Context c = getContext(); final int mv = term.millivolts; final boolean ch = charging; final Stats.Song old = term.song;
        Notes.worker.execute(new Runnable() { @Override public void run() {
            Stats.Sys a = null; Stats.Song b = null;
            try { if (want == Term.HTOP) a = Stats.sys(c, mv, ch); else b = Stats.song(c, old); } catch (Throwable e) { if (!told) { told = true; L.log("page " + want + " has no data: " + e); } }
            final Stats.Sys sys = a; final Stats.Song song = b;
            post(new Runnable() { @Override public void run() {
                busy = false; if (song != null) term.song = song;
                if (sys != null) { term.sys = sys; if (term.powers == Stats.N) System.arraycopy(term.power, 1, term.power, 0, Stats.N - 1); else term.powers++; term.power[term.powers - 1] = sys.watts; }
                invalidate();
            } });
        } });
    }
    private volatile boolean told;

    void sampleSong() { Stats.Song s = new Stats.Song(); s.real = s.playing = true; s.title = "Event Horizon"; s.artist = "Example Artist"; s.album = "Spaghettified"; s.length = 247000; s.pos = 108000; s.at = SystemClock.elapsedRealtime(); s.volume = 0.6f; term.song = s; }

    private void press(int b) {
        final Stats.Song s = term.song; performHapticFeedback(1); if (s.control == null) return;
        try {
            if (b < 0) s.control.getTransportControls().skipToPrevious(); else if (b > 0) s.control.getTransportControls().skipToNext(); else if (s.playing) s.control.getTransportControls().pause(); else s.control.getTransportControls().play();
        } catch (Throwable e) { L.log("music button: " + e); }
        sampled = SystemClock.uptimeMillis() - 600;            // look again soon, once the player has reacted
        next(400);
    }

    /** Holding a finger still on the clock switches between colour and black and white. */
    private final Runnable hold = new Runnable() {
        @Override public void run() {
            if (!tap || last == null) return;
            tap = false; grip = 2; MotionEvent c = last; last = null; c.setAction(3);
            try { getRootView().dispatchTouchEvent(c); } catch (Throwable e) { /* the lock screen may notice the long press too */ }
            grip = 3; term.mono = !term.mono; performHapticFeedback(0);
            try { getContext().getSharedPreferences("termclock", 0).edit().putBoolean("grey", term.mono).apply(); } catch (Throwable e) { L.log("theme not saved: " + e); }
            if (ValueAnimator.areAnimatorsEnabled()) replay(); else invalidate();
        }
    };

    /** Sideways swipes on the clock change the page, taps replay the effect or press a music button. Returns 0 to leave the touch alone, 1 to cancel it for the lock screen, 2 to keep it here. */
    int watchTouch(MotionEvent e) {
        int a = e.getActionMasked(); float x = e.getRawX(), y = e.getRawY(), dp = getResources().getDisplayMetrics().density;
        if (a == 0) {
            int[] p = new int[2]; getLocationOnScreen(p); tap = x >= p[0] && x < p[0] + getWidth() && y >= p[1] && y < p[1] + getHeight() && seen() && interactive() && (preview || locked());
            grip = tap ? 0 : 2; downX = x; downY = y; shift = 0; removeCallbacks(hold); last = null;
            if (tap && !(page == Term.MUSIC && term.button(x - p[0], y - p[1]) != 9)) { last = MotionEvent.obtain(e); postDelayed(hold, 350); }
            return 0;
        }
        float dx = x - downX, dy = y - downY;
        if (grip == 3) { if (a != 2) { grip = 2; tap = false; } return 2; }                    // the theme was just switched
        if (a != 2 || Math.hypot(dx, dy) > 12 * dp) removeCallbacks(hold);
        if (a == 2) {
            if (Math.hypot(dx, dy) > 12 * dp) tap = false;
            if (grip == 0 && Math.abs(dy) > 14 * dp && Math.abs(dy) > Math.abs(dx) * 0.7f) grip = 2;                     // up or down belongs to the lock screen
            if (grip == 0 && Math.abs(dx) > 18 * dp && Math.abs(dx) > Math.abs(dy) * 1.5f) { grip = 1; return 1; }
            if (grip != 1) return 0;
            shift = dx * 0.6f; invalidate(); return 2;
        }
        int was = grip; boolean tapped = tap && a == 1 && e.getEventTime() - e.getDownTime() < 300; grip = 2; tap = false;
        if (was == 1) { shift = 0; if (a == 1 && Math.abs(dx) > 45 * dp) open(page + (dx < 0 ? 1 : -1)); else invalidate(); return 2; }
        if (!tapped) return 0;
        int[] at = new int[2]; getLocationOnScreen(at); int t = term.tab(x - at[0], y - at[1]);
        if (t >= 0 && t < Term.PAGES) { open(t); return 1; }
        if (page == Term.MUSIC) { int[] p = new int[2]; getLocationOnScreen(p); int b = term.button(x - p[0], y - p[1]); if (b != 9) { press(b); return 1; } }
        if (ValueAnimator.areAnimatorsEnabled()) replay();
        return 0;
    }

    private void start() { running = true; checked = 0; invalidate(); }

    /** Screen off, unlocked or removed: one last still picture, then nothing runs. */
    private void rest() { removeCallbacks(frame); if (running) { running = false; invalidate(); } }

    /** Runs only while the lock screen is lit. Paused while something covers the clock. */
    private final Runnable frame = new Runnable() {
        @Override public void run() {
            if (!running) return;
            long now = SystemClock.uptimeMillis();
            if (now - checked >= 1000) {
                checked = now; if (!attached || !interactive()) { rest(); return; }
                if (!preview && !locked()) { if (SystemClock.elapsedRealtime() < 180000) { checked = 0; next(1000); } else rest(); return; }      // right after a restart the lock screen reports itself late
            }
            if (seen()) invalidate(); else if (preview) running = false; else next(500);
        }
    };

    private void next(long ms) { removeCallbacks(frame); postDelayed(frame, ms); }

    private boolean seen() {
        if (getWindowVisibility() != 0) return false;
        for (Object v = this; v instanceof View; v = ((View) v).getParent()) if (((View) v).getVisibility() != 0 || ((View) v).getAlpha() < 0.01f) return false;
        return true;
    }

    private boolean locked() { KeyguardManager k = (KeyguardManager) getContext().getSystemService("keyguard"); return k != null && k.isKeyguardLocked(); }

    @Override public void onVisibilityAggregated(boolean v) { super.onVisibilityAggregated(v); if (v && attached && !running && interactive()) start(); }

    private boolean interactive() { PowerManager pm = (PowerManager) getContext().getSystemService("power"); return pm != null && pm.isInteractive(); }

    private int late;
    private final Runnable waker = new Runnable() { @Override public void run() { if (attached) wake(); } };

    private void wake() {
        if (!armed) return;
        if (!interactive()) { if (late++ < 6) postDelayed(waker, 300); return; }          // always-on display stays still; a slow wake-up is tried again
        armed = false; late = 0;
        if (ValueAnimator.areAnimatorsEnabled()) replay(); else start();
    }

    @Override public void onScreenStateChanged(int s) { super.onScreenStateChanged(s); if (s == 0) { armed = true; page = 0; rest(); } else if (s == 1) { late = 0; refresh(); wake(); } }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow(); if (attached) return; attached = true;
        try {
            IntentFilter f = new IntentFilter();
            for (String a : new String[]{"BATTERY_CHANGED", "SCREEN_ON", "SCREEN_OFF", "TIME_SET", "TIMEZONE_CHANGED"}) f.addAction("android.intent.action." + a);
            Intent now = getContext().registerReceiver(receiver, f, 4);   // 4 = not exported
            if (now != null && "android.intent.action.BATTERY_CHANGED".equals(now.getAction())) battery(now);
        } catch (Throwable e) { L.log("no live updates: " + e); }
        if (!preview) try { Notes.watch(this); Taps.watch(this); } catch (Throwable e) { L.log("no tap to replay: " + e); }
        refresh(); schedule();
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow(); attached = running = false; removeCallbacks(noteLoader); removeCallbacks(tick); removeCallbacks(frame);
        try { getContext().unregisterReceiver(receiver); } catch (Throwable e) { /* was not registered */ }
    }

    @Override protected void onMeasure(int ws, int hs) {
        int w = View.MeasureSpec.getSize(ws); if (w <= 0) w = getResources().getDisplayMetrics().widthPixels;
        setMeasuredDimension(w, term.layout(w, getResources().getDisplayMetrics().density));
    }

    @Override protected void onDraw(Canvas c) {
        if (failed) return;
        try {
            long now = SystemClock.uptimeMillis(), e = now - started, f = now - flowStart;
            boolean decoding = running && e < DECODE_MS, flowing = running && charging && page <= Term.HTOP && ValueAnimator.areAnimatorsEnabled(), raining = running && page == Term.MATRIX && now - opened < Term.RAIN_MS && ValueAnimator.areAnimatorsEnabled();
            term.flow = f % FLOW_MS / 1000f; term.glow = flowing ? Math.min(1f, f / 1000f) : 0f; term.age = now - opened;
            if (running) sample();
            boolean alive = running && page == 0 && ValueAnimator.areAnimatorsEnabled(); term.now = now; term.awake = running;
            if (alive) term.eye.think(now, grip == 1 ? shift / Math.max(1, getWidth()) : Float.NaN, term.sleepy());
            c.save(); c.translate(shift, 0); term.draw(c, page, decoding ? e / (float) DECODE_MS : 1f, !running || e / BLINK_MS % 2 == 1); c.restore();
            if (decoding) postInvalidateOnAnimation(); else if (running) next(raining ? 66 : flowing ? (page == 0 ? STEP_MS : FLOW_MS / 24) : page == 0 ? Math.min(BLINK_MS - e % BLINK_MS, alive ? term.eye.quiet(now) : 1000) : 1000);
        } catch (Throwable t) { failed = true; L.log("drawing stopped: " + t); }
    }
}
