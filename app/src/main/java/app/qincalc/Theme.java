package app.qincalc;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;

/** A teal terminal on pitch black. */
final class Theme {
    private Theme() {}

    static final int surface = 0xFF000000;
    static final int cardHi = 0xFF0A2E29;
    static final int text = 0xFF6EFAE1;
    static final int dim = 0xFF43B8A6;
    static final int line = 0xFF1B6E62;
    static final int onAccent = 0xFF000000;
    static final int error = 0xFFFF8A70;
    private static float density = 2f;

    static void init(Context c) {
        density = c.getResources().getDisplayMetrics().density;
    }

    static int dp(float v) {
        return Math.round(v * density);
    }

    /** A cut-corner panel. */
    static Drawable shape(int fill, int stroke, float strokeDp, float cutDp) {
        return new Frame(fill, stroke, dp(strokeDp), dp(Math.min(cutDp * 2f, 14f)));
    }

    /** Terminal panel; a bright heavy frame marks the D-pad cursor. */
    static Drawable rowBg() {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, shape(cardHi, text, 2.5f, 6));
        s.addState(new int[]{android.R.attr.state_pressed}, shape(cardHi, text, 2.5f, 6));
        s.addState(new int[]{}, shape(surface, line, 1, 6));
        return s;
    }
}
