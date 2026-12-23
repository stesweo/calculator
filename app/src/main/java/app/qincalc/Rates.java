package app.qincalc;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.MathContext;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** European Central Bank reference rates, cached on the phone. */
final class Rates {
    private Rates() {}

    private static final String URL_DAILY = "https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml";
    private static final Pattern CUBE =
            Pattern.compile("currency=['\"]([A-Z]{3})['\"]\\s+rate=['\"]([0-9.]+)['\"]");
    private static final long STALE_MS = 6 * 3600_000L;
    static boolean loading;

    /** One unit per currency; the factor is its value in euros. Empty before the first download. */
    static Units.Unit[] units(SharedPreferences p) {
        Map<String, BigDecimal> perEuro = parse(p.getString("rates", ""));
        if (perEuro.isEmpty()) return new Units.Unit[0];
        perEuro.put("EUR", BigDecimal.ONE);
        List<String> codes = new ArrayList<>(perEuro.keySet());
        java.util.Collections.sort(codes);
        Units.Unit[] out = new Units.Unit[codes.size()];
        for (int i = 0; i < out.length; i++) {
            String code = codes.get(i);
            String name = code;
            try {
                name = java.util.Currency.getInstance(code).getDisplayName();
            } catch (IllegalArgumentException ignored) {
                // unknown to this Android version: show the code
            }
            out[i] = new Units.Unit(code, name,
                    BigDecimal.ONE.divide(perEuro.get(code), MathContext.DECIMAL128), BigDecimal.ZERO);
        }
        return out;
    }

    private static Map<String, BigDecimal> parse(String xml) {
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        Matcher m = CUBE.matcher(xml);
        while (m.find()) {
            BigDecimal r = new BigDecimal(m.group(2));
            if (r.signum() > 0) out.put(m.group(1), r);
        }
        return out;
    }

    static boolean stale(SharedPreferences p) {
        return System.currentTimeMillis() - p.getLong("ratesAt", 0) > STALE_MS;
    }

    /** Downloads in the background, then runs {@code done} on the main thread. */
    static void refresh(SharedPreferences p, Runnable done) {
        if (loading) return;
        loading = true;
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(URL_DAILY).openConnection();
                c.setConnectTimeout(10_000);
                c.setReadTimeout(10_000);
                try (InputStream in = c.getInputStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    for (int n; (n = in.read(buf)) > 0 && out.size() < 200_000; ) out.write(buf, 0, n);
                    String xml = out.toString("UTF-8");
                    if (!parse(xml).isEmpty()) {
                        p.edit().putString("rates", xml).putLong("ratesAt", System.currentTimeMillis()).apply();
                    }
                } finally {
                    c.disconnect();
                }
            } catch (Exception ignored) {
                // offline: keep the last rates
            }
            main.post(() -> {
                loading = false;
                done.run();
            });
        }).start();
    }
}
