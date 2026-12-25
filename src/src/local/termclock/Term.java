package local.termclock;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Lays out and draws the terminal pages. Knows nothing about Android views. */
final class Term {
    static final int BAR = 27, PAGES = 5, HTOP = 1, MUSIC = 2, CAL = 3, MATRIX = 4;
    static final long RAIN_MS = 8000;
    private static final int GREEN = 0xFF5AF78E, BLUE = 0xFF57C7FF, WHITE = 0xFFE8E8E8, DIM = 0xFF8A9690, WARM = 0xFFFFB35A;
    private static final String SET = "ABCDEFGHJKLMNPQRSTUVWXYZ0123456789@#$%&<>{}/+=*";
    private static final String[] NAME = {"fastfetch", "htop", "music", "cal", "cmatrix"}, CMD = {"fastfetch", "htop", "nowplaying", "cal", "cmatrix"};
    String who = "user@phone", time = "", day = "", date = "", temp = "", os = "", kernel = "", up = "", ram = "";
    int batt = 0, millivolts = 0;
    boolean plugged;
    float flow, glow;                                      // charging pulse: seconds running, and strength 0..1
    long age;                                              // how long this page has been open, for the rain
    List<Notes.Line> notes = new ArrayList<>();
    Stats.Sys sys = new Stats.Sys();
    Stats.Song song = new Stats.Song();
    final float[] power = new float[Stats.N];
    int powers;
    private final Paint text = new Paint(1), big = new Paint(1), box = new Paint(1), dots = new Paint(0), pic = new Paint(2), small = new Paint(1);
    private float fw, cw, lh, bigCw, bigY, infoX, logoW, step, top;
    private float[] outline, disc;
    private Shader cool, warm, grey;
    private final float[] tabX = new float[PAGES + 1];
    final Eye eye = new Eye();
    boolean mono = true, awake;                                   // awake: false on a still picture, when the eye is shut
    long now;
    private int row;

    Term() { text.setTypeface(Fonts.get(false)); small.setTypeface(Fonts.get(false)); big.setTypeface(Fonts.get(true)); dots.setStrokeCap(Paint.Cap.SQUARE); }

    /** Fits everything to the width and returns the height, which is the same for every page. */
    int layout(int w, float density) {
        if (w == fw) return height();
        float size = Math.min(w * 0.0250f, 14.5f * density); fw = w;
        text.setTextSize(size); cw = text.measureText("M"); lh = size * 1.24f; small.setTextSize(size * 0.8f);
        logoW = size * 12.9f; infoX = logoW + cw * 2.2f;
        big.setTextSize(size * 5.0f); bigCw = big.measureText("0"); bigY = lh * 1.95f + size * 3.65f;
        step = logoW / Logo.W; top = lh * 1.85f + (line(6) + lh * 0.2f - lh * 1.85f - step * Logo.H) / 2;
        outline = grid(false); disc = grid(true); dots.setStrokeWidth(step * 0.80f);
        cool = new LinearGradient(0, top, 0, top + step * Logo.H, GREEN, BLUE, Shader.TileMode.CLAMP); grey = new LinearGradient(0, top, 0, top + step * Logo.H, 0xFFFFFFFF, 0xFF767676, Shader.TileMode.CLAMP); warm = new LinearGradient(0, top, 0, top + step * Logo.H, WARM, 0xFFFF4D8D, Shader.TileMode.CLAMP);
        return height();
    }

    private int height() { return (int) Math.ceil(line(11.55f) + lh * 0.35f); }
    private float line(float i) { return bigY + lh * (0.35f + i); }

    /** Dot positions in random order, so the picture appears dot by dot. */
    private float[] grid(boolean planet) {
        List<float[]> l = new ArrayList<>();
        for (int y = 0; y < Logo.H; y++) for (int x = 0; x < Logo.W; x++) if (planet ? planet(x, y) : Logo.ROWS[y].charAt(x) == '#' && !Eye.inside(x, y)) l.add(new float[]{(x + 0.5f) * step, top + (y + 0.5f) * step, rnd(x + 7, y + 3)});
        l.sort((a, b) -> Float.compare(a[2], b[2]));
        float[] r = new float[l.size() * 2]; for (int i = 0; i < l.size(); i++) { r[i * 2] = l.get(i)[0]; r[i * 2 + 1] = l.get(i)[1]; } return r;
    }

