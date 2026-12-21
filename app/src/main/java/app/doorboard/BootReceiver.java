package app.doorboard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Sets the screen schedule up again after the tablet restarts or the app is updated. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Context c = context.getApplicationContext();
        String action = intent == null ? null : intent.getAction();
        boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(action)
                || "android.intent.action.QUICKBOOT_POWERON".equals(action);
        boolean updated = Intent.ACTION_MY_PACKAGE_REPLACED.equals(action);
        if (!boot && !updated) return;
        Schedule.scheduleNextWake(c);
        if (boot) WakeReceiver.startBoard(c);
    }
}
