package local.termclock;

import android.app.Notification;
import android.content.Context;
import android.content.pm.PackageManager;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Reads which apps have notifications, from System UI's own listener. Only app names, counts and times; never titles or messages. */
final class Notes {
    static final int MAX = 3;
    static final class Line { String time, app, rest, more = ""; int color; }
    private static WeakReference<NotificationListenerService> service = new WeakReference<>(null);
    private static volatile WeakReference<TermView> clock = new WeakReference<>(null);
    static final ExecutorService worker = Executors.newSingleThreadExecutor();

    static void hook(ClassLoader cl) throws Exception {
        Class<?> c = Class.forName("com.android.systemui.statusbar.NotificationListener", false, cl);
        XposedBridge.hookAllConstructors(c, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam q) { service = new WeakReference<>((NotificationListenerService) q.thisObject); }
        });
        int n = 0;
        for (Method m : c.getDeclaredMethods()) if (m.getName().equals("onNotificationPosted") || m.getName().equals("onNotificationRemoved")) {
            n++; XposedBridge.hookMethod(m, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam q) { TermView v = clock.get(); if (v != null) v.notesChanged(); }
            });
        }
        L.log("notification log ready, hooks: " + n);
    }

    static void watch(TermView v) { clock = new WeakReference<>(v); }

    /** Loads the list away from the screen thread, then hands it to the clock. */
    static void load(final TermView v, final boolean h24) {
        final Context c = v.getContext();
        worker.execute(new Runnable() { @Override public void run() {
            try { final List<Line> l = read(c, h24); v.post(new Runnable() { @Override public void run() { v.setNotes(l); } }); }
            catch (Throwable e) { L.log("notifications not read: " + e); }
        } });
    }

    private static List<Line> read(Context c, boolean h24) {
        List<Line> out = new ArrayList<>(); NotificationListenerService s = service.get(); if (s == null) return out;
        StatusBarNotification[] all = s.getActiveNotifications(); if (all == null) return out;
        NotificationListenerService.RankingMap ranks = s.getCurrentRanking(); NotificationListenerService.Ranking r = new NotificationListenerService.Ranking();
        final Map<String, Integer> hints = new HashMap<>(); final Map<String, long[]> apps = new HashMap<>();                // package -> {latest time, count, summaries}
        for (StatusBarNotification n : all) {
            Notification x = n.getNotification();
            if ((x.flags & 0x42) != 0 || x.visibility == -1) continue;    // ongoing, or marked secret
            if (ranks != null && ranks.getRanking(n.getKey(), r) && (r.getImportance() <= 1 || r.getLockscreenVisibilityOverride() == -1 || r.isSuspended())) continue;
            long[] a = apps.get(n.getPackageName()); if (a == null) apps.put(n.getPackageName(), a = new long[3]);
            if (x.color != 0) hints.put(n.getPackageName(), x.color);
            a[0] = Math.max(a[0], n.getPostTime()); a[(x.flags & 0x200) != 0 ? 2 : 1]++;
        }
        List<String> order = new ArrayList<>(apps.keySet());
        Collections.sort(order, new Comparator<String>() { @Override public int compare(String a, String b) { return Long.compare(apps.get(b)[0], apps.get(a)[0]); } });
        SimpleDateFormat f = new SimpleDateFormat(h24 ? "HH:mm" : "hh:mm", Locale.ENGLISH); PackageManager pm = c.getPackageManager();
        for (String p : order) {
            if (out.size() == MAX) { out.get(MAX - 1).more = "  (+" + (order.size() - MAX) + " more)"; break; }
            Line l = new Line(); long[] a = apps.get(p); String name = p;
            try { name = pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString(); } catch (Exception e) { /* keep the package name */ }
            name = name.toLowerCase(Locale.ENGLISH); if (name.length() > 20) name = name.substring(0, 19) + "~";
            l.time = f.format(new Date(a[0])); l.app = name; l.rest = ": " + Math.max(1, a[1]) + " new"; l.color = AppColor.of(pm, p, hints.containsKey(p) ? hints.get(p) : 0); out.add(l);
        }
        return out;
    }
}