    private static boolean planet(int x, int y) {
        double u = (x - 24) / 21.0, v = (y - 21) / 19.0, r = Math.hypot(u, v), tilt = v + u * 0.22, ring = Math.hypot(u * 0.98 - v * 0.22, tilt * 3.4);
        return Math.abs(ring - 1.02) < 0.17 && !(r < 0.6 && tilt < 0) || r < 0.62 && r > 0.5 || r < 0.5 && (x + y * 2) % 5 == 0 || rnd(x, y * 3) > 0.975f;
    }

    /** p: 0 = nothing yet, 1 = finished. */
    void draw(Canvas c, int page, float p, boolean cursor) {
        row = 0; float end = prompt(c, lh, CMD[page], p);
        if (page == HTOP) htop(c, p); else if (page == MUSIC) music(c, p); else if (page == CAL) cal(c, p); else if (page == MATRIX) matrix(c, p); else fetch(c, p, cursor);
        tabs(c, page, p);
    }

    private void picture(Canvas c, float[] pts, Shader s, float p) { dots.setShader(mono ? grey : s); int n = (int) (pts.length / 2 * clamp(p * 1.5f - 0.1f)) * 2; if (n > 0) c.drawPoints(pts, 0, n, dots); }

    private void clock(Canvas c, float x, String k, String v, float p) {
        put(c, big, bigCw, time, x, bigY, 0xFFFFFFFF, p); float s = x + bigCw * 5 + cw * 1.2f;
        put(c, text, cw, day, s, bigY - lh * 1.05f, GREEN, p); put(c, text, cw, date, s, bigY, WHITE, p);
        if (k != null) { right(c, k, bigY - lh * 1.05f, BLUE, p); right(c, v, bigY, WHITE, p); }
    }

    private void fetch(Canvas c, float p, boolean cursor) {
        picture(c, outline, cool, p); if (p >= 0.6f) look(c, p); clock(c, infoX, null, null, p);
        info(c, 1, "os", os, p); info(c, 2, "kernel", kernel, p); info(c, 3, "uptime", up, p); info(c, 4, "ram", ram, p); info(c, 5, "temp", temp, p); info(c, 6, "batt", "", p);
        int col = level(batt); bar(c, infoX + 7 * cw, line(6), BAR, batt / 100f, col, true, p); put(c, text, cw, charge(), infoX + (BAR + 8) * cw, line(6), col, p);
        float y = line(7.45f), end = prompt(c, y, "tail -f notify.log", p);
        if (cursor && p >= 1) { box.setColor(tone(WHITE)); c.drawRect(end + cw, y - lh * 0.62f, end + cw * 2, y + lh * 0.14f, box); }
        if (notes.isEmpty()) { put(c, text, cw, "-- no new notifications --", 0, y + lh, 0xFF56605A, p); row++; }
        for (Notes.Line l : notes) {
            y += lh; String v = l.rest.substring(2) + l.more; int n = (int) (fw / cw) - 10 - l.app.length() - v.length();
            put(c, text, cw, "[" + l.time + "]", 0, y, DIM, p); put(c, text, cw, l.app, 8 * cw, y, l.color, p); right(c, v, y, l.color, p);
            StringBuilder d = new StringBuilder(); for (int i = 0; i < n; i++) d.append('.'); put(c, text, cw, d.toString(), (9 + l.app.length()) * cw, y, 0xFF36413B, p); row++;
        }
    }

