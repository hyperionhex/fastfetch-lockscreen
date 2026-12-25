package local.termclock;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** Puts the terminal inside crDroid's clock style 6 (layout keyguard_clock_ide). Other styles are not touched. */
public class Main implements IXposedHookLoadPackage {
    private int layout = -1;
    private static void log(String s) { L.log(s); }

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam p) {
        if (!"com.android.systemui".equals(p.packageName)) return;
        try {
            XposedBridge.hookMethod(LayoutInflater.class.getDeclaredMethod("inflate", int.class, ViewGroup.class, boolean.class), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam q) {
                    try {
                        LayoutInflater li = (LayoutInflater) q.thisObject;
                        if (layout == -1) { layout = li.getContext().getResources().getIdentifier("keyguard_clock_ide", "layout", "com.android.systemui"); log("clock layout id " + layout); }
                        if (layout == 0 || (Integer) q.args[0] != layout || (Boolean) q.args[2] || !(q.getResult() instanceof ViewGroup)) return;
                        ViewGroup root = (ViewGroup) q.getResult();
                        View clock = new TermView(li.getContext());      // made first, so a failure leaves the old clock in place
                        root.removeAllViews(); root.addView(clock, -1, -2);
                        log("terminal clock in place");
                    } catch (Throwable e) { log("kept the old clock: " + e); }
                }
            });
            try { Notes.hook(p.classLoader); } catch (Throwable e) { log("no notification log: " + e); }
            log("ready");
        } catch (Throwable e) { log("not started: " + e); }
    }
}
