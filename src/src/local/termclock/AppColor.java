package local.termclock;

import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import java.util.HashMap;
import java.util.Map;

/** The main colour of an app's icon, made bright enough to read on black. Worked out once per app. */
final class AppColor {
    private static final int N = 32, BINS = 24, PLAIN = 0xFFE8E8E8;
    private static final Map<String, Integer> known = new HashMap<>();

    static synchronized int of(PackageManager pm, String pkg, int hint) {
        Integer c = known.get(pkg); if (c != null) return c;
        int r = 0;
        try { r = main(pm.getApplicationIcon(pm.getApplicationInfo(pkg, 0))); } catch (Throwable e) { /* no icon */ }
        if (r == 0) r = readable(hint);                     // black-and-white icon: try the colour the app gives its notifications
        if (r == 0) r = PLAIN;
        known.put(pkg, r); return r;
    }

    private static int main(Drawable d) {
        Bitmap b = Bitmap.createBitmap(N, N, Bitmap.Config.ARGB_8888); d.setBounds(0, 0, N, N); d.draw(new Canvas(b));
        int[] px = new int[N * N]; b.getPixels(px, 0, N, 0, 0, N, N);
        float[] weight = new float[BINS], red = new float[BINS], green = new float[BINS], blue = new float[BINS], h = new float[3]; float total = 0;
        for (int p : px) {
            if ((p >>> 24) < 128) continue;
            Color.colorToHSV(p, h); if (h[1] < 0.28f || h[2] < 0.22f) continue;      // skip white, grey and black
            int i = (int) (h[0] / 360f * BINS) % BINS; float w = h[1] * h[2];
            weight[i] += w; red[i] += w * (p >> 16 & 255); green[i] += w * (p >> 8 & 255); blue[i] += w * (p & 255); total += w;
        }
        if (total < 12) return 0;
        int best = 0; float top = -1;
        for (int i = 0; i < BINS; i++) { float s = weight[i] + 0.5f * (weight[(i + 1) % BINS] + weight[(i + BINS - 1) % BINS]); if (weight[i] > 0 && s > top) { top = s; best = i; } }
        float w = weight[best]; return readable(0xFF000000 | (int) (red[best] / w) << 16 | (int) (green[best] / w) << 8 | (int) (blue[best] / w));
    }

    private static int readable(int c) {
        float[] h = new float[3]; Color.colorToHSV(c | 0xFF000000, h); if (h[1] < 0.2f || h[2] < 0.1f) return 0;
        boolean dark = h[0] > 215 && h[0] < 290;            // blue and violet look darkest on black
        h[1] = Math.min(h[1], dark ? 0.55f : 0.72f); h[2] = Math.max(h[2], 0.96f); return Color.HSVToColor(h);
    }
}
