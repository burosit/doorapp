package app.doorboard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

/** Switches the screen on at the start of a scheduled time. Only the app's own alarms reach it. */
public class WakeReceiver extends BroadcastReceiver {
    static final String ACTION_WAKE = "app.doorboard.WAKE";
    static final String ACTION_TEST = "app.doorboard.TEST_WAKE";

    @Override
    public void onReceive(Context context, Intent intent) {
        Context c = context.getApplicationContext();
        String action = intent == null ? null : intent.getAction();
        boolean test = ACTION_TEST.equals(action);
        if (!test && !ACTION_WAKE.equals(action)) return;
        Schedule.scheduleNextWake(c);
        if (test) Prefs.setAwakeUntil(c, System.currentTimeMillis() + 2 * 60000L);
        turnScreenOn(c);
        startBoard(c);
    }

    static void startBoard(Context c) {
        Intent start = new Intent(c, MainActivity.class);
        start.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try {
            c.startActivity(start);
        } catch (RuntimeException ignored) {
            // Newer Android versions may block this. The screen is still switched on.
        }
    }

    @SuppressWarnings("deprecation")
    private static void turnScreenOn(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        if (pm == null) return;
        PowerManager.WakeLock lock = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP | PowerManager.ON_AFTER_RELEASE,
                "doorboard:wake");
        lock.acquire(15000L);
    }
}
