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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.TimeZone;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLException;

/**
 * Fetches the forecast (Locationforecast) and the 90 minute rain radar forecast (Nowcast) from
 * MET Norway, following their terms: an identifying User-Agent with a contact email, caching until
 * the Expires time, If-Modified-Since, and no fetching while the board isn't on screen.
 */
final class Weather {

    interface Listener {
        void onWeatherChanged();
    }

    private static final String FORECAST = "f_";
    private static final String NOWCAST = "n_";
    private static final long MIN_FORECAST = 30 * 60000L;
    private static final long MIN_NOWCAST = 5 * 60000L;
    private static final long MAX_WAIT = 2 * 60 * 60000L;

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private Thread worker;
    private boolean cacheLoaded;
    private int failures;

    // Only read and written on the main thread.
    Wx.Forecast forecast;
    Wx.Nowcast nowcast;
    String error;

    Weather(Context c) {
        app = c.getApplicationContext();
    }

    /** Starts a background fetch if anything is due. Cheap to call often. */
    void refreshIfDue(final Listener listener) {
        if (worker != null && worker.isAlive()) return;
        final boolean ready = Prefs.weatherReady(app);
        final long now = System.currentTimeMillis();
        SharedPreferences sp = Prefs.get(app);
        // The endpoint is part of the key, so the switch to "complete" fetches afresh once.
        final String key = "complete:" + Prefs.lat(app) + "," + Prefs.lon(app);
        final boolean keyChanged = ready && !key.equals(sp.getString("cacheKey", ""));
        final boolean forecastDue = ready && (keyChanged || now >= sp.getLong(FORECAST + "next", 0L));
        final boolean nowcastDue = ready && (keyChanged || now >= sp.getLong(NOWCAST + "next", 0L));
        final boolean loadCache = !cacheLoaded;
        if (!loadCache && !forecastDue && !nowcastDue) return;
        worker = new Thread(new Runnable() {
            @Override
            public void run() {
                work(listener, key, keyChanged, loadCache, forecastDue, nowcastDue);
            }
        }, "weather");
        worker.start();
    }

    private void work(final Listener listener, String key, boolean keyChanged, boolean loadCache,
                      boolean forecastDue, boolean nowcastDue) {
        SharedPreferences sp = Prefs.get(app);
        File fFile = new File(app.getFilesDir(), "forecast.json");
        File nFile = new File(app.getFilesDir(), "nowcast.json");
        if (keyChanged) {
            fFile.delete();
            nFile.delete();
            sp.edit().putString("cacheKey", key)
                    .remove(FORECAST + "lm").remove(NOWCAST + "lm")
                    .putLong(FORECAST + "next", 0L).putLong(NOWCAST + "next", 0L)
                    .apply();
        }

        Wx.Forecast f = null;
        Wx.Nowcast n = null;
        String err = null;
        if (loadCache || keyChanged) {
            f = parseForecastSafe(Io.readFile(fFile));
            n = parseNowcastSafe(Io.readFile(nFile));
        }
        if (forecastDue) {
            try {
                String body = fetch(forecastUrl(), fFile, FORECAST, MIN_FORECAST);
                if (body != null) f = parseForecast(body);
            } catch (Exception e) {
                err = describe(e);
            }
        }
        if (nowcastDue) {
            try {
                String body = fetch(nowcastUrl(), nFile, NOWCAST, MIN_NOWCAST);
                if (body != null) n = parseNowcast(body);
            } catch (Exception e) {
                if (err == null) err = describe(e);
            }
        }
        final boolean fetched = forecastDue || nowcastDue;
        if (fetched) {
            if (err == null) {
                failures = 0;
                sp.edit().putLong("lastOk", System.currentTimeMillis()).apply();
            } else {
                failures++;
            }
        }

        final Wx.Forecast newForecast = f;
        final Wx.Nowcast newNowcast = n;
        final String newError = err;
        final boolean clear = keyChanged;
        main.post(new Runnable() {
            @Override
            public void run() {
                cacheLoaded = true;
                if (clear) {
                    forecast = null;
                    nowcast = null;
                }
                if (newForecast != null) forecast = newForecast;
                if (newNowcast != null) nowcast = newNowcast;
                if (fetched) error = newError;
                if (listener != null) listener.onWeatherChanged();
            }
        });
    }

    /** Returns the new body, or null when MET says nothing has changed. */
    private String fetch(String url, File cache, String prefix, long minWait) throws Exception {
        SharedPreferences sp = Prefs.get(app);
        long now = System.currentTimeMillis();
        String lastModified = cache.exists() ? sp.getString(prefix + "lm", null) : null;
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        try {
            if (con instanceof HttpsURLConnection) {
                ((HttpsURLConnection) con).setSSLSocketFactory(Tls.factory(app));
            }
            con.setConnectTimeout(15000);
            con.setReadTimeout(20000);
            con.setUseCaches(false);
            con.setRequestProperty("User-Agent", userAgent());
            con.setRequestProperty("Accept", "application/json");
            if (lastModified != null) con.setRequestProperty("If-Modified-Since", lastModified);

            int code = con.getResponseCode();
            long expires = parseHttpDate(con.getHeaderField("Expires"));
            long next = Math.min(Math.max(now + minWait, expires), now + MAX_WAIT) + random.nextInt(20000);
            if (code == 304) {
                sp.edit().putLong(prefix + "next", next).apply();
                return null;
            }
            if (code != 200) {
                if (code == 403) throw new IOException("MET refused the request (403)");
                if (code == 429) throw new IOException("MET says too many requests (429)");
                throw new IOException("MET answered " + code);
            }
            String body = Io.readAll(con.getInputStream());
            Io.writeFile(cache, body);
            sp.edit().putString(prefix + "lm", con.getHeaderField("Last-Modified"))
                    .putLong(prefix + "next", next)
                    .apply();
            return body;
        } catch (Exception e) {
            sp.edit().putLong(prefix + "next", now + backoff()).apply();
            throw e;
        } finally {
            con.disconnect();
        }
    }

