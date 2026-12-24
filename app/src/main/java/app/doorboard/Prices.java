package app.doorboard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Hourly electricity prices and the cheapest times to run the washing machine. Plain Java. */
final class Prices {
    static final long HOUR = 3600000L;
    /** Windows must start within this long from now. */
    static final long HORIZON = 24 * HOUR;

    private Prices() {}

    static final class Price {
        long time;
        /** Total kr/kWh, with VAT, grid tariffs, taxes and the supplier's add-on. */
        double price;
        /** True when it's Strømligning's forecast rather than a published day-ahead price. */
        boolean forecast;
    }

    static final class Window {
        long start;
        long end;
        double average;
        boolean forecast;
    }

    static final class Day {
        final List<Price> hours = new ArrayList<>();
        long fetched;

        /** The price for the hour that holds the given moment, or null. */
        Price at(long time) {
            for (Price p : hours) {
                if (time >= p.time && time < p.time + HOUR) return p;
            }
            return null;
        }

        /** Hourly prices from the current hour on, as many as there are up to the given count. */
        List<Price> from(long now, int count) {
            List<Price> out = new ArrayList<>();
            for (Price p : hours) {
                if (p.time + HOUR <= now) continue;
                out.add(p);
                if (out.size() >= count) break;
            }
            return out;
        }
    }

    /**
     * Up to {@code count} windows of {@code length} hours that don't overlap, cheapest first.
     * They start on the hour, from now (or the current hour in its first 10 minutes) to 24 hours ahead.
     */
    static List<Window> cheapest(Day day, long now, int length, int count) {
        return pick(candidates(day, now, length, HORIZON), count, 0L);
    }

    /**
     * For the wash planner: the cheapest {@code count} windows anywhere in the prices we have
     * (published and forecast), each starting at least {@code minGap} after or before the others,
     * so the options are different nights or days rather than neighbouring hours.
     */
    static List<Window> options(Day day, long now, int length, int count, long minGap) {
        return pick(candidates(day, now, length, Long.MAX_VALUE / 4), count, minGap);
    }

    /** The start of the last hour we have a price for, or 0. */
    static long lastHour(Day day) {
        return day.hours.isEmpty() ? 0L : day.hours.get(day.hours.size() - 1).time;
    }

    private static List<Window> candidates(Day day, long now, int length, long horizon) {
        List<Window> all = new ArrayList<>();
        List<Price> h = day.hours;
        for (int i = 0; i + length <= h.size(); i++) {
            long start = h.get(i).time;
            if (start < now - 10 * 60000L || start > now + horizon) continue;
            double sum = 0;
            boolean forecast = false;
            boolean ok = true;
            for (int k = 0; k < length; k++) {
                Price p = h.get(i + k);
                if (p.time != start + k * HOUR || Double.isNaN(p.price)) {
                    ok = false;
                    break;
                }
                sum += p.price;
                forecast |= p.forecast;
            }
            if (!ok) continue;
            Window w = new Window();
            w.start = start;
            w.end = start + length * HOUR;
            w.average = sum / length;
            w.forecast = forecast;
            all.add(w);
        }
        return all;
    }

    private static List<Window> pick(List<Window> all, int count, long minGap) {
        Collections.sort(all, new Comparator<Window>() {
            @Override
            public int compare(Window a, Window b) {
                int c = Double.compare(a.average, b.average);
                return c != 0 ? c : Long.compare(a.start, b.start);
            }
        });
        List<Window> picked = new ArrayList<>();
        for (Window w : all) {
            boolean overlaps = false;
            for (Window q : picked) {
                if ((w.start < q.end && q.start < w.end) || Math.abs(w.start - q.start) < minGap) {
                    overlaps = true;
                    break;
                }
            }
            if (overlaps) continue;
            picked.add(w);
            if (picked.size() >= count) break;
        }
        return picked;
    }
}
