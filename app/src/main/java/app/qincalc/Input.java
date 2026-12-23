package app.qincalc;

/** Editing rules for the calculation being typed. Plain Java. */
final class Input {
    private Input() {}

    private static final String CYCLE = "+-×÷";

    private static char last(String s) {
        return s.isEmpty() ? 0 : s.charAt(s.length() - 1);
    }

    private static boolean unaryPlace(String s) {
        return s.isEmpty() || "(^√×÷+-".indexOf(last(s)) >= 0;
    }

    /** The * key: +, then −, ×, ÷ and round again. A minus sign where only a sign fits. */
    static String star(String s) {
        char c = last(s);
        if (c == 0 || c == '(' || c == '^' || c == '√') return s + "-";
        int at = CYCLE.indexOf(c);
        if (at < 0) return s + "+";
        String head = s.substring(0, s.length() - 1);
        if (c == '-' && unaryPlace(head)) return s; // a sign, not an operator
        return head + CYCLE.charAt((at + 1) % CYCLE.length());
    }

    static String digit(String s, char d) {
        char c = last(s);
        if (c == ')' || c == '%') s += "×";
        String n = number(s);
        if (n.equals("0")) s = s.substring(0, s.length() - 1); // no leading zeros
        return s + d;
    }

    static String point(String s) {
        String n = number(s);
        if (n.indexOf('.') >= 0) return s;
        char c = last(s);
        if (c == ')' || c == '%') s += "×";
        return n.isEmpty() ? s + "0." : s + ".";
    }

    /** Puts a palette symbol in; 'n' is the ± tile. */
    static String symbol(String s, char sym) {
        char c = last(s);
        if (sym == 'n') return negate(s);
        if (CYCLE.indexOf(sym) >= 0) {
            if (sym == '-' && (c == 0 || "(^√×÷".indexOf(c) >= 0)) return s + sym;
            while (!s.isEmpty() && "+-×÷^".indexOf(last(s)) >= 0) s = s.substring(0, s.length() - 1);
            return s.isEmpty() || last(s) == '(' ? s : s + sym;
        }
        if (sym == '^' || sym == '%' || sym == ')') {
            if (!(Character.isDigit(c) || c == ')' || c == '%' || c == '.')) return s;
            if (sym == ')' && count(s, '(') <= count(s, ')')) return s;
        }
        return s + sym;
    }

    private static String negate(String s) {
        int start = s.length() - number(s).length();
        String head = s.substring(0, start), n = s.substring(start);
        if (head.endsWith("-")) {
            String before = head.substring(0, head.length() - 1);
            return unaryPlace(before) ? before + n : before + "+" + n;
        }
        if (head.endsWith("+")) return head.substring(0, head.length() - 1) + "-" + n;
        return head + "-" + n;
    }

    private static String number(String s) {
        int i = s.length();
        while (i > 0 && (Character.isDigit(s.charAt(i - 1)) || s.charAt(i - 1) == '.')) i--;
        return s.substring(i);
    }

    private static int count(String s, char c) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == c) n++;
        return n;
    }
}
