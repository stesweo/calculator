package app.qincalc;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    private Ui() {}

    static TextView text(Context c, CharSequence s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        if (color == Theme.text) t.setShadowLayer(Theme.dp(3), 0, 0, (color & 0xFFFFFF) | 0x80000000);
        return t;
    }

    static void oneLine(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
    }

    /** A focusable, clickable card: DPAD_CENTER / Enter triggers its click listener. */
    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setFocusable(true);
        l.setClickable(true);
        l.setBackground(Theme.rowBg());
        l.setPadding(Theme.dp(10), Theme.dp(9), Theme.dp(10), Theme.dp(9));
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /**
     * Lets a view hold the D-pad cursor and still click on the first tap. Android otherwise spends
     * that tap on moving the focus.
     */
    static void oneTap(View v) {
        v.setFocusableInTouchMode(true);
        v.setOnTouchListener((x, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) x.requestFocus();
            return false;
        });
    }

    static LinearLayout.LayoutParams rowLp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Theme.dp(4);
        return p;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
}
