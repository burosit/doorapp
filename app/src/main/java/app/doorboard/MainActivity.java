package app.doorboard;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity implements BoardView.Listener, Weather.Listener, Power.Listener {
    private static final long TAP_AWAKE = 3 * 60000L;
    private static final int SCREEN_SLEEP = 0;
    private static final int SCREEN_ON = 1;
    private static final int SCREEN_DIM = 2;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private BoardView board;
    private Weather weather;
    private Power power;
    private Daily daily;
    private List<Schedule.Window> windows;
    private boolean resumed;
    private int screenState = -1;
    private long shownDay = -1;
    private long lastMinute = -1;

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent i) {
            showBattery(i);
        }
    };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!resumed) return;
            update();
            handler.postDelayed(this, 5000L);
        }
    };

    @SuppressWarnings("deprecation")
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        board = new BoardView(this, this, new Fonts(getAssets()));
        setContentView(board);
        weather = new Weather(this);
        power = new Power(this);
        daily = new Daily(this);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        windows = Schedule.load(this);
        Schedule.scheduleNextWake(this);
        screenState = -1;
        lastMinute = -1;
        hideSystemUi();
        board.setTheme(Theme.byId(Prefs.theme(this)));
        board.setLocation(Prefs.latValue(this), Prefs.lonValue(this));
        showBattery(registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
        update();
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, 5000L);

        if (!Prefs.get(this).getBoolean("setupShown", false)) {
            Prefs.get(this).edit().putBoolean("setupShown", true).apply();
            startActivity(new Intent(this, SettingsActivity.class));
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        handler.removeCallbacks(tick);
        try {
            unregisterReceiver(batteryReceiver);
        } catch (IllegalArgumentException ignored) {
            // Wasn't registered.
        }
    }

    /** Battery level and whether it's plugged in, from the system's battery broadcast. */
    private void showBattery(Intent i) {
        if (i == null) return;
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        boolean charging = plugged != 0 || status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
        int percent = level < 0 || scale <= 0 ? -1 : Math.round(level * 100f / scale);
        board.setBattery(percent, charging);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @SuppressWarnings("deprecation")
    private void hideSystemUi() {
        board.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private void update() {
        long now = System.currentTimeMillis();
        boolean awake = Schedule.isAwake(windows, now) || now < Prefs.awakeUntil(this);
        boolean dim = !awake && Prefs.dimOutside(this);
        applyScreen(awake ? SCREEN_ON : (dim ? SCREEN_DIM : SCREEN_SLEEP));
        board.setDimmed(dim);

        long day = Daily.dayNumber(now);
        if (day != shownDay) {
            shownDay = day;
            Daily.Song s = daily.song(day);
            board.setDaily(s, s == null ? null : Qr.encode(s.url));
        }

        // Only fetch while the board is actually showing weather.
        if (!dim) {
            weather.refreshIfDue(this);
            power.refreshIfDue(this);
        }

        long minute = now / 60000L;
        if (minute != lastMinute) {
            lastMinute = minute;
            pushWeather();
            pushPower();
        }
    }

    private void applyScreen(int state) {
        if (state == screenState) return;
        screenState = state;
        Window w = getWindow();
        WindowManager.LayoutParams lp = w.getAttributes();
        if (state == SCREEN_SLEEP) {
            // Let the tablet's own sleep timer switch the screen off.
            w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        } else {
            w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            lp.screenBrightness = state == SCREEN_DIM ? 0.02f : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        }
        w.setAttributes(lp);
    }

    @Override
    public void onWeatherChanged() {
        pushWeather();
    }

    private void pushWeather() {
        boolean ready = Prefs.weatherReady(this);
        String status;
        if (!ready) {
            status = "Weather is off until it's set up";
        } else if (weather.forecast == null && weather.nowcast == null) {
            status = weather.error != null ? "Can't get weather: " + weather.error : "Getting weather\u2026";
        } else {
            long ok = Prefs.get(this).getLong("lastOk", 0L);
            status = ok > 0 ? "Updated " + new SimpleDateFormat("HH:mm", Locale.ENGLISH).format(new Date(ok)) : "";
            if (weather.error != null) {
                status += (status.length() > 0 ? ", " : "") + "last try failed: " + weather.error;
            }
        }
        board.setWeather(weather.forecast, weather.nowcast, ready, status, Prefs.place(this));
        board.setRide(ready ? Ride.next(weather.forecast, System.currentTimeMillis(),
                Prefs.rideWork(this), Prefs.rideHome(this)) : null);
    }

    @Override
    public void onPowerChanged() {
        pushPower();
    }

    private void pushPower() {
        boolean on = Prefs.powerProduct(this).length() > 0;
        String status = null;
        if (power.error != null) {
            status = power.day == null ? "Can't get prices: " + power.error : null;
        }
        board.setPower(power.day, on, status);
    }

    @Override
    public void onSettingsTapped() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    @Override
    public void onBoardTapped() {
        Prefs.setAwakeUntil(this, System.currentTimeMillis() + TAP_AWAKE);
        update();
    }
}
