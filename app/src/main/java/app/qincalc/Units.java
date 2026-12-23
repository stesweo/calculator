package app.qincalc;

import java.math.BigDecimal;
import java.math.MathContext;

/** Unit tables. base = value × factor + offset. Plain Java. */
final class Units {
    private Units() {}

    static final class Unit {
        final String symbol, name;
        final BigDecimal factor, offset;

        Unit(String symbol, String name, String factor) {
            this(symbol, name, new BigDecimal(factor), BigDecimal.ZERO);
        }

        Unit(String symbol, String name, BigDecimal factor, BigDecimal offset) {
            this.symbol = symbol;
            this.name = name;
            this.factor = factor;
            this.offset = offset;
        }
    }

    private static Unit u(String s, String n, String f) {
        return new Unit(s, n, f);
    }

    static final String[] CATEGORIES = {"LENGTH", "AREA", "VOLUME", "MASS", "TEMPERATURE", "TIME",
            "SPEED", "PRESSURE", "ENERGY"};
    static final int TEMPERATURE = 4;

    private static final BigDecimal FIVE_NINTHS =
            new BigDecimal(5).divide(new BigDecimal(9), MathContext.DECIMAL128);

    static final Unit[][] ALL = {
            {u("mm", "Millimetre", "0.001"), u("cm", "Centimetre", "0.01"), u("m", "Metre", "1"),
                    u("km", "Kilometre", "1000"), u("in", "Inch", "0.0254"), u("ft", "Foot", "0.3048"),
                    u("yd", "Yard", "0.9144"), u("mi", "Mile", "1609.344"), u("nmi", "Nautical mile", "1852")},
            {u("cm²", "Square cm", "0.0001"), u("m²", "Square metre", "1"), u("ha", "Hectare", "10000"),
                    u("km²", "Square km", "1000000"), u("in²", "Square inch", "0.00064516"),
                    u("ft²", "Square foot", "0.09290304"), u("ac", "Acre", "4046.8564224"),
                    u("mi²", "Square mile", "2589988.110336")},
            {u("ml", "Millilitre", "0.001"), u("l", "Litre", "1"), u("m³", "Cubic metre", "1000"),
                    u("tsp", "Teaspoon (US)", "0.00492892159375"), u("tbsp", "Tablespoon (US)", "0.01478676478125"),
                    u("fl oz", "Fluid ounce (US)", "0.0295735295625"), u("cup", "Cup (US)", "0.2365882365"),
                    u("pt", "Pint (US)", "0.473176473"), u("gal", "Gallon (US)", "3.785411784")},
            {u("mg", "Milligram", "0.000001"), u("g", "Gram", "0.001"), u("kg", "Kilogram", "1"),
                    u("t", "Tonne", "1000"), u("oz", "Ounce", "0.028349523125"), u("lb", "Pound", "0.45359237"),
                    u("st", "Stone", "6.35029318")},
            {u("°C", "Celsius", "1"),
                    new Unit("°F", "Fahrenheit", FIVE_NINTHS,
                            FIVE_NINTHS.multiply(new BigDecimal(-32), MathContext.DECIMAL128)),
                    new Unit("K", "Kelvin", BigDecimal.ONE, new BigDecimal("-273.15"))},
            {u("ms", "Millisecond", "0.001"), u("s", "Second", "1"), u("min", "Minute", "60"),
                    u("h", "Hour", "3600"), u("d", "Day", "86400"), u("wk", "Week", "604800"),
                    u("mo", "Month (average)", "2629746"), u("yr", "Year (average)", "31556952")},
            {u("m/s", "Metres per second", "1"),
                    new Unit("km/h", "Km per hour", BigDecimal.ONE.divide(new BigDecimal("3.6"), MathContext.DECIMAL128), BigDecimal.ZERO),
                    u("mph", "Miles per hour", "0.44704"),
                    new Unit("kn", "Knot", new BigDecimal(1852).divide(new BigDecimal(3600), MathContext.DECIMAL128), BigDecimal.ZERO),
                    u("ft/s", "Feet per second", "0.3048")},
            {u("Pa", "Pascal", "1"), u("hPa", "Hectopascal", "100"), u("kPa", "Kilopascal", "1000"),
                    u("bar", "Bar", "100000"), u("atm", "Atmosphere", "101325"), u("psi", "Pound per sq inch", "6894.757293168"),
                    u("mmHg", "Millimetre of mercury", "133.322387415")},
            {u("J", "Joule", "1"), u("kJ", "Kilojoule", "1000"), u("cal", "Calorie", "4.184"),
                    u("kcal", "Kilocalorie", "4184"), u("Wh", "Watt hour", "3600"),
                    u("kWh", "Kilowatt hour", "3600000"), u("BTU", "British thermal unit", "1055.05585262")},
    };

    static BigDecimal convert(BigDecimal v, Unit from, Unit to) {
        BigDecimal base = v.multiply(from.factor, MathContext.DECIMAL128).add(from.offset);
        return base.subtract(to.offset).divide(to.factor, MathContext.DECIMAL128);
    }
}