    private long backoff() {
        long[] steps = {2, 5, 10, 15};
        return steps[Math.min(failures, steps.length - 1)] * 60000L;
    }

    private String forecastUrl() {
        // "complete" rather than "compact", for the wind gusts on the ride card.
        return "https://api.met.no/weatherapi/locationforecast/2.0/complete?lat=" + Prefs.lat(app) + "&lon=" + Prefs.lon(app);
    }

    private String nowcastUrl() {
        return "https://api.met.no/weatherapi/nowcast/2.0/complete?lat=" + Prefs.lat(app) + "&lon=" + Prefs.lon(app);
    }

    private String userAgent() {
        String version = "1.0";
        try {
            version = app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName;
        } catch (Exception ignored) {
            // Keep the default.
        }
        return "Doorboard/" + version + " " + Prefs.email(app);
    }

    private static String describe(Exception e) {
        if (e instanceof UnknownHostException) return "no internet";
        if (e instanceof SocketTimeoutException) return "timed out";
        if (e instanceof SSLException) return "secure connection failed";
        if (e instanceof JSONException) return "unexpected data from MET";
        String m = e.getMessage();
        if (m == null || m.length() == 0) m = e.getClass().getSimpleName();
        return m.length() > 60 ? m.substring(0, 60) : m;
    }

    // ---- Parsing ----

    static Wx.Forecast parseForecastSafe(String body) {
        if (body == null) return null;
        try {
            return parseForecast(body);
        } catch (JSONException e) {
            return null;
        }
    }

    static Wx.Nowcast parseNowcastSafe(String body) {
        if (body == null) return null;
        try {
            return parseNowcast(body);
        } catch (JSONException e) {
            return null;
        }
    }

    static Wx.Forecast parseForecast(String body) throws JSONException {
        JSONObject props = new JSONObject(body).getJSONObject("properties");
        JSONArray ts = props.getJSONArray("timeseries");
        Wx.Forecast f = new Wx.Forecast();
        for (int i = 0; i < ts.length(); i++) {
            JSONObject o = ts.optJSONObject(i);
            if (o == null) continue;
            JSONObject data = o.optJSONObject("data");
            long time = parseIso(o.optString("time", null));
            if (data == null || time == 0) continue;
            Wx.Hour h = new Wx.Hour();
            h.time = time;
            JSONObject d = details(data.optJSONObject("instant"));
            if (d != null) {
                h.temp = d.optDouble("air_temperature", Double.NaN);
                h.wind = d.optDouble("wind_speed", Double.NaN);
                h.windFrom = d.optDouble("wind_from_direction", Double.NaN);
                h.gust = d.optDouble("wind_speed_of_gust", Double.NaN);
            }
            JSONObject next1 = data.optJSONObject("next_1_hours");
            if (next1 != null) {
                h.symbol = symbol(next1);
                JSONObject nd = details(next1);
                if (nd != null) h.precip = nd.optDouble("precipitation_amount", Double.NaN);
            } else {
                JSONObject next6 = data.optJSONObject("next_6_hours");
                if (next6 != null) h.symbol = symbol(next6);
            }
            f.hours.add(h);
        }
        return f;
    }

    static Wx.Nowcast parseNowcast(String body) throws JSONException {
        JSONObject props = new JSONObject(body).getJSONObject("properties");
        Wx.Nowcast n = new Wx.Nowcast();
        JSONObject meta = props.optJSONObject("meta");
        if (meta != null) n.coverage = meta.optString("radar_coverage", "");
        JSONArray ts = props.getJSONArray("timeseries");
        for (int i = 0; i < ts.length(); i++) {
            JSONObject o = ts.optJSONObject(i);
            if (o == null) continue;
            JSONObject data = o.optJSONObject("data");
            long time = parseIso(o.optString("time", null));
            if (data == null || time == 0) continue;
            Wx.RainPoint p = new Wx.RainPoint();
            p.time = time;
            JSONObject d = details(data.optJSONObject("instant"));
            if (d != null) {
                if (d.has("precipitation_rate")) p.rate = d.optDouble("precipitation_rate", Double.NaN);
                if (n.points.isEmpty()) {
                    n.temp = d.optDouble("air_temperature", Double.NaN);
                    n.wind = d.optDouble("wind_speed", Double.NaN);
                }
            }
            if (n.points.isEmpty()) {
                JSONObject next1 = data.optJSONObject("next_1_hours");
                if (next1 != null) n.symbol = symbol(next1);
            }
            n.points.add(p);
        }
        return n;
    }

    private static JSONObject details(JSONObject o) {
        return o == null ? null : o.optJSONObject("details");
    }

    private static String symbol(JSONObject period) {
        JSONObject s = period.optJSONObject("summary");
        if (s == null) return null;
        String code = s.optString("symbol_code", "");
        return code.length() == 0 ? null : code;
    }

    static long parseIso(String s) {
        if (s == null) return 0L;
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        try {
            return f.parse(s).getTime();
        } catch (ParseException e) {
            return 0L;
        }
    }

    static long parseHttpDate(String s) {
        if (s == null) return 0L;
        SimpleDateFormat f = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("GMT"));
        try {
            return f.parse(s).getTime();
        } catch (ParseException e) {
            return 0L;
        }
    }
}
