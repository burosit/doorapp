package app.doorboard;

import android.content.Context;
import android.content.SharedPreferences;

/** The app's saved settings. */
final class Prefs {
    static final String DEFAULT_LAT = "55.72";
    static final String DEFAULT_LON = "12.54";
    static final String DEFAULT_PLACE = "Emdrup";
    /** Every day, 06:30 to 09:30. Format: days,start,end where days is a Monday-first bitmask. */
    static final String DEFAULT_WINDOWS = "127,390,570";

    private Prefs() {}

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences("board", Context.MODE_PRIVATE);
    }

    /** Things to remember, one per line. */
    static String notes(Context c) {
        return get(c).getString("notes", "");
    }

    static void setNotes(Context c, String s) {
        get(c).edit().putString("notes", s.trim()).apply();
    }

    static String email(Context c) {
        return get(c).getString("email", "").trim();
    }

    static boolean termsAccepted(Context c) {
        return get(c).getBoolean("terms", false);
    }

    /** Weather is only fetched once a person has accepted MET's terms and given a contact email. */
    static boolean weatherReady(Context c) {
        String e = email(c);
        return termsAccepted(c) && e.indexOf('@') > 0 && e.lastIndexOf('.') > e.indexOf('@');
    }

    static String place(Context c) {
        return get(c).getString("place", DEFAULT_PLACE);
    }

    static String lat(Context c) {
        return get(c).getString("lat", DEFAULT_LAT);
    }

    static String lon(Context c) {
        return get(c).getString("lon", DEFAULT_LON);
    }

    static double latValue(Context c) {
        return parse(lat(c), 55.72);
    }

    static double lonValue(Context c) {
        return parse(lon(c), 12.54);
    }

    private static double parse(String s, double fallback) {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    static String theme(Context c) {
        return get(c).getString("theme", "pop");
    }

    /** Strømligning's id for the electricity plan, or "" to hide the power card. */
    static String powerProduct(Context c) {
        return get(c).getString("powerProduct", Power.DEFAULT_PRODUCT);
    }

    /** When the ride to work starts, in minutes after midnight. */
    static int rideWork(Context c) {
        return get(c).getInt("rideWork", 8 * 60 + 30);
    }

    /** When the ride home starts, in minutes after midnight. */
    static int rideHome(Context c) {
        return get(c).getInt("rideHome", 16 * 60);
    }

    static boolean dimOutside(Context c) {
        return get(c).getBoolean("dimOutside", false);
    }

    static long awakeUntil(Context c) {
        return get(c).getLong("awakeUntil", 0L);
    }

    static void setAwakeUntil(Context c, long time) {
        get(c).edit().putLong("awakeUntil", time).apply();
    }
}
