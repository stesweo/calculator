package app.qincalc;

import java.math.BigDecimal;
import java.math.MathContext;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Expression evaluation and number formatting. Plain Java. Expressions use '.', + - × ÷ ^ √ ( ) %.
 * Usual precedence; "50+10%" is 55 and "200×10%" is 20.
 */
final class Calc {
    private Calc() {}

    private static final MathContext MC = MathContext.DECIMAL128;

    private static final class Value {
        final BigDecimal v;
        final boolean percent; // a bare "n%", which + and - read as a share of the left side

        Value(BigDecimal v, boolean percent) {
            this.v = v;
            this.percent = percent;
        }
    }

    private static final class Parser {
        final String s;
        int i, depth;

        Parser(String s) {
            this.s = s;
        }

        char peek() {
            return i < s.length() ? s.charAt(i) : 0;
        }

        boolean eat(char c) {
            if (peek() != c) return false;
            i++;
            return true;
        }

        BigDecimal sum() {
            BigDecimal a = product().v;
            while (peek() == '+' || peek() == '-') {
                boolean minus = s.charAt(i++) == '-';
                Value b = product();
                BigDecimal x = b.percent ? a.multiply(b.v, MC) : b.v;
                a = minus ? a.subtract(x, MC) : a.add(x, MC);
            }
            return a;
        }

        Value product() {
            Value a = signed();
            while (true) {
                if (eat('×')) a = new Value(a.v.multiply(signed().v, MC), false);
                else if (eat('÷')) {
                    BigDecimal d = signed().v;
                    if (d.signum() == 0) throw new ArithmeticException("Cannot divide by zero");
                    a = new Value(a.v.divide(d, MC), false);
                } else if (peek() == '(' || peek() == '√' || Character.isDigit(peek())) {
                    a = new Value(a.v.multiply(signed().v, MC), false); // 2(3), 2√9
                } else return a;
            }
        }

        Value signed() {
            if (++depth > 200) throw new ArithmeticException("Too long");
            Value r;
            if (eat('-')) {
                Value v = signed();
                r = new Value(v.v.negate(), v.percent);
            } else {
                r = power();
            }
            depth--;
            return r;
        }

        Value power() {
            Value a = postfix();
            if (eat('^')) return new Value(pow(a.v, signed().v), false);
            return a;
        }

        Value postfix() {
            BigDecimal v = atom();
            boolean percent = false;
            while (eat('%')) {
                v = v.divide(BigDecimal.valueOf(100), MC);
                percent = true;
            }
            return new Value(v, percent);
        }

        BigDecimal atom() {
            if (eat('√')) {
                BigDecimal x = signed().v;
                if (x.signum() < 0) throw new ArithmeticException("Root of a negative number");
                return real(Math.sqrt(x.doubleValue()));
            }
            if (eat('(')) {
                BigDecimal v = sum();
                eat(')'); // missing closing brackets are forgiven
                return v;
            }
            int start = i;
            while (Character.isDigit(peek()) || peek() == '.') i++;
            if (i > start && eat('E')) {
                if (!eat('+')) eat('-');
                while (Character.isDigit(peek())) i++;
            }
            try {
                return new BigDecimal(s.substring(start, i));
            } catch (NumberFormatException e) {
                throw new ArithmeticException("Incomplete calculation");
            }
        }
    }

    private static BigDecimal real(double d) {
        if (Double.isNaN(d) || Double.isInfinite(d)) throw new ArithmeticException("Out of range");
        return BigDecimal.valueOf(d);
    }

    private static BigDecimal pow(BigDecimal a, BigDecimal b) {
        double exp = b.doubleValue();
        if (exp == Math.rint(exp) && Math.abs(exp) <= 999 && (a.signum() != 0 || exp >= 0)) {
            return a.pow((int) exp, MC);
        }
        return real(Math.pow(a.doubleValue(), exp));
    }

    static BigDecimal eval(String expr) {
        Parser p = new Parser(expr);
        BigDecimal v = p.sum();
        if (p.i < expr.length()) throw new ArithmeticException("Check the brackets");
        if (Math.abs((long) v.precision() - v.scale()) > 5000) throw new ArithmeticException("Out of range");
        return v;
    }

    /** Twelve significant digits, '.' decimal point, E notation for very big or small values. */
    static String plain(BigDecimal v) {
        v = v.round(new MathContext(12));
        if (v.signum() == 0) return "0";
        v = v.stripTrailingZeros();
        int exp = v.precision() - v.scale() - 1;
        if (exp >= 15 || exp < -9) {
            return v.movePointLeft(exp).stripTrailingZeros().toPlainString() + "E" + (exp > 0 ? "+" : "") + exp;
        }
        return v.toPlainString();
    }

    /** For display: groups thousands and uses the phone's separators. */
    static String pretty(String expr) {
        DecimalFormatSymbols sym = DecimalFormatSymbols.getInstance(Locale.getDefault());
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < expr.length(); ) {
            char c = expr.charAt(i);
            if (!(c >= '0' && c <= '9') && c != '.') {
                out.append(c == '-' ? '−' : c);
                i++;
                continue;
            }
            int end = i;
            while (end < expr.length() && (expr.charAt(end) == '.' || (expr.charAt(end) >= '0' && expr.charAt(end) <= '9'))) end++;
            String n = expr.substring(i, end);
            int dot = n.indexOf('.');
            int whole = dot < 0 ? n.length() : dot;
            boolean exponent = i >= 2 && expr.charAt(i - 2) == 'E';
            for (int k = 0; k < whole; k++) {
                if (k > 0 && (whole - k) % 3 == 0 && !exponent) out.append(sym.getGroupingSeparator());
                out.append(n.charAt(k));
            }
            if (dot >= 0) out.append(sym.getDecimalSeparator()).append(n.substring(dot + 1));
            i = end;
        }
        return out.toString();
    }
}
