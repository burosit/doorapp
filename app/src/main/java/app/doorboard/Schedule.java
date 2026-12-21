package app.doorboard;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** The times when the screen should be on, and the alarms that switch it on. */
final class Schedule {

    static final class Window {
        /** Bit 0 = Monday ... bit 6 = Sunday. */
        int days;
        /** Minutes after midnight. If end is before start, the time runs past midnight. Equal means all day. */
        int start;
        int end;

        Window(int days, int start, int end) {
            this.days = days;
            this.start = start;
            this.end = end;
        }
    }

    private Schedule() {}

    static List<Window> load(Context c) {
        return parse(Prefs.get(c).getString("windows", Prefs.DEFAULT_WINDOWS));
    }

    static List<Window> parse(String s) {
        List<Window> out = new ArrayList<>();
        if (s == null) return out;
        for (String part : s.split(";")) {
            String[] f = part.trim().split(",");
            if (f.length != 3) continue;
            try {
                out.add(new Window(Integer.parseInt(f[0].trim()), Integer.parseInt(f[1].trim()), Integer.parseInt(f[2].trim())));
            } catch (NumberFormatException ignored) {
                // Skip broken entries.
            }
        }
        return out;
    }

    static String format(List<Window> list) {
        StringBuilder sb = new StringBuilder();
        for (Window w : list) {
            if (sb.length() > 0) sb.append(';');
            sb.append(w.days).append(',').append(w.start).append(',').append(w.end);
        }
        return sb.toString();
    }

    /** Monday = 0 ... Sunday = 6. */
    static int dayIndex(Calendar cal) {
        return (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7;
    }

    static boolean isAwake(List<Window> list, long time) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(time);
        return isAwake(list, cal);
    }

    private static boolean isAwake(List<Window> list, Calendar cal) {
        if (list == null) return false;
        int day = dayIndex(cal);
        int prev = (day + 6) % 7;
        int m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
        for (Window w : list) {
            boolean today = (w.days & (1 << day)) != 0;
            boolean yesterday = (w.days & (1 << prev)) != 0;
            if (w.start == w.end) {
                if (today) return true;
            } else if (w.start < w.end) {
                if (today && m >= w.start && m < w.end) return true;
            } else {
                if ((today && m >= w.start) || (yesterday && m < w.end)) return true;
            }
        }
        return false;
    }

    /** The next moment the screen should switch on, or -1 if there is none in the coming week. */
    static long nextStart(List<Window> list, long now) {
        Calendar cal = Calendar.getInstance();
        long t = (now / 60000L + 1) * 60000L;
        cal.setTimeInMillis(t - 60000L);
        boolean before = isAwake(list, cal);
        for (int i = 0; i < 8 * 24 * 60; i++) {
            cal.setTimeInMillis(t);
            boolean on = isAwake(list, cal);
            if (on && !before) return t;
            before = on;
            t += 60000L;
        }
        return -1L;
    }

    static void scheduleNextWake(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = wakeIntent(c, false);
        am.cancel(pi);
        long next = nextStart(load(c), System.currentTimeMillis());
        if (next > 0) setAlarm(am, next, pi);
    }

    static void scheduleTestWake(Context c, long at) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        setAlarm(am, at, wakeIntent(c, true));
    }

    private static PendingIntent wakeIntent(Context c, boolean test) {
        Intent i = new Intent(c, WakeReceiver.class);
        i.setAction(test ? WakeReceiver.ACTION_TEST : WakeReceiver.ACTION_WAKE);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c, test ? 2 : 1, i, flags);
    }

    private static void setAlarm(AlarmManager am, long at, PendingIntent pi) {
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } else if (Build.VERSION.SDK_INT >= 23) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } else {
            am.setExact(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }
}
