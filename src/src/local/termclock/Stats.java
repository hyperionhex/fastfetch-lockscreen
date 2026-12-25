package local.termclock;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.app.ActivityManager;
import android.os.BatteryManager;
import android.os.StatFs;
import android.os.SystemClock;
import java.io.BufferedReader;
import java.io.FileReader;

/** Numbers for the htop and music pages. Read away from the screen thread, only while such a page is open. */
final class Stats {
    static final int N = 57;
    static final class Sys { float ram, ramAll, swap, swapAll, disk, diskAll, watts; String eta = ""; }
    static final class Song {
        String title = "nothing playing", artist = "", album = "", key = "";
        boolean playing, real; long pos, length, at; float speed = 1, volume; Bitmap art; MediaController control;
        long now() { long p = pos + (playing ? (long) ((SystemClock.elapsedRealtime() - at) * speed) : 0); return length > 0 ? Math.max(0, Math.min(length, p)) : Math.max(0, p); }
    }

    static Sys sys(Context c, int millivolts, boolean charging) {
        Sys s = new Sys(); float gb = 1073741824f;
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo(); ((ActivityManager) c.getSystemService("activity")).getMemoryInfo(m);
        s.ram = (m.totalMem - m.availMem) / gb; s.ramAll = m.totalMem / gb;
        StatFs f = new StatFs("/data"); s.diskAll = f.getTotalBytes() / gb; s.disk = s.diskAll - f.getAvailableBytes() / gb;
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/meminfo"))) {
            float free = 0; for (String l; (l = r.readLine()) != null; ) {
                if (l.startsWith("SwapTotal:")) s.swapAll = kb(l); else if (l.startsWith("SwapFree:")) free = kb(l);
            }
            s.swap = s.swapAll - free;
        } catch (Exception e) { /* row says n/a */ }
        BatteryManager b = (BatteryManager) c.getSystemService("batterymanager");
        float ua = Math.abs((float) b.getIntProperty(2)); if (ua < 10000) ua *= 1000;       // some phones report mA
        s.watts = ua / 1e6f * millivolts / 1000f; if (!(s.watts < 200)) s.watts = 0;
        if (charging) try { long t = b.computeChargeTimeRemaining() / 60000; if (t > 0) s.eta = (t >= 60 ? t / 60 + "h " : "") + t % 60 + "m"; } catch (Throwable e) { /* not known */ }
        return s;
    }

    private static float kb(String l) { return Float.parseFloat(l.replaceAll("[^0-9]", "")) / 1048576f; }

    /** The song that is playing, or else the last one that was. Keeps the picture from "old" while the song is the same. */
    static Song song(Context c, Song old) {
        Song s = new Song(); AudioManager a = (AudioManager) c.getSystemService("audio"); s.volume = a.getStreamVolume(3) / (float) Math.max(1, a.getStreamMaxVolume(3));
        MediaController best = null; boolean playing = false;
        for (MediaController m : ((MediaSessionManager) c.getSystemService("media_session")).getActiveSessions(null)) {
            if (m.getMetadata() == null) continue;
            PlaybackState p = m.getPlaybackState(); boolean on = p != null && p.getState() == 3;
            if (best == null || on && !playing) { best = m; playing = on; }
        }
        if (best == null) return s;
        MediaMetadata d = best.getMetadata(); if (d == null) return s;
        s.real = true; s.control = best; s.playing = playing; s.title = text(d, "TITLE", text(d, "DISPLAY_TITLE", "unknown title")); s.artist = text(d, "ARTIST", text(d, "DISPLAY_SUBTITLE", "")); s.album = text(d, "ALBUM", "");
        s.length = d.getLong("android.media.metadata.DURATION");
        PlaybackState p = best.getPlaybackState(); if (p != null) { s.pos = p.getPosition(); s.at = p.getLastPositionUpdateTime(); s.speed = p.getPlaybackSpeed(); if (s.at == 0) s.at = SystemClock.elapsedRealtime(); }
        Bitmap b = null; for (String k : new String[]{"ALBUM_ART", "ART", "DISPLAY_ICON"}) if (b == null) b = d.getBitmap("android.media.metadata." + k);
        s.key = s.title + "|" + s.artist + "|" + (b != null);
        if (old != null && old.key.equals(s.key)) s.art = old.art; else if (b != null) try { s.art = dots(b); } catch (Throwable e) { /* drawn pattern instead */ }
        return s;
    }

    private static String text(MediaMetadata d, String k, String or) { CharSequence t = d.getText("android.media.metadata." + k); return t == null || t.length() == 0 ? or : t.toString(); }

    /** The album picture as a grid of coloured dots, the same size as the crDroid eye. */
    private static Bitmap dots(Bitmap b) {
        final int k = 6; if (b.getConfig() == Bitmap.Config.HARDWARE) b = b.copy(Bitmap.Config.ARGB_8888, false);
        int side = Math.min(b.getWidth(), b.getHeight()); Bitmap s = Bitmap.createBitmap(Logo.H, Logo.H, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(s);
        c.scale(Logo.H / (float) side, Logo.H / (float) side); c.drawBitmap(b, -(b.getWidth() - side) / 2f, -(b.getHeight() - side) / 2f, new Paint(2));
        int[] px = new int[Logo.H * Logo.H]; s.getPixels(px, 0, Logo.H, 0, 0, Logo.H, Logo.H);
        Bitmap out = Bitmap.createBitmap(Logo.W * k, Logo.H * k, Bitmap.Config.ARGB_8888); c = new Canvas(out); Paint q = new Paint(0); int left = (Logo.W - Logo.H) / 2;
        for (int y = 0; y < Logo.H; y++) for (int x = 0; x < Logo.H; x++) { q.setColor(px[y * Logo.H + x] | 0xFF000000); c.drawRect((x + left) * k, y * k, (x + left) * k + k - 1, y * k + k - 1, q); }
        return out;
    }
}
