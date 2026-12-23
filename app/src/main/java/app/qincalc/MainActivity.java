package app.qincalc;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Four tabs (calculator, units, currency, settings), worked entirely from the keypad. Menus and
 * pick lists are ordinary screens of focusable rows.
 */
public class MainActivity extends Activity {
    private static final int CALC = 0, UNIT = 1, CUR = 2, SET = 3;
    private static final String[] TABS = {"CALC", "UNIT", "CUR", "SET"};
    private static final int NONE = 0, PALETTE = 1, MENU = 2, PICK = 3;
    private static final char[] SYMBOLS = {'n', '+', '-', '×', '÷', '^', '√', '(', ')', '%'}; // by digit

    /** Lives as long as the app's process, like a paper tape. */
    private static final List<String[]> history = new ArrayList<>();
    private static String input = "";

    private SharedPreferences prefs;
    private LinearLayout root;
    private int tab = CALC, overlay = NONE;
    private boolean result;     // the input holds a result
    private String error;
    private int recall = -1;    // history entry being looked at, -1 = none
    private String draft = "";  // what was typed before going into the history
    private int category = -1;  // unit category, -1 = the category list
    private int row;            // converter row being typed in
    private String amount = "";
    private int setRow;
    private int longKey;        // key whose long press was already handled
    private int downKey;        // key whose press this screen saw

    @Override
    protected void onCreate(Bundle b) {
        Theme.init(this);
        super.onCreate(b);
        prefs = getSharedPreferences("calc", MODE_PRIVATE);
        getWindow().setStatusBarColor(Theme.surface);
        getWindow().setNavigationBarColor(Theme.surface);
        render();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        return !prefs.getBoolean("touch", false) || super.dispatchTouchEvent(e);
    }

