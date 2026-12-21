package app.doorboard;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SettingsActivity extends Activity {
    private static final String[] DAY_LETTERS = {"M", "T", "W", "T", "F", "S", "S"};
    private static final int ACCENT = 0xFFF2A66B;
    private static final int CHIP_ON_TEXT = 0xFF1E2030;
    private static final int CHIP_OFF = 0xFF3A3E55;
    private static final int TEXT = 0xFFF4EEE6;

    private EditText email;
    private EditText place;
    private EditText lat;
    private EditText lon;
    private CheckBox terms;
    private RadioGroup outside;
    private RadioButton offButton;
    private RadioButton dimButton;
    private LinearLayout windowsBox;
    private RadioGroup looks;
    private final List<RadioButton> lookButtons = new ArrayList<>();
    private Button updateButton;
    private TextView updateStatus;
    private int availableVersion;
    private File downloaded;
    private final List<Schedule.Window> windows = new ArrayList<>();
    private RadioGroup plans;
    private final List<RadioButton> planButtons = new ArrayList<>();
    private int rideWork;
    private int rideHome;
    private Button rideWorkButton;
    private Button rideHomeButton;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(28), dp(8), dp(28), dp(28));
        scroll.addView(col, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Look
        col.addView(heading("Look"));
        looks = new RadioGroup(this);
        looks.setOrientation(RadioGroup.VERTICAL);
        for (Theme t : Theme.ALL) {
            RadioButton b = new RadioButton(this);
            b.setId(View.generateViewId());
            b.setText(t.name + "  \u00B7  " + t.note);
            b.setTag(t.id);
            b.setPadding(b.getPaddingLeft(), dp(6), 0, dp(6));
            looks.addView(b);
            lookButtons.add(b);
        }
        col.addView(looks);

        // Screen schedule
        col.addView(heading("Screen schedule"));
        col.addView(body("The screen stays on during these times. Outside them it goes dark, or dims to a clock. "
                + "Tap the board any time to keep it on for 3 minutes. Set the same start and end time to keep it on all day."));
        windowsBox = new LinearLayout(this);
        windowsBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(windowsBox);
        Button add = new Button(this);
        add.setText("Add a time");
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                windows.add(new Schedule.Window(127, 7 * 60, 9 * 60));
                renderWindows();
            }
        });
        col.addView(add, wrap());

        outside = new RadioGroup(this);
        outside.setOrientation(RadioGroup.VERTICAL);
        offButton = new RadioButton(this);
        offButton.setId(View.generateViewId());
        offButton.setText("Outside these times, let the screen go dark");
        dimButton = new RadioButton(this);
        dimButton.setId(View.generateViewId());
        dimButton.setText("Outside these times, dim to a clock (screen stays on)");
        outside.addView(offButton);
        outside.addView(dimButton);
        col.addView(outside);

        Button test = new Button(this);
        test.setText("Test: switch the screen on in 1 minute");
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                save();
                Schedule.scheduleTestWake(SettingsActivity.this, System.currentTimeMillis() + 60000L);
                Toast.makeText(SettingsActivity.this,
                        "Now press the power button. The screen should come back on in about a minute.",
                        Toast.LENGTH_LONG).show();
            }
        });
        col.addView(test, wrap());
        col.addView(body("For the screen to switch itself on, set the tablet's Settings > Security > Screen lock to None. "
                + "So it goes dark soon after a time ends, set Settings > Display > Sleep to 1 minute."));

        // Weather
        col.addView(heading("Weather"));
        TextView termsInfo = body("The forecast comes free from MET Norway, but a person has to read and accept their terms "
                + "before the app may use it: https://docs.api.met.no/doc/TermsOfService");
        Linkify.addLinks(termsInfo, Linkify.WEB_URLS);
        termsInfo.setMovementMethod(LinkMovementMethod.getInstance());
        col.addView(termsInfo);
        terms = new CheckBox(this);
        terms.setText("I have read and accept MET Norway's terms of service");
        col.addView(terms);
        email = field(col, "Your email. It's sent with every request so MET can contact you, and nowhere else.",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        place = field(col, "Place name shown on the board", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        int number = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED;
        lat = field(col, "Latitude", number);
        lon = field(col, "Longitude", number);

        // Ride
        col.addView(heading("Ride to Nordhavn"));
        col.addView(body("The board shows the wind for your bike ride from Emdrup station to Nordhavn station "
                + "and back, on weekdays, for the hour after each time below."));
        LinearLayout rideRow = new LinearLayout(this);
        rideRow.setOrientation(LinearLayout.HORIZONTAL);
        rideRow.setGravity(Gravity.CENTER_VERTICAL);
        rideRow.addView(inline("Leave for work"));
        rideWorkButton = new Button(this);
        rideWorkButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickRide(true);
            }
        });
        rideRow.addView(rideWorkButton, wrap());
        rideRow.addView(inline("    Leave work"));
        rideHomeButton = new Button(this);
        rideHomeButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickRide(false);
            }
        });
        rideRow.addView(rideHomeButton, wrap());
        col.addView(rideRow);

        // Power
        col.addView(heading("Power prices"));
        col.addView(body("The cheapest times for a 4-hour and a 1-hour wash in the next 24 hours, with grid "
                + "tariffs, taxes and VAT included. Prices come from Str\u00F8mligning (stromligning.dk), which "
                + "gets the location below to find your grid company. After the published prices, it uses "
                + "Str\u00F8mligning's forecast, marked \"est.\" on the board. Your plan only changes the price "
                + "shown, not which hours are cheapest."));
        plans = new RadioGroup(this);
        plans.setOrientation(RadioGroup.VERTICAL);
        for (String[] plan : Power.PRODUCTS) {
            RadioButton b = new RadioButton(this);
            b.setId(View.generateViewId());
            b.setText(plan[1]);
            b.setTag(plan[0]);
            b.setPadding(b.getPaddingLeft(), dp(4), 0, dp(4));
            plans.addView(b);
            planButtons.add(b);
        }
        col.addView(plans);

        // Updates
        col.addView(heading("Updates"));
        col.addView(body("You have version " + versionName() + ". New versions are downloaded from the public "
                + "doorapp page on GitHub and installed with Android's own install screen."));
        updateButton = new Button(this);
        updateButton.setText("Check for updates");
        updateButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onUpdateButton();
            }
        });
        col.addView(updateButton, wrap());
        updateStatus = body("");
        col.addView(updateStatus);

        // About
        col.addView(heading("About"));
        TextView about = body("Weather data from MET Norway (api.met.no), licensed under CC BY 4.0: "
                + "https://creativecommons.org/licenses/by/4.0/ . The data is shown as graphs and rounded, "
                + "and is otherwise unchanged. Doorboard is not made by or linked to MET Norway, NRK or Yr. "
                + "Electricity prices from Str\u00F8mligning (https://stromligning.dk), under CC BY-NC 4.0, "
                + "for personal use. "
                + "Fonts: Manrope, DM Sans, Fraunces, Figtree and Plus Jakarta Sans, under the SIL Open Font License. "
                + "QR codes made with ZXing, under the Apache License 2.0.");
        Linkify.addLinks(about, Linkify.WEB_URLS);
        about.setMovementMethod(LinkMovementMethod.getInstance());
        col.addView(about);
        col.addView(body("Version " + versionName()));

        Button done = new Button(this);
        done.setText("Done");
        done.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        col.addView(done, wrap());

        setContentView(scroll);
        load();
    }

    @Override
    protected void onPause() {
        super.onPause();
        save();
    }

    private void load() {
        terms.setChecked(Prefs.termsAccepted(this));
        email.setText(Prefs.email(this));
        place.setText(Prefs.place(this));
        lat.setText(Prefs.lat(this));
        lon.setText(Prefs.lon(this));
        outside.check(Prefs.dimOutside(this) ? dimButton.getId() : offButton.getId());
        String theme = Theme.byId(Prefs.theme(this)).id;
        for (RadioButton b : lookButtons) {
            if (theme.equals(b.getTag())) looks.check(b.getId());
        }
        windows.clear();
        windows.addAll(Schedule.load(this));
        renderWindows();
        String plan = Prefs.powerProduct(this);
        for (RadioButton b : planButtons) {
            if (plan.equals(b.getTag())) plans.check(b.getId());
        }
        rideWork = Prefs.rideWork(this);
        rideHome = Prefs.rideHome(this);
        showRideTimes();
    }

    private void save() {
        SharedPreferences.Editor e = Prefs.get(this).edit();
        e.putBoolean("terms", terms.isChecked());
        e.putString("email", email.getText().toString().trim());
        String name = place.getText().toString().trim();
        e.putString("place", name.length() == 0 ? Prefs.DEFAULT_PLACE : name);
        String la = coord(lat.getText().toString(), 90.0);
        String lo = coord(lon.getText().toString(), 180.0);
        if (la != null && lo != null) {
            e.putString("lat", la);
            e.putString("lon", lo);
        } else {
            Toast.makeText(this, "Location not saved: check the latitude and longitude", Toast.LENGTH_LONG).show();
        }
        e.putBoolean("dimOutside", dimButton.isChecked());
        for (RadioButton b : lookButtons) {
            if (b.isChecked()) e.putString("theme", (String) b.getTag());
        }
        e.putString("windows", Schedule.format(windows));
        for (RadioButton b : planButtons) {
            if (b.isChecked()) e.putString("powerProduct", (String) b.getTag());
        }
        e.putInt("rideWork", rideWork);
        e.putInt("rideHome", rideHome);
        e.apply();
        Schedule.scheduleNextWake(this);
    }

    /** MET wants at most four decimals, so cut the rest off. */
    private static String coord(String s, double limit) {
        try {
            double v = Double.parseDouble(s.trim().replace(',', '.'));
            if (Double.isNaN(v) || Math.abs(v) > limit) return null;
            double cut = (v < 0 ? Math.ceil(v * 10000.0) : Math.floor(v * 10000.0)) / 10000.0;
            return String.format(Locale.US, "%.4f", cut);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private void renderWindows() {
        windowsBox.removeAllViews();
        if (windows.isEmpty()) {
            windowsBox.addView(body("No times set, so the screen only comes on when you wake it."));
        }
        for (int i = 0; i < windows.size(); i++) {
            final Schedule.Window w = windows.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(6), 0, dp(6));
            for (int d = 0; d < 7; d++) {
                final int bit = 1 << d;
                boolean on = (w.days & bit) != 0;
                TextView chip = new TextView(this);
                chip.setText(DAY_LETTERS[d]);
                chip.setGravity(Gravity.CENTER);
                chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                chip.setTypeface(Typeface.DEFAULT_BOLD);
                chip.setTextColor(on ? CHIP_ON_TEXT : TEXT);
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.OVAL);
                bg.setColor(on ? ACCENT : CHIP_OFF);
                chip.setBackground(bg);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        w.days ^= bit;
                        renderWindows();
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(40));
                lp.rightMargin = dp(6);
                row.addView(chip, lp);
            }
            row.addView(timeButton(w, true), wrap());
            TextView to = new TextView(this);
            to.setText("to");
            to.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            to.setPadding(dp(8), 0, dp(8), 0);
            row.addView(to);
            row.addView(timeButton(w, false), wrap());
            Button remove = new Button(this);
            remove.setText("Remove");
            remove.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    windows.remove(w);
                    renderWindows();
                }
            });
            LinearLayout.LayoutParams rp = wrap();
            rp.leftMargin = dp(16);
            row.addView(remove, rp);
            windowsBox.addView(row);
        }
    }

    // ---- Updates ----

    private void onUpdateButton() {
        if (downloaded != null) {
            install();
            return;
        }
        if (availableVersion > Updater.installedVersion(this)) {
            download();
            return;
        }
        updateButton.setEnabled(false);
        updateStatus.setText("Checking\u2026");
        Updater.check(this, new Updater.CheckCallback() {
            @Override
            public void onChecked(int versionCode, String versionName, String error) {
                updateButton.setEnabled(true);
                if (error != null) {
                    updateStatus.setText("Couldn't check: " + error);
                    return;
                }
                if (versionCode > Updater.installedVersion(SettingsActivity.this)) {
                    availableVersion = versionCode;
                    updateButton.setText("Download version " + versionName);
                    updateStatus.setText("Version " + versionName + " is available.");
                } else {
                    updateStatus.setText("You have the newest version.");
                }
            }
        });
    }

    private void download() {
        updateButton.setEnabled(false);
        updateStatus.setText("Downloading\u2026");
        Updater.download(this, availableVersion, new Updater.DownloadCallback() {
            @Override
            public void onProgress(int percent) {
                updateStatus.setText("Downloading\u2026 " + percent + "%");
            }

            @Override
            public void onDone(File apk, String error) {
                updateButton.setEnabled(true);
                if (error != null) {
                    updateStatus.setText("Download failed: " + error);
                    return;
                }
                downloaded = apk;
                updateButton.setText("Install");
                install();
            }
        });
    }

    private void install() {
        save();
        if (!Updater.installAllowed(this)) {
            updateStatus.setText("Android needs permission first. Switch on \"Unknown sources\" on the next screen, "
                    + "come back and tap Install. You can switch it off again afterwards.");
            try {
                startActivity(Updater.installSettings(this));
            } catch (ActivityNotFoundException ignored) {
                // The text above still explains it.
            }
            return;
        }
        updateStatus.setText("Tap Install on Android's screen. Your settings are kept.");
        try {
            startActivity(Updater.installIntent(this, downloaded));
        } catch (ActivityNotFoundException e) {
            updateStatus.setText("Couldn't open the install screen.");
        }
    }

    private void showRideTimes() {
        rideWorkButton.setText(String.format(Locale.US, "%02d:%02d", rideWork / 60, rideWork % 60));
        rideHomeButton.setText(String.format(Locale.US, "%02d:%02d", rideHome / 60, rideHome % 60));
    }

    private void pickRide(final boolean toWork) {
        int m = toWork ? rideWork : rideHome;
        new TimePickerDialog(this, new TimePickerDialog.OnTimeSetListener() {
            @Override
            public void onTimeSet(android.widget.TimePicker picker, int hour, int minute) {
                if (toWork) rideWork = hour * 60 + minute;
                else rideHome = hour * 60 + minute;
                showRideTimes();
            }
        }, m / 60, m % 60, true).show();
    }

    private TextView inline(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        t.setTextColor(TEXT);
        t.setPadding(0, 0, dp(8), 0);
        return t;
    }

    private Button timeButton(final Schedule.Window w, final boolean isStart) {
        final int minutes = isStart ? w.start : w.end;
        Button b = new Button(this);
        b.setText(String.format(Locale.US, "%02d:%02d", minutes / 60, minutes % 60));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new TimePickerDialog(SettingsActivity.this, new TimePickerDialog.OnTimeSetListener() {
                    @Override
                    public void onTimeSet(android.widget.TimePicker picker, int hour, int minute) {
                        if (isStart) w.start = hour * 60 + minute;
                        else w.end = hour * 60 + minute;
                        renderWindows();
                    }
                }, minutes / 60, minutes % 60, true).show();
            }
        });
        return b;
    }

    private EditText field(LinearLayout col, String labelText, int type) {
        TextView label = body(labelText);
        label.setPadding(0, dp(10), 0, 0);
        col.addView(label);
        EditText e = new EditText(this);
        e.setInputType(type);
        e.setSingleLine(true);
        col.addView(e, new LinearLayout.LayoutParams(dp(420), ViewGroup.LayoutParams.WRAP_CONTENT));
        return e;
    }

    private TextView heading(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(ACCENT);
        t.setPadding(0, dp(20), 0, dp(6));
        return t;
    }

    private TextView body(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setTextColor(0xFFCFD2D6);
        t.setLineSpacing(0f, 1.15f);
        t.setPadding(0, dp(2), 0, dp(6));
        return t;
    }

    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }
}