    private void htop(Canvas c, float p) {
        clock(c, 0, "uptime", up, p); int col = level(batt);
        meter(c, 1.4f, "ram", sys.ram, sys.ramAll, 1, p); meter(c, 2.6f, "swap", sys.swap, sys.swapAll, 1, p); meter(c, 3.8f, "disk", sys.disk, sys.diskAll, 0, p);
        put(c, text, cw, "batt", 0, line(5), BLUE, p); bar(c, 6 * cw, line(5), 45, batt / 100f, col, true, p); put(c, text, cw, charge(), 52 * cw, line(5), col, p); row++;
        put(c, text, cw, "power", 0, line(6.6f), BLUE, p); put(c, text, cw, "last minute", 6 * cw, line(6.6f), DIM, p); right(c, String.format(Locale.ENGLISH, "%.1f W", sys.watts), line(6.6f), GREEN, p); row++;
        float max = 1, base = line(9.1f), w = (fw - 6 * cw) / Stats.N; for (int i = 0; i < powers; i++) max = Math.max(max, power[i]);
        for (int i = 0; i < Stats.N; i++) {
            int k = i - (Stats.N - powers); float h = lh * (k < 0 ? 0.06f : Math.max(0.06f, 2.1f * power[k] / max)); if (rnd(i, 9) >= p * 1.5f) continue;
            box.setColor(tone(GREEN)); box.setAlpha((int) (255 * (k < 0 ? 0.2f : 0.3f + 0.7f * i / Stats.N))); c.drawRect(6 * cw + i * w, base - h, 6 * cw + i * w + w * 0.72f, base, box);
        }
        float y = line(10.25f); put(c, text, cw, "temp", 0, y, BLUE, p); put(c, text, cw, temp, 6 * cw, y, WHITE, p);
        if (!sys.eta.isEmpty()) { put(c, text, cw, "full in", 25 * cw, y, BLUE, p); put(c, text, cw, sys.eta, 33 * cw, y, WHITE, p); }
        put(c, text, cw, "volt", fw - 11 * cw, y, BLUE, p); right(c, String.format(Locale.ENGLISH, "%.1f V", millivolts / 1000f), y, WHITE, p);
    }

    private void meter(Canvas c, float i, String k, float used, float all, int digits, float p) {
        float f = all > 0 ? clamp(used / all) : 0; int col = f > 0.9f ? 0xFFFF4B4B : mono ? (f > 0.75f ? 0xFFB4B4B4 : f > 0.5f ? 0xFFD0D0D0 : 0xFFE2E2E2) : f > 0.75f ? 0xFFFF9A3D : f > 0.5f ? 0xFFF3E35A : GREEN;
        put(c, text, cw, k, 0, line(i), BLUE, p); bar(c, 6 * cw, line(i), 45, f, col, false, p);
        put(c, text, cw, all > 0 ? String.format(Locale.ENGLISH, "%." + digits + "f / %." + digits + "f GB", used, all) : "n/a", 52 * cw, line(i), col, p); row++;
    }

    private void music(Canvas c, float p) {
        Stats.Song s = song;
        if (s.art == null) picture(c, disc, warm, p); else { pic.setAlpha((int) (255 * clamp(p * 1.5f))); c.save(); c.translate(0, top); float k = logoW / s.art.getWidth(); c.scale(k, k); c.drawBitmap(s.art, 0, 0, pic); c.restore(); }
        clock(c, infoX, null, null, p); int max = (int) ((fw - infoX) / cw);
        put(c, text, cw, !s.real ? "-- stopped --" : s.playing ? "\u25B6 playing" : "|| paused", infoX, line(1.4f), DIM, p); row++;
        put(c, text, cw, fit(s.title, max), infoX, line(2.6f), WARM, p); row++; put(c, text, cw, fit(s.artist, max), infoX, line(3.7f), WHITE, p); row++; put(c, text, cw, fit(s.album, max), infoX, line(4.8f), DIM, p); row++;
        put(c, text, cw, "vol", infoX, line(6), BLUE, p); bar(c, infoX + 7 * cw, line(6), BAR, s.volume, WARM, false, p); put(c, text, cw, Math.round(s.volume * 100) + "%", infoX + (BAR + 8) * cw, line(6), WHITE, p); row++;
        long at = s.now(); String a = clockTime(at), b = s.length > 0 ? clockTime(s.length) : "--:--"; float x = Math.max(6, a.length() + 1) * cw; int n = (int) ((fw - x) / cw) - b.length() - 1;
        put(c, text, cw, a, 0, line(7.6f), WHITE, p); bar(c, x, line(7.6f), n, s.length > 0 ? at / (float) s.length : 0, 0xFFFF7D73, false, p); right(c, b, line(7.6f), DIM, p); row++;
        int on = s.real ? BLUE : 0xFF56605A; put(c, text, cw, "[ |<< ]", 13 * cw, line(9.6f), on, p); put(c, text, cw, s.playing ? "[ pause ]" : "[ play  ]", 29 * cw, line(9.6f), s.real ? GREEN : on, p); put(c, text, cw, "[ >>| ]", 47 * cw, line(9.6f), on, p);
    }

