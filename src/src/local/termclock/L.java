package local.termclock;
/** Logs to LSPosed when running inside System UI, and to the normal log in the preview screen. */
final class L { static void log(String s) { try { de.robv.android.xposed.XposedBridge.log("TermClock: " + s); } catch (Throwable t) { android.util.Log.i("TermClock", s); } } }
