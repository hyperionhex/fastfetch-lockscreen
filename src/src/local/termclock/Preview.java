package local.termclock;
import android.app.Activity;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
/** Shows the clock on a black screen. Swipe sideways for the other pages. */
public class Preview extends Activity {
    private TermView clock;
    @Override protected void onStart() { super.onStart(); clock.replay(); }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); final TermView v = new TermView(this); clock = v; v.preview = true; v.sampleNotes(); v.sampleSong(); v.demo = getIntent().getIntExtra("level", -1); v.unplugged = getIntent().getIntExtra("unplugged", 0) != 0; FrameLayout f = new FrameLayout(this); f.setPadding(40, 160, 40, 0); f.addView(v, -1, -2); setContentView(f);
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e) { return clock.watchTouch(e) == 2 || super.dispatchTouchEvent(e); }
}
