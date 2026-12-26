package app.qincalc;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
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
    // Touch input's block keys: grey display, functions and digits, orange operators.
    static final int KEY_SCREEN = 0xFF434343;
    static final int KEY_FUNCTION = 0xFF555555;
    static final int KEY_DIGIT = 0xFF707070;
    static final int KEY_OPERATOR = 0xFFF2A33C;
    static final int KEY_TEXT = 0xFFF0F0F0;
    private static float density = 2f;
    /** Cascadia Mono Bold, bundled in assets (SIL Open Font License, see OFL.txt beside it). */
    static Typeface font = Typeface.DEFAULT_BOLD;

    static void init(Context c) {
        density = c.getResources().getDisplayMetrics().density;
        if (font == Typeface.DEFAULT_BOLD) {
            font = new Typeface.Builder(c.getApplicationContext().getAssets(), "CascadiaMono.ttf")
                    .setFontVariationSettings("'wght' 700")
                    .setWeight(700)
                    .setFallback("monospace")
                    .build();
        }
    }

    static int dp(float v) {
        return Math.round(v * density);
    }

    /** A cut-corner panel. */
    static Drawable shape(int fill, int stroke, float strokeDp, float cutDp) {
        return new Frame(fill, stroke, dp(strokeDp), dp(Math.min(cutDp * 2f, 14f)));
    }

    /** A flat block that lightens while pressed. */
    static Drawable block(int color) {
        return new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), new ColorDrawable(color), null);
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