    /** Which music button is here: -1 back, 0 play or pause, 1 next, 9 none. */
    int button(float x, float y) {
        if (Math.abs(y - line(9.4f)) > lh * 1.4f) return 9; float k = x / cw;
        return k > 10 && k < 23 ? -1 : k > 26 && k < 41 ? 0 : k > 44 && k < 57 ? 1 : 9;
    }

    private void cal(Canvas c, float p) {
        Calendar d = Calendar.getInstance(); int today = d.get(5), n = d.getActualMaximum(5), dow = d.get(7) - 1, first = ((dow - today + 1) % 7 + 7) % 7, doy = d.get(6), all = d.getActualMaximum(6);
        clock(c, 0, "day of year", doy + " / " + all, p);
        String name = String.format(Locale.ENGLISH, "%tB %tY", d, d).toLowerCase(Locale.ENGLISH); put(c, text, cw, name, (25 - name.length()) / 2 * cw, line(1.5f), GREEN, p); row++;
        String[] w = {"su", "mo", "tu", "we", "th", "fr", "sa"}; for (int i = 0; i < 7; i++) put(c, text, cw, w[i], i * 3.9f * cw, line(2.7f), BLUE, p); row++;
        for (int k = 1; k <= n; k++) {
            int q = first + k - 1; float x = q % 7 * 3.9f * cw, y = line(3.8f + q / 7 * 1.12f); boolean now = k == today && p >= 1;
            if (now) { box.setColor(tone(GREEN)); c.drawRect(x - cw * 0.3f, y - lh * 0.72f, x + cw * 2.3f, y + lh * 0.22f, box); }
            put(c, text, cw, k < 10 ? " " + k : "" + k, x, y, now ? 0xFF000000 : k < today ? DIM : WHITE, p);
        }
        float h = (d.get(11) + d.get(12) / 60f) / 24f; gone(c, 1.5f, "today", h, p); gone(c, 3.9f, "this week", (dow + h) / 7, p); gone(c, 6.3f, "this month", (today - 1 + h) / n, p); gone(c, 8.7f, "this year", (doy - 1 + h) / all, p);
    }

    private void gone(Canvas c, float i, String k, float f, float p) { float x = 31 * cw; put(c, text, cw, k, x, line(i), BLUE, p); right(c, (int) (f * 100) + "%", line(i), WHITE, p); bar(c, x, line(i + 0.95f), (fw - x) / cw, f, GREEN, false, p); row++; }

    private void matrix(Canvas c, float p) {
        float t = Math.min(age, RAIN_MS) / 1000f, w = cw * 0.93f, h = lh * 0.66f, y0 = lh * 1.5f; int cols = (int) (fw / w), rows = 18;
        for (int x = 0; x < cols; x++) {
            float len = 6 + rnd(x, 2) * 9, head = (t * (6 + rnd(x, 1) * 11) + rnd(x, 3) * 40) % (rows + len);
            for (int y = 0; y < rows; y++) { float k = head - y; if (k < 0 || k > len) continue; small.setColor(tone(k < 1 ? 0xFFEAFFF0 : GREEN)); small.setAlpha((int) (255 * (1 - k / len) * clamp(p * 2))); c.drawText(pick(x * 31 + y, (int) (t * 4 + rnd(x, y) * 9)), x * w, y0 + (y + 1) * h, small); }
        }
        float x = (fw - bigCw * 5) / 2, y = y0 + h * 10.4f, s = lh * 4.03f; box.setColor(tone(0xFF000000)); box.setAlpha(220); c.drawRect(x - cw, y - s * 0.88f, x + bigCw * 5 + cw, y + s * 0.24f, box); put(c, big, bigCw, time, x, y, 0xFFFFFFFF, p);
    }

