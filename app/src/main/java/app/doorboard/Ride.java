package app.doorboard;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * Wind for the bike ride between Emdrup station and Nordhavn station. Plain Java, so it can be
 * checked off the tablet.
 */
final class Ride {
    /** Compass bearing from Emdrup station (55.72056, 12.54111) to Nordhavn station (55.70528, 12.59083). */
    static final double TO_WORK = 118.6;
    static final double HOME = (TO_WORK + 180.0) % 360.0;
    static final long LENGTH = 60 * 60000L;

    static final int CALM = 0;
    static final int TAIL = 1;
    static final int HEAD = 2;
    static final int SIDE = 3;

    private Ride() {}

    static final class Leg {
        boolean toWork;
        long start;
        /** "Today", "Tomorrow" or a weekday name. */
        String day;
        int kind;
        double speed;
        double gust = Double.NaN;
        /** Where the wind blows towards, relative to the way you ride: 0 pushes you along, 180 is in your face. */
        double towards;
        /** "from the left" or "from the right" for side wind, else null. */
        String side;
    }

    /** The next ride to work and the next ride home on a weekday, earliest first. */
    static List<Leg> next(Wx.Forecast f, long now, int workMinutes, int homeMinutes) {
        List<Leg> out = new ArrayList<>();
        if (f == null || f.hours.isEmpty()) return out;
        Leg work = leg(f, now, workMinutes, true);
        Leg home = leg(f, now, homeMinutes, false);
        if (work != null) out.add(work);
        if (home != null) out.add(home);
        if (out.size() == 2 && out.get(1).start < out.get(0).start) out.add(out.remove(0));
        return out;
    }

    private static Leg leg(Wx.Forecast f, long now, int minutes, boolean toWork) {
        Calendar c = Calendar.getInstance();
        for (int i = 0; i < 8; i++) {
            c.setTimeInMillis(now);
            c.add(Calendar.DAY_OF_YEAR, i);
            int dow = c.get(Calendar.DAY_OF_WEEK);
            if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) continue;
            c.set(Calendar.HOUR_OF_DAY, minutes / 60);
            c.set(Calendar.MINUTE, minutes % 60);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            long start = c.getTimeInMillis();
            if (start + LENGTH <= now) continue;
            Leg leg = wind(f, start, toWork);
            if (leg == null) return null;
            leg.day = i == 0 ? "Today" : (i == 1 ? "Tomorrow" : dayName(dow));
            return leg;
        }
        return null;
    }

    /** Averages the hourly forecast over the ride, or null if the forecast doesn't reach that far. */
    static Leg wind(Wx.Forecast f, long start, boolean toWork) {
        long from = start - 30 * 60000L;
        long to = start + LENGTH;
        double u = 0;
        double v = 0;
        double speed = 0;
        double gust = Double.NaN;
        int n = 0;
        for (Wx.Hour h : f.hours) {
            if (h.time < from || h.time > to) continue;
            if (Double.isNaN(h.wind) || Double.isNaN(h.windFrom)) continue;
            double rad = Math.toRadians(h.windFrom);
            u += h.wind * Math.sin(rad);
            v += h.wind * Math.cos(rad);
            speed += h.wind;
            if (!Double.isNaN(h.gust)) gust = Double.isNaN(gust) ? h.gust : Math.max(gust, h.gust);
            n++;
        }
        if (n == 0) {
            // Further out MET only gives 6-hour steps; use the nearest one within 3 hours.
            Wx.Hour near = null;
            for (Wx.Hour h : f.hours) {
                if (Double.isNaN(h.wind) || Double.isNaN(h.windFrom)) continue;
                if (Math.abs(h.time - start) > 3 * 3600000L) continue;
                if (near == null || Math.abs(h.time - start) < Math.abs(near.time - start)) near = h;
            }
            if (near == null) return null;
            double rad = Math.toRadians(near.windFrom);
            u = near.wind * Math.sin(rad);
            v = near.wind * Math.cos(rad);
            speed = near.wind;
            gust = near.gust;
            n = 1;
        }
        Leg leg = new Leg();
        leg.toWork = toWork;
        leg.start = start;
        leg.speed = speed / n;
        leg.gust = gust;
        double windFrom = (Math.toDegrees(Math.atan2(u, v)) + 360.0) % 360.0;
        double bearing = toWork ? TO_WORK : HOME;
        // Where the wind comes from, seen from the bike: 0 is straight ahead.
        double rel = ((windFrom - bearing) % 360.0 + 360.0) % 360.0;
        leg.towards = (rel + 180.0) % 360.0;
        if (leg.speed < 1.5) {
            leg.kind = CALM;
        } else if (rel <= 45.0 || rel >= 315.0) {
            leg.kind = HEAD;
        } else if (rel >= 135.0 && rel <= 225.0) {
            leg.kind = TAIL;
        } else {
            leg.kind = SIDE;
            leg.side = rel < 180.0 ? "from the right" : "from the left";
        }
        return leg;
    }

    static String kindName(int kind) {
        switch (kind) {
            case TAIL:
                return "Tailwind";
            case HEAD:
                return "Headwind";
            case SIDE:
                return "Side wind";
            default:
                return "Calm";
        }
    }

    private static String dayName(int dow) {
        String[] names = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
        return names[dow - 1];
    }
}
