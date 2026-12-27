package app.qincalc;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;

/** Monochrome on black: white text and symbols, grey cards and selections. */
final class Theme {
    private Theme() {}

    /** The grey laid over whatever is selected. */
    static final int veil = 0x40909098;
    static final int card = 0xFF1C1C1E;

    static final int surface = 0xFF000000;
    static final int cardHi = 0xFF3A3A3C;
    static final int text = 0xFFFFFFFF;
    static final int dim = 0xFF98989F;
    static final int line = 0xFF38383A;
    static final int onAccent = 0xFF000000;
    static final int error = 0xFFFF453A;
    private static float density = 2f;
    /** Inter (SIL Open Font License, see OFL.txt in assets). */
    static Typeface font = Typeface.DEFAULT_BOLD;

    static void init(Context c) {
        density = c.getResources().getDisplayMetrics().density;
        if (font == Typeface.DEFAULT_BOLD) {
            font = Typeface.createFromAsset(c.getApplicationContext().getAssets(), "Inter-SemiBold.ttf");
        }
    }

    static int dp(float v) {
        return Math.round(v * density);
    }

    /** A rounded card. A stroke of [text] means "selected" and shows as grey; [line] as a plain card. */
    static Drawable shape(int fill, int stroke, float strokeDp, float cutDp) {
        float radius = dp(Math.min(cutDp * 2.5f, 15f));
        if (stroke == text) {
            if (fill == text) return new Frame(text, 0, 0, radius);
            return new Frame(fill == 0 ? veil : cardHi, 0, 0, radius);
        }
        if (fill == 0 && stroke != line) return new Frame(0, stroke, dp(strokeDp), radius);
        return new Frame(fill == surface && stroke == line ? card : fill, 0, 0, radius);
    }

    /** A touch key: a cut-corner panel that lightens while pressed. */
    static Drawable key(int fill, int stroke) {
        return new RippleDrawable(ColorStateList.valueOf(0x40909098), new Frame(fill, 0, 0, dp(18)), null);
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
