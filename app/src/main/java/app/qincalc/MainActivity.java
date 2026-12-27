package app.qincalc;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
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
import java.util.ArrayList;
import java.util.List;

/**
 * Three tabs (calculator, units, settings), worked from the keypad, or also by touch when that
 * setting is on. Menus and pick lists are ordinary screens of focusable rows.
 */
public class MainActivity extends Activity {
    private static final int CALC = 0, UNIT = 1, SET = 2;
    private static final String[] TABS = {"CALC", "UNIT", "SET"};
    private static final int NONE = 0, PALETTE = 1, MENU = 2, PICK = 3;
    private static final char[] SYMBOLS = {'n', '+', '-', '×', '÷', '^', '√', '(', ')', '%'}; // by digit

    /** Lives as long as the app's process, like a paper tape. */
    private static final List<String[]> history = new ArrayList<>();
    private static String input = "";

    private SharedPreferences prefs;
    private LinearLayout root;
    private LinearLayout rowsColumn; // the open list, grouped into a card once filled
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
    private final List<View> copyable = new ArrayList<>(); // values that hold-to-copy
    private boolean holding;    // the current touch began on one of them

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
        if (touch()) return super.dispatchTouchEvent(e);
        // With touch input off, only holding a value to copy it gets through.
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) holding = onCopyable(e);
        return !holding || super.dispatchTouchEvent(e);
    }

    private boolean onCopyable(MotionEvent e) {
        Rect r = new Rect();
        for (View v : copyable) {
            if (v.getGlobalVisibleRect(r) && r.contains((int) e.getRawX(), (int) e.getRawY())) return true;
        }
        return false;
    }

    private void holdToCopy(View v, String value) {
        v.setOnLongClickListener(x -> {
            copy(value);
            return true;
        });
        v.setFocusable(false);
        copyable.add(v);
    }

    private void copy(String s) {
        if (s.isEmpty() || s.equals("-")) return;
        getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("result", s));
        Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
    }

    /** The last result, or what is on the line when that is one. */
    private String resultText() {
        return result || history.isEmpty() ? input : history.get(history.size() - 1)[1];
    }

    private boolean touch() {
        return prefs.getBoolean("touch", false);
    }

    /** An on-screen key or other tap target. It never takes the D-pad cursor. */
    private void onTap(View v, Runnable action) {
        v.setOnClickListener(x -> action.run());
        v.setFocusable(false);
    }

    /** Whether this screen shows the block keys of touch input. */
    private boolean blocks() {
        return touch() && overlay == NONE && (tab == CALC || converting());
    }

    /**
     * Rows of cut-corner keys, shown only with touch input on, filling [share] of the screen's
     * height. Digits, functions and operators are each shaded differently. In a row shorter than
     * four, the first key takes the spare width. "" leaves a gap.
     */
    private void keypad(String[][] keys, float share) {
        int gap = Math.max(1, Theme.dp(1.5f));
        int height = Math.round(getResources().getDisplayMetrics().heightPixels * share / keys.length) - gap * 2;
        for (String[] line : keys) {
            LinearLayout l = new LinearLayout(this);
            for (int i = 0; i < line.length; i++) {
                String label = line[i];
                boolean operator = !label.isEmpty() && "÷×−+=⇅".contains(label);
                boolean number = label.equals(".") || (!label.isEmpty() && Character.isDigit(label.charAt(0)));
                boolean equals = label.equals("=");
                TextView t = Ui.text(this, label, 24, equals ? Theme.onAccent : Theme.text);
                t.setGravity(Gravity.CENTER);
                if (!label.isEmpty()) {
                    t.setBackground(Theme.key(equals ? Theme.text : operator ? 0xFF636366
                            : number ? Theme.card : Theme.cardHi, 0));
                    onTap(t, () -> tapped(label));
                }
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, height, i == 0 ? 5 - line.length : 1);
                p.setMargins(gap, gap, gap, gap);
                l.addView(t, p);
            }
            root.addView(l, wide());
        }
    }

    /** An on-screen key does what the matching phone key does. */
    private void tapped(String label) {
        char c = label.charAt(0);
        if (c >= '0' && c <= '9') press(KeyEvent.KEYCODE_0 + c - '0');
        else if (c == '.') press(KeyEvent.KEYCODE_POUND);
        else if (c == '=') press(KeyEvent.KEYCODE_DPAD_CENTER);
        else if (c == '⇅') press(KeyEvent.KEYCODE_STAR);
        else if (c == 'C') longPress(KeyEvent.KEYCODE_BACK);
        else if (c == '%') pickSymbol('%');
        else if (c == '±') {
            if (tab == CALC) {
                pickSymbol('n');
                return;
            }
            amount = amount.startsWith("-") ? amount.substring(1) : "-" + amount;
            render();
        } else if (c == '…') {
            overlay = PALETTE;
            render();
        } else {
            pickSymbol(c == '−' ? '-' : c); // the key shows a typographic minus
        }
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
        boolean longable = k == KeyEvent.KEYCODE_STAR || k == KeyEvent.KEYCODE_POUND || k == KeyEvent.KEYCODE_BACK
                || (ok && overlay == NONE && (tab == CALC || converting()));

        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() == 0) {
                downKey = k;
                longKey = 0;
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
        if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_CALL) {
            copy(tab == CALC ? resultText() : converted(units()));
            return;
        }
        if (k == KeyEvent.KEYCODE_POUND) {
            if (tab != CALC && !converting()) return;
            overlay = MENU;
        } else if (k == KeyEvent.KEYCODE_STAR) {
            if (tab == CALC) overlay = PALETTE;
            else if (converting() && category == Units.TEMPERATURE) {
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
        return tab == UNIT && category >= 0;
    }

    private Units.Unit[] units() {
        return Units.ALL[category];
    }

    private String slot(int r) {
        return "u" + category + "_" + r;
    }

    private int unit(Units.Unit[] all, int r) {
        String fallback = all[r == 0 ? 0 : 1].symbol;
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
            } else {
                category = -1;
                row = 0;
            }
        }
        render();
    }

    private void selectRow(int to) {
        press(to == 0 ? KeyEvent.KEYCODE_DPAD_UP : KeyEvent.KEYCODE_DPAD_DOWN);
    }

    private void swap() {
        Units.Unit[] all = units();
        String a = all[unit(all, 0)].symbol, b = all[unit(all, 1)].symbol;
        setUnit(0, b);
        setUnit(1, a);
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
        rowsColumn = col;
        return col;
    }

    private LinearLayout item(LinearLayout col, String label, String value, Runnable action) {
        LinearLayout r = Ui.row(this);
        Ui.oneTap(r);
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
        boolean blocks = blocks();
        root.setPadding(Theme.dp(10), Theme.dp(8), Theme.dp(10), Theme.dp(6));
        copyable.clear();

        LinearLayout screen = Ui.column(this);
        screen.setBackgroundColor(Theme.surface);
        screen.addView(root, fill());
        NavBar nav = new NavBar(this, new int[]{R.drawable.nav_calc, R.drawable.nav_swap, R.drawable.nav_gear},
                new String[]{"Calculator", "Convert", "Settings"}, Theme.font, to -> {
                    category = -1;
                    show(to);
                });
        nav.select(tab);
        screen.addView(nav, wide());

        View[] focus = {null};
        String hint;
        if (overlay == PALETTE) hint = buildPalette(focus);
        else if (overlay == MENU) hint = buildMenu(focus);
        else if (overlay == PICK) hint = buildPick(focus);
        else if (tab == CALC) hint = buildCalc();
        else if (tab == SET) hint = buildSettings(focus);
        else if (tab == UNIT && category < 0) hint = buildCategories(focus);
        else hint = buildConverter();

        // The on-screen keys take the room the key hints would use.
        if (prefs.getBoolean("hints", true) && !blocks) {
            if (tab == CALC && overlay == NONE) {
                root.addView(pills(), wide());
            } else {
                TextView keys = Ui.text(this, hint, 10, Theme.dim);
                keys.setGravity(Gravity.CENTER);
                keys.setPadding(Theme.dp(2), Theme.dp(4), Theme.dp(2), Theme.dp(4));
                root.addView(keys, wide());
            }
        }
        setContentView(screen);
        if (rowsColumn != null) {
            Kit.group(rowsColumn);
            rowsColumn = null;
        }
        if (focus[0] != null) focus[0].requestFocus();
    }

    /** What the three keys that are not digits do, as white pills. */
    private LinearLayout pills() {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(Theme.dp(6), Theme.dp(4), 0, Theme.dp(2));
        String[][] keys = {{"*", "+ − × ÷"}, {"#", "point"}, {"OK", "equals"}};
        for (String[] k : keys) {
            TextView cap = Ui.text(this, k[0], 12, Theme.onAccent);
            cap.setGravity(Gravity.CENTER);
            GradientDrawable pill = new GradientDrawable();
            pill.setColor(Theme.text);
            pill.setCornerRadius(Theme.dp(20));
            cap.setBackground(pill);
            l.addView(cap, new LinearLayout.LayoutParams(Theme.dp(k[0].length() > 1 ? 34 : 25), Theme.dp(25)));
            TextView what = Ui.text(this, k[1], 11, Theme.dim);
            what.setPadding(Theme.dp(6), 0, 0, 0);
            l.addView(what, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return l;
    }

    private String buildCalc() {
        LinearLayout tape = Ui.column(this);
        tape.setGravity(Gravity.BOTTOM);
        ScrollView s = new ScrollView(this);
        s.setVerticalScrollBarEnabled(false);
        s.setFillViewport(true);
        s.setFocusable(false);
        s.addView(tape);
        boolean blocks = blocks();
        if (blocks) root.addView(symbolsKey(), new LinearLayout.LayoutParams(Theme.dp(52), Theme.dp(30)));
        root.addView(s, fill());
        View marked = null;
        // A result has its sum shown just above it, so the tape stops one short.
        int entries = result && recall < 0 && !history.isEmpty() ? history.size() - 1 : history.size();
        for (int i = 0; i < entries; i++) {
            boolean sel = history.size() - 1 - i == recall;
            TextView t = Ui.text(this, Calc.pretty(history.get(i)[0]) + " = " + Calc.pretty(history.get(i)[1]),
                    15, sel ? Theme.text : 0xFF636366);
            t.setGravity(Gravity.END);
            t.setPadding(Theme.dp(6), Theme.dp(4), Theme.dp(6), Theme.dp(4));
            if (sel) {
                t.setBackground(Theme.shape(Theme.cardHi, Theme.line, 1, 4));
                marked = t;
            }
            String value = history.get(i)[1];
            onTap(t, () -> {
                input = value;
                result = true;
                error = null;
                recall = -1;
                render();
            });
            tape.addView(t, wide());
        }
        final View show = marked;
        s.post(() -> s.scrollTo(0, show == null ? tape.getHeight() : Math.max(0, show.getTop() - Theme.dp(20))));

        LinearLayout panel = Ui.column(this);
        panel.setPadding(Theme.dp(6), 0, Theme.dp(6), Theme.dp(blocks ? 2 : 8));
        if (entries < history.size()) {
            TextView sum = Ui.text(this, Calc.pretty(history.get(entries)[0]), 21, Theme.dim);
            sum.setGravity(Gravity.END);
            sum.setPadding(0, 0, 0, Theme.dp(4));
            Ui.oneLine(sum);
            panel.addView(sum, wide());
        }
        String shown = input.isEmpty() ? "0" : Calc.pretty(input);
        float size = blocks ? 46 : 82;
        TextView t = Ui.text(this, shown, size, Theme.text);
        // Shrink a long number until it fits the screen on one line.
        float room = getResources().getDisplayMetrics().widthPixels - Theme.dp(34);
        float wide = t.getPaint().measureText(shown);
        if (wide > room) t.setTextSize(Math.max(20, size * room / wide));
        t.setGravity(Gravity.END);
        panel.addView(t, wide());
        if (error != null) {
            TextView err = Ui.text(this, error, 13, Theme.error);
            err.setGravity(Gravity.END);
            err.setPadding(0, Theme.dp(5), 0, 0);
            panel.addView(err, wide());
        }
        holdToCopy(panel, resultText());
        root.addView(panel, wide());
        if (blocks) {
            keypad(new String[][]{{"C", "±", "%", "÷"}, {"7", "8", "9", "×"}, {"4", "5", "6", "−"},
                    {"1", "2", "3", "+"}, {"0", ".", "="}}, 0.6f);
        }
        return "*:+−×÷  hold*:more  #:.  OK:=";
    }

    /** Above the history in touch mode: the other symbols. */
    private TextView symbolsKey() {
        TextView t = Ui.text(this, "…", 18, Theme.text);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Theme.key(Theme.card, 0));
        onTap(t, () -> tapped("…"));
        return t;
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
                    Ui.oneTap(box);
                    box.setClickable(true);
                    box.setBackground(Theme.rowBg());
                    box.addView(Ui.text(this, tile[1], 24, Theme.text));
                    box.addView(Ui.text(this, tile[0], 9, Theme.dim));
                    int d = tile[0].charAt(0) - '0';
                    box.setOnClickListener(v -> pickSymbol(SYMBOLS[d]));
                    if (focus[0] == null) focus[0] = box;
                }
                if (touch() && r == 3 && c == 2) {
                    box.setBackground(Theme.rowBg());
                    box.addView(Ui.text(this, "close", 12, Theme.dim));
                    onTap(box, this::close);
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
                copy(resultText());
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

    /** "LENGTH" as "Length". */
    private static String name(String category) {
        return category.charAt(0) + category.substring(1).toLowerCase(java.util.Locale.US);
    }

    private String buildCategories(View[] focus) {
        LinearLayout col = list(focus);
        for (int i = 0; i < Units.CATEGORIES.length; i++) {
            int n = i;
            View v = item(col, name(Units.CATEGORIES[i]), null, () -> {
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
        TextView title = Ui.text(this, name(Units.CATEGORIES[category]), 24, Theme.text);
        title.setPadding(Theme.dp(4), 0, 0, Theme.dp(touch() ? 1 : 4));
        root.addView(title, wide());
        String other = converted(all);
        for (int r = 0; r < 2; r++) {
            Units.Unit u = all[unit(all, r)];
            boolean sel = r == row;
            LinearLayout box = Ui.column(this);
            box.setGravity(Gravity.CENTER_VERTICAL);
            box.setPadding(Theme.dp(10), Theme.dp(touch() ? 3 : 6), Theme.dp(10), Theme.dp(touch() ? 3 : 6));
            box.setBackground(Theme.shape(sel ? Theme.cardHi : Theme.surface, sel ? Theme.text : Theme.line, sel ? 2 : 1, 7));
            TextView name = Ui.text(this, "< " + u.symbol + " >  " + u.name, 11, Theme.dim);
            Ui.oneLine(name);
            int which = r;
            // Tap a value to type in it; tap its unit to choose another.
            onTap(box, () -> selectRow(which));
            onTap(name, () -> {
                selectRow(which);
                overlay = PICK;
                render();
            });
            name.setPadding(0, 0, 0, 0);
            box.addView(name, wide());
            String value = sel ? amount : other;
            TextView n = Ui.text(this, (value.isEmpty() ? "0" : Calc.pretty(value)) + (sel ? "_" : ""),
                    value.length() > 11 ? touch() ? 16 : 19 : touch() ? 20 : 28, Theme.text);
            n.setGravity(Gravity.END);
            n.setPadding(0, Theme.dp(touch() ? 1 : 6), 0, 0);
            box.addView(n, wide());
            LinearLayout.LayoutParams p = fill();
            p.bottomMargin = Theme.dp(touch() ? 2 : 5);
            holdToCopy(box, value);
            root.addView(box, p);
        }
        if (blocks()) {
            String sign = category == Units.TEMPERATURE ? "±" : "";
            keypad(new String[][]{{"7", "8", "9", "C"}, {"4", "5", "6", "⇅"},
                    {"1", "2", "3", sign}, {"0", "."}}, 0.48f);
        }
        return "Arrows:row/unit OK:list *:swap";
    }

    private String buildSettings(View[] focus) {
        LinearLayout col = list(focus);
        List<String[]> options = new ArrayList<>();
        options.add(new String[]{"touch", "Touch input"});
        options.add(new String[]{"awake", "Keep screen on"});
        options.add(new String[]{"hints", "Key hints"});
        for (int i = 0; i < options.size(); i++) {
            String key = options.get(i)[0];
            int n = i;
            boolean on = prefs.getBoolean(key, key.equals("hints"));
            LinearLayout v = item(col, options.get(i)[1], null, () -> {
                prefs.edit().putBoolean(key, !on).apply();
                setRow = n;
                render();
            });
            v.addView(Kit.toggle(this, on));
            if (i == setRow) focus[0] = v;
        }
        return "OK: toggle    Left/Right: tabs";
    }
}
