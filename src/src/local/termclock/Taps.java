package local.termclock;

import android.view.MotionEvent;
import android.view.View;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;

/** Watches touches on the lock screen window. Only sideways swipes that begin on the clock, and its music buttons, are kept from the lock screen. */
final class Taps {
    private static WeakReference<TermView> clock = new WeakReference<>(null);
    private static Method hooked;

    static void watch(TermView v) {
        clock = new WeakReference<>(v);
        Method m = null;
        for (Class<?> c = v.getRootView().getClass(); c != null && m == null; c = c.getSuperclass())
            try { m = c.getDeclaredMethod("dispatchTouchEvent", MotionEvent.class); } catch (NoSuchMethodException e) { /* look in the parent class */ }
        if (m == null || m.equals(hooked)) return;
        hooked = m;
        XposedBridge.hookMethod(m, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam q) {
                try { TermView t = clock.get(); if (t != null && q.thisObject == t.getRootView()) {
                    int r = t.watchTouch((MotionEvent) q.args[0]);
                    if (r == 1) { MotionEvent c = MotionEvent.obtain((MotionEvent) q.args[0]); c.setAction(3); q.args[0] = c; }   // the lock screen forgets this touch
                    else if (r == 2) q.setResult(true);
                } }
                catch (Throwable e) { clock = new WeakReference<>(null); L.log("tap watching stopped: " + e); }
            }
        });
        L.log("watching taps on " + m.getDeclaringClass().getName());
    }
}
