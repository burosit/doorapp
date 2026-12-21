package app.doorboard;

/** Picks the Sky theme's background from the sun's height and the current weather. */
final class Sky {
    private Sky() {}

    private static final int[] NIGHT = {0xFF0F1630, 0xFF1E2A4F, 0xFF33355A};
    private static final int[] NIGHT_GREY = {0xFF121722, 0xFF232B3A, 0xFF343A48};
    private static final int[] TWILIGHT = {0xFF2E4672, 0xFF56668F, 0xFF8A7684};
    private static final int[] DAY = {0xFF285E9C, 0xFF3E78B6, 0xFF6E9CC8};
    private static final int[] DAY_GREY = {0xFF4B5869, 0xFF66758A, 0xFF8C97A6};
    private static final int[] DAY_WET = {0xFF33414F, 0xFF4A5A6B, 0xFF627284};

    /** Three colours, top to bottom. */
    static int[] colors(double lat, double lon, long time, String symbol) {
        double sun = elevation(lat, lon, time);
        String s = symbol == null ? "" : symbol;
        boolean wet = s.contains("rain") || s.contains("sleet") || s.contains("snow") || s.contains("thunder");
        boolean grey = wet || s.startsWith("cloudy") || s.startsWith("fog");
        if (sun < -6.0) return grey ? NIGHT_GREY : NIGHT;
        if (sun < 4.0) return TWILIGHT;
        if (wet) return DAY_WET;
        return grey ? DAY_GREY : DAY;
    }

    /** The sun's height above the horizon in degrees. Accurate to about half a degree. */
    static double elevation(double lat, double lon, long time) {
        double d = time / 86400000.0 + 2440587.5 - 2451545.0;
        double g = Math.toRadians(mod(357.529 + 0.98560028 * d, 360.0));
        double q = mod(280.459 + 0.98564736 * d, 360.0);
        double l = Math.toRadians(mod(q + 1.915 * Math.sin(g) + 0.020 * Math.sin(2 * g), 360.0));
        double e = Math.toRadians(23.439 - 0.00000036 * d);
        double ra = Math.atan2(Math.cos(e) * Math.sin(l), Math.cos(l));
        double dec = Math.asin(Math.sin(e) * Math.sin(l));
        double gmst = mod(18.697374558 + 24.06570982441908 * d, 24.0);
        double ha = Math.toRadians(mod(gmst * 15.0 + lon, 360.0)) - ra;
        double phi = Math.toRadians(lat);
        double alt = Math.asin(Math.sin(phi) * Math.sin(dec) + Math.cos(phi) * Math.cos(dec) * Math.cos(ha));
        return Math.toDegrees(alt);
    }

    private static double mod(double a, double m) {
        double r = a % m;
        return r < 0 ? r + m : r;
    }
}
