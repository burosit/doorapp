package app.doorboard;

import java.util.ArrayList;
import java.util.List;

/** Weather data as the board needs it. Plain Java, so the drawing can be tested off the tablet. */
final class Wx {
    private Wx() {}

    static final class Hour {
        long time;
        double temp = Double.NaN;
        double wind = Double.NaN;
        /** Where the wind comes from, in degrees clockwise from north. */
        double windFrom = Double.NaN;
        double gust = Double.NaN;
        double precip = Double.NaN;
        String symbol;
    }

    static final class Forecast {
        final List<Hour> hours = new ArrayList<>();

        /** The forecast hour that covers the given moment. */
        Hour at(long now) {
            Hour best = null;
            for (Hour h : hours) {
                if (h.time <= now) best = h;
                else break;
            }
            if (best == null && !hours.isEmpty()) best = hours.get(0);
            return best;
        }
    }

    static final class RainPoint {
        long time;
        double rate = Double.NaN;
    }

    static final class Nowcast {
        final List<RainPoint> points = new ArrayList<>();
        String coverage = "";
        double temp = Double.NaN;
        double wind = Double.NaN;
        String symbol;

        boolean isFresh(long now) {
            return !points.isEmpty() && Math.abs(points.get(0).time - now) < 45 * 60000L;
        }

        boolean hasRadar() {
            if (!"ok".equals(coverage)) return false;
            for (RainPoint p : points) {
                if (!Double.isNaN(p.rate)) return true;
            }
            return false;
        }
    }
}