    /** Pupil and eyelids, drawn into the gap that was left open in the logo. */
    private void look(Canvas c, float p) {
        boolean sleepy = sleepy(); float lid = awake ? Math.max(eye.lid(now, sleepy), 1 - clamp(p * 3 - 1.9f)) : 1.2f, cx = 24.2f + eye.x, cy = 10.7f + eye.y, d = step * 0.8f;
        int pupil = plugged ? level(batt) : GREEN, glow = plugged && awake ? (int) (184 + 71 * (0.5 + 0.5 * Math.sin(now / 420.0))) : 255;
        for (int x = 9; x < 39; x++) {
            float k = (x - 24) / 15f; k *= k; int cut = lid > 0 ? Math.round((11 + k * 2.6f) * (1 - lid) + (20.4f - k * 4.6f) * lid) : 0;
            for (int y = Eye.TOP; y <= Eye.BOTTOM; y++) {
                if (!Eye.inside(x, y)) continue;
                int color = GREEN, a = 255;
                if (y < cut) { if (y + 1 != cut) a = 77; }
                else {
                    float u = (x - cx) / 3.8f, v = (y - cy) / 5.3f; if (u * u + v * v > 1) continue;
                    if (Math.abs(x - cx - 1.6f) < 0.75f && Math.abs(y - cy - 1.8f) < 0.75f) { color = 0xFFFFFFFF; a = 46; } else { color = pupil; a = glow; }
                }
                box.setColor(tone(color)); box.setAlpha(a); c.drawRect(x * step, top + y * step, x * step + d, top + y * step + d, box);
            }
        }
    }

    boolean sleepy() { return batt <= 15 && !plugged; }

    /** Black and white, except for the battery, notifications, album pictures and warnings. */
    private int tone(int k) {
        if (!mono) return k;
        switch (k) {
            case GREEN: return 0xFFE2E2E2; case BLUE: return 0xFF858585; case WHITE: return 0xFFF2F2F2; case DIM: return 0xFF6C6C6C; case WARM: case 0xFFF2FFF6: case 0xFFEAFFF0: return 0xFFFFFFFF;
            case 0xFF16301F: return 0xFF222222; case 0xFF9FD8B3: return 0xFF9A9A9A; case 0xFF36413B: return 0xFF3A3A3A; case 0xFF56605A: return 0xFF585858; case 0xFFFF7D73: return 0xFFC8C8C8; case 0xFF2FE070: return 0xFF8F8F8F; case 0xFF04110A: return 0xFF000000;
            default: return k;
        }
    }

    /** Which tab is here, PAGES for the empty part of the tab line, or -1 when this is not the tab line. */
    int tab(float x, float y) { if (Math.abs(y - line(11.3f)) > lh * 0.95f) return -1; for (int i = 0; i < PAGES; i++) if (x < tabX[i + 1]) return i; return PAGES; }

    /** The tab line at the bottom, like tmux. */
    private void tabs(Canvas c, int page, float p) {
        float y = line(11.55f), x = 0, a = y - lh * 0.74f, b = a + lh; int in = (int) (255 * clamp(p * 3));
        box.setColor(tone(0xFF16301F)); box.setAlpha(in); c.drawRect(0, a, fw, b, box);
        for (int i = 0; i < PAGES; i++) {
            tabX[i] = x; String s = i + ":" + NAME[i] + (i == page ? "*" : ""); if (i == page) { box.setColor(tone(GREEN)); box.setAlpha(in); c.drawRect(x, a, x + (s.length() + 0.8f) * cw, b, box); }
            put(c, text, cw, s, x + cw * 0.4f, y, i == page && p >= 1 ? 0xFF04110A : 0xFF9FD8B3, p); x += (s.length() + 1.4f) * cw;
        }
        tabX[PAGES] = x; String v = charge(); put(c, text, cw, v, fw - (v.length() + 0.4f) * cw, y, level(batt), p);
    }