    // ---- keys --------------------------------------------------------------------------------

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean digit = k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9;
        boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER
                || k == KeyEvent.KEYCODE_CALL;
        boolean ours = digit || ok || k == KeyEvent.KEYCODE_STAR || k == KeyEvent.KEYCODE_POUND
                || k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_DEL || k == KeyEvent.KEYCODE_MENU
                || (k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT);
        if (!ours) return super.dispatchKeyEvent(e);
        boolean longable = k == KeyEvent.KEYCODE_STAR || k == KeyEvent.KEYCODE_BACK;

        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() == 0) {
                downKey = k;
                longKey = 0;
                buzz();
                if (!longable && !ok) press(k);
            } else if (longable) {
                if (longKey != k && downKey == k) {
                    longKey = k;
                    longPress(k);
                }
            } else if (k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT) {
                press(k);
            }
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_UP && downKey == k) {
            downKey = 0;
            if ((longable || ok) && longKey != k && !e.isCanceled()) press(k);
        }
        return true;
    }

    private void longPress(int k) {
        if (overlay != NONE) return;
        if (k == KeyEvent.KEYCODE_STAR) {
            if (tab == CALC) overlay = PALETTE;
            else if (converting() && tab == UNIT && category == Units.TEMPERATURE) {
                amount = amount.startsWith("-") ? amount.substring(1) : "-" + amount;
            }
        } else if (tab == CALC) {
            clearInput();
        } else if (converting()) {
            amount = "";
        }
        render();
    }

    private void press(int k) {
        if (k == KeyEvent.KEYCODE_DEL) k = KeyEvent.KEYCODE_BACK;
        boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER
                || k == KeyEvent.KEYCODE_CALL;
        if (overlay == PALETTE) {
            if (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) pickSymbol(SYMBOLS[k - KeyEvent.KEYCODE_0]);
            else if (k == KeyEvent.KEYCODE_STAR || k == KeyEvent.KEYCODE_BACK) close();
            else navigate(k, ok);
        } else if (overlay != NONE) {
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_MENU) close();
            else navigate(k, ok);
        } else if (tab == CALC) {
            calcKey(k, ok);
        } else if (converting()) {
            convertKey(k, ok);
        } else if (k == KeyEvent.KEYCODE_DPAD_LEFT) {
            show((tab + TABS.length - 1) % TABS.length);
        } else if (k == KeyEvent.KEYCODE_DPAD_RIGHT) {
            show((tab + 1) % TABS.length);
        } else if (k == KeyEvent.KEYCODE_BACK) {
            show(CALC);
        } else {
            navigate(k, ok);
        }
    }

    /** Moves the focus between rows and tiles, and clicks. */
    private void navigate(int k, boolean ok) {
        View f = getCurrentFocus();
        if (f == null) return;
        if (ok) {
            f.performClick();
            return;
        }
        int dir = k == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP
                : k == KeyEvent.KEYCODE_DPAD_DOWN ? View.FOCUS_DOWN
                : k == KeyEvent.KEYCODE_DPAD_LEFT ? View.FOCUS_LEFT
                : k == KeyEvent.KEYCODE_DPAD_RIGHT ? View.FOCUS_RIGHT : 0;
        if (dir == 0) return;
        View next = f.focusSearch(dir);
        if (next != null) next.requestFocus();
    }

    private void show(int to) {
        tab = to;
        overlay = NONE;
        row = 0;
        amount = "";
        render();
        if (tab == CUR && Rates.stale(prefs)) updateRates();
    }

    private void close() {
        overlay = NONE;
        render();
    }

    // ---- calculator ----------------------------------------------------------------------------

    private void calcKey(int k, boolean ok) {
        if (ok) {
            solve();
        } else if (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) {
            if (result) clearInput();
            input = Input.digit(input, (char) ('0' + k - KeyEvent.KEYCODE_0));
            typed();
        } else if (k == KeyEvent.KEYCODE_POUND) {
            if (result) clearInput();
            input = Input.point(input);
            typed();
        } else if (k == KeyEvent.KEYCODE_STAR) {
            input = Input.star(input);
            typed();
        } else if (k == KeyEvent.KEYCODE_BACK) {
            if (input.isEmpty()) {
                finish();
                return;
            }
            if (result) input = "";
            else input = input.substring(0, input.length() - 1);
            typed();
        } else if (k == KeyEvent.KEYCODE_DPAD_UP) {
            if (recall + 1 < history.size()) {
                if (recall < 0) draft = input;
                recall++;
                recalled(history.get(history.size() - 1 - recall)[0]);
            }
        } else if (k == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (recall >= 0) {
                recall--;
                recalled(recall < 0 ? draft : history.get(history.size() - 1 - recall)[0]);
            }
        } else if (k == KeyEvent.KEYCODE_MENU) {
            overlay = MENU;
        } else {
            show(k == KeyEvent.KEYCODE_DPAD_LEFT ? SET : UNIT);
            return;
        }
        render();
    }

    private void recalled(String s) {
        input = s;
        result = false;
        error = null;
    }

    private void typed() {
        result = false;
        error = null;
        recall = -1;
    }

    private void clearInput() {
        input = "";
        typed();
    }

    private void solve() {
        if (input.isEmpty() || result) return;
        try {
            String out = Calc.plain(Calc.eval(input));
            history.add(new String[]{input, out});
            if (history.size() > 50) history.remove(0);
            typed();
            input = out;
            result = true;
        } catch (ArithmeticException e) {
            error = e.getMessage();
        }
    }

    private void pickSymbol(char sym) {
        // A negative result is bracketed so that raising it to a power keeps the sign.
        if (result && sym == '^' && input.startsWith("-")) input = "(" + input + ")";
        input = Input.symbol(input, sym);
        typed();
        close();
    }

    // ---- converters ----------------------------------------------------------------------------

    private boolean converting() {
        return (tab == UNIT && category >= 0) || (tab == CUR && units().length > 0);
    }

    private Units.Unit[] units() {
        return tab == CUR ? Rates.units(prefs) : Units.ALL[category];
    }

    private String slot(int r) {
        return (tab == CUR ? "cur" : "u" + category) + "_" + r;
    }

    private int unit(Units.Unit[] all, int r) {
        String fallback = all[r == 0 ? 0 : 1].symbol;
        if (tab == CUR) fallback = r == 0 ? "USD" : "INR";
        String want = prefs.getString(slot(r), fallback);
        for (int i = 0; i < all.length; i++) if (all[i].symbol.equals(want)) return i;
        return 0;
    }

    private void setUnit(int r, String symbol) {
        prefs.edit().putString(slot(r), symbol).apply();
    }

    /** The other row's value, as a plain number, or "" while there is nothing to convert. */
    private String converted(Units.Unit[] all) {
        if (amount.isEmpty() || amount.equals("-")) return "";
        BigDecimal v = new BigDecimal(amount.endsWith(".") ? amount + "0" : amount);
        return Calc.plain(Units.convert(v, all[unit(all, row)], all[unit(all, 1 - row)]));
    }

    private void convertKey(int k, boolean ok) {
        Units.Unit[] all = units();
        if (ok) {
            overlay = PICK;
        } else if (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) {
            if (amount.equals("0") || amount.equals("-0")) amount = amount.substring(0, amount.length() - 1);
            if (amount.length() < 15) amount += (char) ('0' + k - KeyEvent.KEYCODE_0);
        } else if (k == KeyEvent.KEYCODE_POUND) {
            if (amount.indexOf('.') < 0) amount += amount.isEmpty() || amount.equals("-") ? "0." : ".";
        } else if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
            int to = k == KeyEvent.KEYCODE_DPAD_UP ? 0 : 1;
            if (to != row) {
                String other = converted(all);
                amount = other.contains("E") ? "" : other;
                row = to;
            }
        } else if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
            int step = k == KeyEvent.KEYCODE_DPAD_LEFT ? all.length - 1 : 1;
            setUnit(row, all[(unit(all, row) + step) % all.length].symbol);
        } else if (k == KeyEvent.KEYCODE_STAR) {
            swap();
        } else if (k == KeyEvent.KEYCODE_MENU) {
            overlay = MENU;
        } else if (k == KeyEvent.KEYCODE_BACK) {
            if (!amount.isEmpty()) {
                amount = amount.substring(0, amount.length() - 1);
            } else if (tab == UNIT) {
                category = -1;
                row = 0;
            } else {
                show(CALC);
                return;
            }
        }
        render();
    }

    private void swap() {
        Units.Unit[] all = units();
        String a = all[unit(all, 0)].symbol, b = all[unit(all, 1)].symbol;
        setUnit(0, b);
        setUnit(1, a);
    }

    private void updateRates() {
        Rates.refresh(prefs, () -> {
            if (!isDestroyed() && tab == CUR) render();
        });
        if (tab == CUR) render();
    }

    // ---- screens -------------------------------------------------------------------------------

    private static LinearLayout.LayoutParams wide() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
    }

    private LinearLayout list(View[] focus) {
        LinearLayout col = Ui.column(this);
        ScrollView s = new ScrollView(this);
        s.setVerticalScrollBarEnabled(false);
        s.setFocusable(false);
        s.addView(col);
        root.addView(s, fill());
        return col;
    }

    private LinearLayout item(LinearLayout col, String label, String value, Runnable action) {
        LinearLayout r = Ui.row(this);
        r.setFocusableInTouchMode(true);
        r.addView(Ui.text(this, label, 13, Theme.text),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (value != null) r.addView(Ui.text(this, value, 12, Theme.dim));
        r.setOnClickListener(v -> action.run());
        col.addView(r, Ui.rowLp());
        return r;
    }

    private void render() {
        if (prefs.getBoolean("awake", false)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        root = Ui.column(this);
        root.setBackgroundColor(Theme.surface);
        root.setPadding(Theme.dp(8), Theme.dp(6), Theme.dp(8), Theme.dp(4));

        LinearLayout tabs = new LinearLayout(this);
        for (int i = 0; i < TABS.length; i++) {
            TextView t = Ui.text(this, TABS[i], 11, i == tab ? Theme.text : Theme.dim);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Theme.dp(5), 0, Theme.dp(5));
            if (i == tab) t.setBackground(Theme.shape(Theme.cardHi, Theme.text, 1.5f, 4));
            tabs.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        LinearLayout.LayoutParams tp = wide();
        tp.bottomMargin = Theme.dp(5);
        root.addView(tabs, tp);

        View[] focus = {null};
        String hint;
        if (overlay == PALETTE) hint = buildPalette(focus);
        else if (overlay == MENU) hint = buildMenu(focus);
        else if (overlay == PICK) hint = buildPick(focus);
        else if (tab == CALC) hint = buildCalc();
        else if (tab == SET) hint = buildSettings(focus);
        else if (tab == UNIT && category < 0) hint = buildCategories(focus);
        else hint = buildConverter();

        if (prefs.getBoolean("hints", true)) {
            TextView keys = Ui.text(this, hint, 10, Theme.dim);
            keys.setGravity(Gravity.CENTER);
            keys.setPadding(Theme.dp(2), Theme.dp(4), Theme.dp(2), Theme.dp(4));
            keys.setBackground(Theme.shape(0, Theme.line, 1, 4));
            root.addView(keys, wide());
        }
        setContentView(root);
        if (focus[0] != null) focus[0].requestFocus();
    }

    private String buildCalc() {
        LinearLayout tape = Ui.column(this);
        tape.setGravity(Gravity.BOTTOM);
        ScrollView s = new ScrollView(this);
        s.setVerticalScrollBarEnabled(false);
        s.setFillViewport(true);
        s.setFocusable(false);
        s.addView(tape);
        root.addView(s, fill());
        View marked = null;
        for (int i = 0; i < history.size(); i++) {
            boolean sel = history.size() - 1 - i == recall;
            TextView t = Ui.text(this, Calc.pretty(history.get(i)[0]) + " = " + Calc.pretty(history.get(i)[1]),
                    13, sel ? Theme.text : Theme.dim);
            t.setGravity(Gravity.END);
            t.setPadding(Theme.dp(6), Theme.dp(4), Theme.dp(6), Theme.dp(4));
            if (sel) {
                t.setBackground(Theme.shape(Theme.cardHi, Theme.line, 1, 4));
                marked = t;
            }
            tape.addView(t, wide());
        }
        final View show = marked;
        s.post(() -> s.scrollTo(0, show == null ? tape.getHeight() : Math.max(0, show.getTop() - Theme.dp(20))));

        LinearLayout panel = Ui.column(this);
        panel.setBackground(Theme.shape(0, Theme.line, 1.5f, 7));
        panel.setPadding(Theme.dp(10), Theme.dp(10), Theme.dp(10), Theme.dp(10));
        String shown = input.isEmpty() ? "0" : Calc.pretty(input);
        float size = shown.length() <= 10 ? 32 : shown.length() <= 16 ? 25 : 18;
        TextView t = Ui.text(this, shown + "_", size, Theme.text);
        t.setGravity(Gravity.END);
        panel.addView(t, wide());
        if (error != null) {
            TextView err = Ui.text(this, error, 11, Theme.error);
            err.setGravity(Gravity.END);
            err.setPadding(0, Theme.dp(5), 0, 0);
            panel.addView(err, wide());
        }
        LinearLayout.LayoutParams p = wide();
        p.topMargin = Theme.dp(4);
        p.bottomMargin = Theme.dp(4);
        root.addView(panel, p);
        return "*:+−×÷  hold*:more  #:.  OK:=";
    }

    private String buildPalette(View[] focus) {
        String[][] tiles = {{"1", "+"}, {"2", "−"}, {"3", "×"}, {"4", "÷"}, {"5", "^"}, {"6", "√"},
                {"7", "("}, {"8", ")"}, {"9", "%"}, {"", ""}, {"0", "±"}, {"", ""}};
        LinearLayout grid = Ui.column(this);
        for (int r = 0; r < 4; r++) {
            LinearLayout line = new LinearLayout(this);
            for (int c = 0; c < 3; c++) {
                String[] tile = tiles[r * 3 + c];
                LinearLayout box = Ui.column(this);
                box.setGravity(Gravity.CENTER);
                if (!tile[0].isEmpty()) {
                    box.setFocusable(true);
                    box.setFocusableInTouchMode(true);
                    box.setClickable(true);
                    box.setBackground(Theme.rowBg());
                    box.addView(Ui.text(this, tile[1], 24, Theme.text));
                    box.addView(Ui.text(this, tile[0], 9, Theme.dim));
                    int d = tile[0].charAt(0) - '0';
                    box.setOnClickListener(v -> pickSymbol(SYMBOLS[d]));
                    if (focus[0] == null) focus[0] = box;
                }
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                p.setMargins(Theme.dp(2), Theme.dp(2), Theme.dp(2), Theme.dp(2));
                line.addView(box, p);
            }
            grid.addView(line, fill());
        }
        root.addView(grid, fill());
        return "Digit or OK: insert    Back: close";
    }

    private String buildMenu(View[] focus) {
        LinearLayout col = list(focus);
        if (tab == CALC) {
            focus[0] = item(col, "Symbols", null, () -> {
                overlay = PALETTE;
                render();
            });
            item(col, "Copy result", null, () -> {
                String s = result || history.isEmpty() ? input : history.get(history.size() - 1)[1];
                if (!s.isEmpty()) {
                    getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("result", s));
                    Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
                }
                close();
            });
            item(col, "Clear history", null, () -> {
                history.clear();
                recall = -1;
                close();
            });
        } else {
            focus[0] = item(col, "Swap", null, () -> {
                swap();
                close();
            });
            item(col, "Use in calculator", null, () -> {
                String v = converted(units());
                if (!v.isEmpty()) {
                    input = v;
                    typed();
                    result = true;
                    show(CALC);
                } else close();
            });
            item(col, "Clear value", null, () -> {
                amount = "";
                close();
            });
            if (tab == CUR) item(col, "Update rates", null, () -> {
                overlay = NONE;
                updateRates();
            });
        }
        return "OK: choose    Back: close";
    }

    private String buildPick(View[] focus) {
        LinearLayout col = list(focus);
        Units.Unit[] all = units();
        int current = unit(all, row);
        for (int i = 0; i < all.length; i++) {
            Units.Unit u = all[i];
            View v = item(col, u.name, u.symbol, () -> {
                setUnit(row, u.symbol);
                close();
            });
            if (i == current) focus[0] = v;
        }
        return "OK: choose    Back: close";
    }

    private String buildCategories(View[] focus) {
        LinearLayout col = list(focus);
        for (int i = 0; i < Units.CATEGORIES.length; i++) {
            int n = i;
            View v = item(col, Units.CATEGORIES[i], null, () -> {
                category = n;
                row = 0;
                amount = "";
                render();
            });
            if (i == 0) focus[0] = v;
        }
        return "OK: open    Left/Right: tabs";
    }

    private String buildConverter() {
        Units.Unit[] all = units();
        TextView title = Ui.text(this, tab == CUR ? "CURRENCY" : Units.CATEGORIES[category], 14, Theme.text);
        title.setPadding(Theme.dp(4), Theme.dp(2), 0, Theme.dp(4));
        root.addView(title, wide());
        if (all.length == 0) {
            TextView t = Ui.text(this, Rates.loading ? "> DOWNLOADING RATES_" : "> NO RATES YET_\n\nConnect to the internet and open this tab again.",
                    13, Theme.dim);
            t.setPadding(Theme.dp(6), Theme.dp(10), Theme.dp(6), 0);
            root.addView(t, fill());
            return "Left/Right: tabs";
        }
        String other = converted(all);
        for (int r = 0; r < 2; r++) {
            Units.Unit u = all[unit(all, r)];
            boolean sel = r == row;
            LinearLayout box = Ui.column(this);
            box.setGravity(Gravity.CENTER_VERTICAL);
            box.setPadding(Theme.dp(10), Theme.dp(6), Theme.dp(10), Theme.dp(6));
            box.setBackground(Theme.shape(sel ? Theme.cardHi : Theme.surface, sel ? Theme.text : Theme.line, sel ? 2 : 1, 7));
            TextView name = Ui.text(this, "< " + u.symbol + " >  " + u.name, 11, Theme.dim);
            Ui.oneLine(name);
            box.addView(name);
            String value = sel ? amount : other;
            TextView n = Ui.text(this, (value.isEmpty() ? "0" : Calc.pretty(value)) + (sel ? "_" : ""),
                    value.length() <= 11 ? 28 : 19, Theme.text);
            n.setGravity(Gravity.END);
            n.setPadding(0, Theme.dp(6), 0, 0);
            box.addView(n, wide());
            LinearLayout.LayoutParams p = fill();
            p.bottomMargin = Theme.dp(5);
            root.addView(box, p);
        }
        if (tab == CUR) {
            long at = prefs.getLong("ratesAt", 0);
            TextView t = Ui.text(this, Rates.loading ? "Updating..." : "ECB rates, downloaded "
                    + new SimpleDateFormat("d MMM HH:mm", Locale.US).format(new Date(at)), 9, Theme.dim);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, 0, 0, Theme.dp(4));
            root.addView(t, wide());
        }
        return "Arrows:row/unit OK:list *:swap";
    }

    private String buildSettings(View[] focus) {
        LinearLayout col = list(focus);
        String[][] options = {{"touch", "Touch input"}, {"vibrate", "Key vibration"},
                {"awake", "Keep screen on"}, {"hints", "Key hints"}};
        for (int i = 0; i < options.length; i++) {
            String key = options[i][0];
            int n = i;
            boolean on = prefs.getBoolean(key, key.equals("hints"));
            View v = item(col, options[i][1], on ? "[ON]" : "[OFF]", () -> {
                prefs.edit().putBoolean(key, !on).apply();
                setRow = n;
                render();
            });
            if (i == setRow) focus[0] = v;
        }
        return "OK: toggle    Left/Right: tabs";
    }

    private void buzz() {
        if (!prefs.getBoolean("vibrate", false)) return;
        getSystemService(Vibrator.class)
                .vibrate(VibrationEffect.createOneShot(15, VibrationEffect.DEFAULT_AMPLITUDE));
    }
}
