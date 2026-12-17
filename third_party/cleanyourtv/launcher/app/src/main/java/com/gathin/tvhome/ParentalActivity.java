package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Parental control settings: on/off, the shared parent PIN, the locked apps, the launcher-wide
 * switch and the allowed-time windows. Guarded by the PIN while it is on (see
 * {@link ParentalControl#guardSettings}), so it cannot be switched off without it.
 */
public final class ParentalActivity extends Activity {
    private LinearLayout rows;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ParentalControl.guardSettings(this);
        rows = KidsActivity.page(this, getString(R.string.mi5g_parental), getString(R.string.mi5g_parental_note));
        build();
    }

    void build() {
        rows.removeAllViews();
        boolean on = ParentalControl.on(this);
        int count = ParentalControl.locked(this).size();
        Rows.add(this, rows, R.drawable.ic_lock, getString(R.string.mi5g_parental),
                getString(on ? R.string.mi5g_on : R.string.mi5g_off), () -> {
                    if (on) { ParentalControl.setOn(this, false); setResult(RESULT_OK); build(); return; }
                    if (!KidsProfile.hasPin(this)) {
                        Toast.makeText(this, R.string.mi5g_kids_pin_first, Toast.LENGTH_LONG).show();
                        KidsActivity.askNewPin(this, this::build);
                        return;
                    }
                    if (count == 0 && !ParentalControl.lockLauncher(this))
                        Toast.makeText(this, R.string.mi5g_parental_none_locked, Toast.LENGTH_LONG).show();
                    ParentalControl.setOn(this, true);
                    setResult(RESULT_OK);
                    build();
                });
        Rows.add(this, rows, R.drawable.ic_keys,
                getString(KidsProfile.hasPin(this) ? R.string.mi5g_kids_pin_change : R.string.mi5g_kids_pin_set),
                null, () -> KidsActivity.askNewPin(this, this::build));
        Rows.add(this, rows, R.drawable.ic_apps, getString(R.string.mi5g_parental_apps),
                count == 0 ? getString(R.string.mi5g_kids_apps_none)
                        : getResources().getQuantityString(R.plurals.mi5g_kids_apps_count, count, count),
                this::pickApps);
        boolean lockAll = ParentalControl.lockLauncher(this);
        Rows.add(this, rows, R.drawable.ic_home_settings, getString(R.string.mi5g_parental_lock_launcher),
                getString(lockAll ? R.string.mi5g_on : R.string.mi5g_off), () -> {
                    ParentalControl.setLockLauncher(this, !lockAll);
                    build();
                });
        Rows.add(this, rows, R.drawable.ic_timer, getString(R.string.mi5g_parental_windows),
                ParentalControl.windows(this).isEmpty() ? getString(R.string.mi5g_kids_apps_none)
                        : String.valueOf(ParentalControl.windows(this).size()),
                this::pickWindows);
        rows.getChildAt(0).requestFocus();
    }

    /** Every TV app with ✓ when locked; OK switches it. */
    void pickApps() {
        LinearLayout[] r = new LinearLayout[1];
        android.app.Dialog d = TileMenu.panel(this, getString(R.string.mi5g_parental_apps), r);
        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        r[0].addView(sv, new LinearLayout.LayoutParams(-1, (int) (320 * getResources().getDisplayMetrics().density)));
        for (String[] app : Mi5gSettingsActivity.apps(this)) {
            final android.view.View[] row = new android.view.View[1];
            row[0] = Rows.add(this, list, 0, app[1], mark(app[0]), () -> {
                Set<String> now = ParentalControl.locked(this);
                if (!now.remove(app[0])) now.add(app[0]);
                ParentalControl.setLocked(this, now);
                Rows.setStatus(row[0], mark(app[0]));
            });
        }
        d.setOnDismissListener(x -> build());
        d.show();
        if (list.getChildCount() > 0) list.getChildAt(0).requestFocus();
    }

    private String mark(String pkg) { return ParentalControl.locked(this).contains(pkg) ? "✓" : "—"; }

    /** The allowed-time windows; OK on one removes it, the last row adds one. */
    void pickWindows() {
        LinearLayout[] r = new LinearLayout[1];
        android.app.Dialog d = TileMenu.panel(this, getString(R.string.mi5g_parental_windows), r);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        r[0].addView(list);
        List<ParentalControl.Window> windows = ParentalControl.windows(this);
        for (ParentalControl.Window w : windows) {
            Rows.add(this, list, R.drawable.ic_timer, describe(w), getString(R.string.mi5g_parental_window_remove), () -> {
                List<ParentalControl.Window> now = new ArrayList<>(ParentalControl.windows(this));
                now.remove(w);
                ParentalControl.setWindows(this, now);
                d.dismiss();
                build();
            });
        }
        Rows.add(this, list, R.drawable.ic_timer, getString(R.string.mi5g_parental_window_add), null, () -> {
            d.dismiss();
            askWindow();
        });
        d.setOnDismissListener(x -> build());
        d.show();
        if (list.getChildCount() > 0) list.getChildAt(0).requestFocus();
    }

    private String describe(ParentalControl.Window w) {
        StringBuilder days = new StringBuilder();
        if (w.days == 0x7F) days.append(getString(R.string.mi5g_parental_every_day));
        else for (int i = 0; i < 7; i++) if ((w.days & (1 << i)) != 0) {
            if (days.length() > 0) days.append(' ');
            days.append(getString(dayRes(i)));
        }
        return days + "  " + String.format(java.util.Locale.ROOT, "%02d:%02d–%02d:%02d",
                w.start / 60, w.start % 60, w.end / 60, w.end % 60);
    }

    private static int dayRes(int mondayFirst) {
        switch (mondayFirst) {
            case 0: return R.string.mi5g_day_mon;
            case 1: return R.string.mi5g_day_tue;
            case 2: return R.string.mi5g_day_wed;
            case 3: return R.string.mi5g_day_thu;
            case 4: return R.string.mi5g_day_fri;
            case 5: return R.string.mi5g_day_sat;
            default: return R.string.mi5g_day_sun;
        }
    }

    /** Days as digits 1-7 (Monday first, * for every day) and start/end as HH:MM, typed by remote. */
    private void askWindow() {
        if (ParentalControl.windows(this).size() >= ParentalControl.MAX_WINDOWS) {
            Toast.makeText(this, R.string.mi5g_parental_windows_full, Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        EditText days = field(getString(R.string.mi5g_parental_window_days_hint), "12345");
        EditText start = field("16:00", "16:00");
        EditText end = field("18:30", "18:30");
        box.addView(days);
        box.addView(start);
        box.addView(end);
        new AlertDialog.Builder(this).setTitle(R.string.mi5g_parental_window_add).setView(box)
                .setMessage(R.string.mi5g_parental_window_hint)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    ParentalControl.Window win = ParentalControl.parseWindow(
                            days.getText().toString().trim() + ":" + start.getText().toString().trim()
                                    + "-" + end.getText().toString().trim());
                    if (win == null) {
                        Toast.makeText(this, R.string.mi5g_parental_window_bad, Toast.LENGTH_LONG).show();
                        return;
                    }
                    List<ParentalControl.Window> now = new ArrayList<>(ParentalControl.windows(this));
                    if (!now.contains(win)) now.add(win);
                    ParentalControl.setWindows(this, now);
                    build();
                }).show();
        days.requestFocus();
    }

    private EditText field(String hint, String text) {
        EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_TEXT);
        in.setHint(hint);
        in.setText(text);
        in.setGravity(android.view.Gravity.CENTER);
        return in;
    }
}