    private String charge() { return batt + "%" + (plugged ? " \u26A1" : ""); }
    private static String clockTime(long ms) { long s = ms / 1000; return s >= 3600 ? String.format(Locale.ENGLISH, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format(Locale.ENGLISH, "%d:%02d", s / 60, s % 60); }
    private static String fit(String s, int n) { return s.length() <= n ? s : s.substring(0, n - 1) + "~"; }
    private void right(Canvas c, String s, float y, int color, float p) { put(c, text, cw, s, fw - s.length() * cw, y, color, p); }

    private float prompt(Canvas c, float y, String cmd, float p) {
        int n = who.length();
        put(c, text, cw, who, 0, y, GREEN, p); put(c, text, cw, ":", n * cw, y, WHITE, p); put(c, text, cw, "~", (n + 1) * cw, y, BLUE, p);
        put(c, text, cw, "$ " + cmd, (n + 2) * cw, y, WHITE, p); row++; return (n + 4 + cmd.length()) * cw;
    }

    private void info(Canvas c, int i, String k, String v, float p) { put(c, text, cw, k, infoX, line(i), BLUE, p); put(c, text, cw, v, infoX + 7 * cw, line(i), WHITE, p); row++; }

    private void bar(Canvas c, float x, float y, float cells, float part, int color, boolean pulse, float p) {
        float grow = clamp(p * 2.2f - 1.0f), w = cells * cw, top = y - lh * 0.58f, bottom = y + lh * 0.10f, full = x + w * clamp(part);
        box.setColor(tone(color)); box.setAlpha((int) (56 * grow)); c.drawRect(x, top, x + w, bottom, box);
        box.setColor(tone(color)); c.drawRect(x, top, x + (full - x) * grow, bottom, box);
        if (!pulse || glow <= 0 || p < 1) return;
        float head = flow / 1.2f % 1f * (cells + 8);           // a stepped pulse of light runs along the bar
        for (int i = 0; i < 8; i++) {
            int cell = (int) head - i; if (cell < 0 || cell >= cells) continue;
            float left = x + cell * cw, right = left + cw, cut = Math.max(left, Math.min(right, full)), a = glow * (1 - i / 8f);
            if (cut > left) { box.setColor(tone(0xFFFFFFFF)); box.setAlpha((int) (170 * a)); c.drawRect(left, top, cut, bottom, box); }
            if (right > cut) { box.setColor(tone(color)); box.setAlpha((int) (180 * a)); c.drawRect(cut, top, right, bottom, box); }
        }
    }

    /** Red when nearly empty, then orange, yellow, and green when full. */
    static int level(int b) {
        int[] at = {10, 30, 55, 85}, col = {0xFFFF4B4B, 0xFFFF9A3D, 0xFFF3E35A, 0xFF4BF07F};
        if (b <= at[0]) return col[0];
        for (int i = 1; i < at.length; i++) if (b <= at[i]) {
            float f = (b - at[i - 1]) / (float) (at[i] - at[i - 1]); int c = 0xFF;
            for (int s = 16; s >= 0; s -= 8) { int m = col[i - 1] >> s & 255, n = col[i] >> s & 255; c = c << 8 | Math.round(m + (n - m) * f); }
            return c;
        }
        return col[3];
    }

    /** Draws text; while p < 1 each letter first shows random symbols, then settles. */
    private void put(Canvas c, Paint t, float step, String s, float x, float y, int color, float p) {
        if (p >= 1) { t.setColor(tone(color)); c.drawText(s, x, y, t); return; }
        int seed = (int) (y * 7 + x);
        for (int j = 0; j < s.length(); j++) {
            float q = (p * 1.45f - rnd(seed, j) * 0.35f - row * 0.03f - j * 0.008f) / 0.38f;
            if (q < 0 || s.charAt(j) == ' ') continue;
            boolean done = q >= 1;
            t.setColor(tone(done ? color : q < 0.3f ? 0xFFF2FFF6 : 0xFF2FE070)); if (!done) t.setAlpha((int) (255 * (0.55f + 0.45f * q)));
            c.drawText(done ? s.substring(j, j + 1) : pick(seed + (int) (p * 16) * 31, j), x + j * step, y, t);
        }
    }

    private static String pick(int a, int b) { int k = (int) (rnd(a, b) * SET.length()); return SET.substring(k, k + 1); }
    private static float rnd(int a, int b) { int h = a * 374761393 + b * 668265263; h = (h ^ (h >>> 13)) * 1274126177; return ((h ^ (h >>> 16)) & 0xFFFF) / 65536f; }
    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }
}
