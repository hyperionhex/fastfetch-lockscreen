package local.termclock;
import android.graphics.Typeface;
import android.graphics.fonts.Font;
import android.graphics.fonts.FontFamily;
import java.io.InputStream;
import java.nio.ByteBuffer;
/** Loads the bundled font from the app file, or falls back to the phone's own monospace font. */
final class Fonts {
    static Typeface get(boolean bold) {
        try (InputStream in = Fonts.class.getResourceAsStream(bold ? "/assets/mono-bold.ttf" : "/assets/mono.ttf")) {
            byte[] b = in.readAllBytes(); ByteBuffer d = ByteBuffer.allocateDirect(b.length); d.put(b); d.rewind();
            return new Typeface.CustomFallbackBuilder(new FontFamily.Builder(new Font.Builder(d).build()).build()).build();
        } catch (Throwable t) { L.log("using the phone's font: " + t); return Typeface.create(Typeface.MONOSPACE, bold ? 1 : 0); }
    }
}
