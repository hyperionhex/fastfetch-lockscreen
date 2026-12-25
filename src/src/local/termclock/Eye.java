package local.termclock;

/** The mind of the crDroid eye: where it looks and when it blinks. Positions are in logo dots. */
final class Eye {
    /** The gap between the eyelids: first and last column of rows 11 to 19. */
    private static final int[][] GAP = {{18, 31}, {15, 33}, {12, 36}, {9, 37}, {9, 38}, {11, 36}, {13, 34}, {16, 32}, {21, 27}};
    static final int TOP = 11, BOTTOM = 19;
    float x, y; boolean moving;
    private float toX, toY; private long blink = -100000, nextBlink, nextLook;

    static boolean inside(int x, int y) { return y >= TOP && y <= BOTTOM && x >= GAP[y - TOP][0] && x <= GAP[y - TOP][1]; }

    void blink(long now) { blink = now; }
    void lookAt(float x, float y, long until) { toX = x; toY = y; nextLook = until; }

    /** drag: how far a finger has pulled the page, in screen widths; NaN when there is no finger. */
    void think(long now, float drag, boolean sleepy) {
        if (now > nextBlink) { blink = now; nextBlink = now + (Math.random() < 0.18 ? 330 : 2600 + (long) (Math.random() * 4200)); }
        if (!Float.isNaN(drag)) { toX = Math.max(-9, Math.min(9, drag * 48)); toY = 1.5f; nextLook = now + 900; }
        else if (now > nextLook) {
            if (Math.random() < 0.45) toX = toY = 0; else { toX = (float) (Math.random() * 16 - 8); toY = (float) (Math.random() * 3.4); }
            nextLook = now + (sleepy ? 4000 : 1300) + (long) (Math.random() * 3200);
        }
        float a = sleepy ? 0.15f : 0.5f; x += (toX - x) * a; y += (toY - y) * a;
        moving = Math.abs(toX - x) + Math.abs(toY - y) > 0.15f || now - blink < (sleepy ? 470 : 210);
    }

    /** How long nothing will change. */
    long quiet(long now) { return moving ? 33 : Math.max(33, Math.min(nextBlink, nextLook) - now + 1); }

    /** 0 = wide open, 1 or more = shut. */
    float lid(long now, boolean sleepy) { float k = (now - blink) / (sleepy ? 430f : 170f); return Math.max(sleepy ? 0.5f : 0, k > 0 && k < 1 ? (float) Math.sin(k * Math.PI) * 1.25f : 0); }
}
