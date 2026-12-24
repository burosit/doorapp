package app.doorboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Random;
import java.util.TimeZone;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLException;

/**
 * Fetches hourly electricity prices from Strømligning (stromligning.dk/api, free for personal
 * non-commercial use): the published day-ahead prices plus their forecast after that, with the
 * grid tariffs, taxes, VAT and the supplier's add-on included. At most once an hour.
 */
final class Power {

    interface Listener {
        void onPowerChanged();
    }

    static final String DEFAULT_PRODUCT = "ok_el_lav_dansk-vindstroem";
    /** OK's current plans as Strømligning names them, plus a way to switch the card off. */
    static final String[][] PRODUCTS = {
            {"ok_el_lav_dansk-vindstroem", "OK El Lavt Forbrug, Dansk vindstr\u00F8m"},
            {"ok_el_lav", "OK El Lavt Forbrug"},
            {"ok_el_hoj_dansk-vindstroem", "OK El H\u00F8jt Forbrug, Dansk vindstr\u00F8m"},
            {"ok_el_hoj", "OK El H\u00F8jt Forbrug"},
            {"", "Don't show power prices"},
    };

    private static final String API = "https://stromligning.dk/api/";
    private static final long EVERY = 60 * 60000L;

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private Thread worker;
    private boolean cacheLoaded;
    private int failures;

    // Only read and written on the main thread.
    Prices.Day day;
    String error;

    Power(Context c) {
        app = c.getApplicationContext();
    }

    static String productName(String id) {
        for (String[] p : PRODUCTS) {
            if (p[0].equals(id)) return p[1];
        }
        return id;
    }

    void refreshIfDue(final Listener listener) {
        if (worker != null && worker.isAlive()) return;
        final String product = Prefs.powerProduct(app);
        if (product.length() == 0) {
            if (day != null || error != null) {
                day = null;
                error = null;
                if (listener != null) listener.onPowerChanged();
            }
            return;
        }
        SharedPreferences sp = Prefs.get(app);
        final long now = System.currentTimeMillis();
        final String place = Prefs.lat(app) + "," + Prefs.lon(app);
        final String key = product + "@" + place;
        final boolean keyChanged = !key.equals(sp.getString("powerKey", ""));
        final boolean due = keyChanged || now >= sp.getLong("powerNext", 0L);
        final boolean loadCache = !cacheLoaded;
        if (!due && !loadCache) return;
        worker = new Thread(new Runnable() {
            @Override
            public void run() {
                work(listener, product, place, key, keyChanged, loadCache, due);
            }
        }, "power");
        worker.start();
    }

    private void work(final Listener listener, String product, String place, String key, boolean keyChanged,
                      boolean loadCache, boolean due) {
        SharedPreferences sp = Prefs.get(app);
        File cache = new File(app.getFilesDir(), "power.json");
        Prices.Day d = null;
        String err = null;
        if (keyChanged) {
            cache.delete();
        } else if (loadCache) {
            d = parseSafe(Io.readFile(cache), sp.getLong("powerFetched", 0L));
        }
        if (due) {
            long now = System.currentTimeMillis();
            try {
                String grid = sp.getString("gridId", "");
                if (grid.length() == 0 || !place.equals(sp.getString("gridPlace", ""))) {
                    grid = findGrid();
                    sp.edit().putString("gridId", grid).putString("gridPlace", place).apply();
                }
                String body = get(pricesUrl(product, grid, now));
                d = parse(body, now);
                Io.writeFile(cache, body);
                sp.edit().putString("powerKey", key)
                        .putLong("powerFetched", now)
                        .putLong("powerNext", now + EVERY + random.nextInt(5 * 60000))
                        .apply();
                failures = 0;
            } catch (Exception e) {
                err = describe(e);
                long[] steps = {5, 10, 20, 30};
                sp.edit().putLong("powerNext", now + steps[Math.min(failures, steps.length - 1)] * 60000L).apply();
                failures++;
            }
        }
        final Prices.Day newDay = d;
        final String newError = err;
        final boolean fetched = due;
        final boolean clear = keyChanged;
        main.post(new Runnable() {
            @Override
            public void run() {
                cacheLoaded = true;
                if (clear) day = null;
                if (newDay != null) day = newDay;
                if (fetched) error = newError;
                if (listener != null) listener.onPowerChanged();
            }
        });
    }

    /** Which grid company (and so which tariffs) covers the board's location. */
    private String findGrid() throws Exception {
        String body = get(API + "suppliers/find?lat=" + Prefs.lat(app) + "&long=" + Prefs.lon(app));
        JSONArray a = new JSONArray(body);
        if (a.length() == 0) throw new IOException("no grid company found for this location");
        String id = a.getJSONObject(0).optString("id", "");
        if (id.length() == 0) throw new IOException("no grid company found for this location");
        return id;
    }

    private static String pricesUrl(String product, String grid, long now) {
        long from = now - now % Prices.HOUR;
        // "to" just before a full hour, or the API refuses hourly totals that would end mid-hour.
        // 8 days: as far as Strømligning's forecast goes (about a week), for the wash planner.
        long to = from + 8 * 24 * Prices.HOUR - 1000L;
        return API + "prices?productId=" + product + "&supplierId=" + grid
                + "&from=" + iso(from) + "&to=" + iso(to) + "&aggregation=1h&forecast=true&lean=true";
    }

    private String get(String url) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        try {
            if (con instanceof HttpsURLConnection) {
                ((HttpsURLConnection) con).setSSLSocketFactory(Tls.factory(app));
            }
            con.setConnectTimeout(15000);
            con.setReadTimeout(20000);
            con.setUseCaches(false);
            con.setRequestProperty("User-Agent", "Doorboard (personal, https://github.com/burosit/doorapp)");
            con.setRequestProperty("Accept", "application/json");
            int code = con.getResponseCode();
            if (code == 429) throw new IOException("too many requests, trying later");
            if (code != 200) throw new IOException("Str\u00F8mligning answered " + code);
            return Io.readAll(con.getInputStream());
        } finally {
            con.disconnect();
        }
    }

    static Prices.Day parseSafe(String body, long fetched) {
        if (body == null) return null;
        try {
            return parse(body, fetched);
        } catch (JSONException e) {
            return null;
        }
    }

    static Prices.Day parse(String body, long fetched) throws JSONException {
        JSONArray a = new JSONArray(body);
        Prices.Day d = new Prices.Day();
        d.fetched = fetched;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            long t = parseIso(o.optString("date", null));
            double price = o.optDouble("price", Double.NaN);
            if (t == 0L || Double.isNaN(price)) continue;
            Prices.Price p = new Prices.Price();
            p.time = t;
            p.price = price;
            p.forecast = o.optBoolean("forecast", false);
            d.hours.add(p);
        }
        return d;
    }

    private static String iso(long t) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date(t));
    }

    static long parseIso(String s) {
        if (s == null) return 0L;
        String[] patterns = {"yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'"};
        for (String pattern : patterns) {
            SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.US);
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            try {
                return f.parse(s).getTime();
            } catch (ParseException ignored) {
                // Try the next pattern.
            }
        }
        return 0L;
    }

    private static String describe(Exception e) {
        if (e instanceof UnknownHostException) return "no internet";
        if (e instanceof SocketTimeoutException) return "timed out";
        if (e instanceof SSLException) return "secure connection failed";
        if (e instanceof JSONException) return "unexpected data";
        String m = e.getMessage();
        if (m == null || m.length() == 0) m = e.getClass().getSimpleName();
        return m.length() > 60 ? m.substring(0, 60) : m;
    }
}
