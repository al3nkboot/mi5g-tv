package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Quick Panel: the everyday actions one mapped button press away, over whatever is playing.
 * Translucent and in its own task like ControlCenterActivity, so the app behind keeps running;
 * pressing the same button again closes it. Rows reuse the glass panel and {@link Rows}, so the
 * panel mirrors for Arabic and grows with the system font size instead of clipping.
 */
public final class QuickPanelActivity extends Activity {

    static void open(Context ctx) {
        try {
            ctx.startActivity(new Intent(ctx, QuickPanelActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException ignored) {
        }
    }

    private LinearLayout rows;
    private TextView title;
    private View muteRow;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        KidsProfile.guard(this);
        float dp = getResources().getDisplayMetrics().density;
        float fontScale = getResources().getConfiguration().fontScale;
        FrameLayout scrim = new FrameLayout(this);
        scrim.setBackgroundColor(0x66000000);
        scrim.setOnClickListener(v -> finish());
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundResource(R.drawable.glass_panel);
        panel.setPadding((int) (8 * dp), (int) (8 * dp), (int) (8 * dp), (int) (8 * dp));
        // Wider at large font sizes so Arabic labels wrap inside the panel, not off it.
        int width = (int) ((fontScale > 1.3f ? 460 : 340) * dp);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(width, -1, Rows.start());
        lp.setMargins((int) (24 * dp), (int) (24 * dp), (int) (24 * dp), (int) (24 * dp));
        title = new TextView(this);
        title.setText(R.string.mi5g_quick_panel);
        title.setTextColor(0xFFD4AF37);
        title.setTextSize(20f);
        title.setTypeface(getResources().getFont(R.font.cairo), Typeface.BOLD);
        title.setPadding((int) (12 * dp), (int) (4 * dp), (int) (12 * dp), (int) (8 * dp));
        title.setGravity(Rows.start());
        panel.addView(title);
        ScrollView scroll = new ScrollView(this);
        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        scrim.addView(panel, lp);
        setContentView(scrim);
        build();
    }

    /** The mapped button again closes the panel. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        finish();
    }

    private void build() {
        rows.removeAllViews();
        title.setText(R.string.mi5g_quick_panel);
        muteRow = Rows.add(this, rows, R.drawable.ic_speaker, getString(R.string.mi5g_action_mute), null, () -> {
            RemoteKeys.toggleMute(this);
            showMute();
        });
        showMute();
        Rows.add(this, rows, R.drawable.ic_power, getString(R.string.mi5g_action_sleep), null,
                () -> global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN));
        Rows.add(this, rows, R.drawable.ic_timer, getString(R.string.mi5g_action_screensaver), null, () -> {
            RemoteKeys.startScreensaver(this);
            finish();
        });
        Rows.add(this, rows, R.drawable.ic_apps, getString(R.string.mi5g_action_store), null, () -> {
            if (!RemoteKeys.openStore(this)) {
                Toast.makeText(this, R.string.not_available, Toast.LENGTH_SHORT).show();
            }
            finish();
        });
        Rows.add(this, rows, R.drawable.ic_input, getString(R.string.mi5g_action_inputs), null, this::showInputs);
        Rows.add(this, rows, R.drawable.ic_recent, getString(R.string.mi5g_action_recents), null,
                () -> global(AccessibilityService.GLOBAL_ACTION_RECENTS));
        Rows.add(this, rows, R.drawable.ic_settings, getString(R.string.mi5g_action_control_center), null, () -> {
            ControlCenterActivity.open(this);
            finish();
        });
        Rows.add(this, rows, R.drawable.ic_home_settings, getString(R.string.mi5g_action_settings), null, () -> {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (ActivityNotFoundException | SecurityException e) {
                Toast.makeText(this, R.string.not_available, Toast.LENGTH_SHORT).show();
            }
            finish();
        });
        rows.getChildAt(0).requestFocus();
    }

    private void showMute() {
        Rows.setStatus(muteRow, getString(RemoteKeys.isMuted(this) ? R.string.mi5g_on : R.string.mi5g_off));
    }

    /** A specific HDMI/input, by the names and hiding chosen for Home. */
    private void showInputs() {
        rows.removeAllViews();
        title.setText(R.string.mi5g_action_inputs);
        HomeLayout layout = HomeLayout.load(this);
        for (ArrangeServer.InputRow in : ArrangeServer.inputs(this)) {
            if (layout.hiddenInputs.contains(in.id)) continue;
            String name = layout.inputName(in.id);
            Rows.add(this, rows, in.hdmi ? R.drawable.ic_input : R.drawable.ic_av,
                    name.isEmpty() ? in.label : name, null, () -> {
                        if (!InputLauncher.open(this, in.id)) {
                            Toast.makeText(this, R.string.not_available, Toast.LENGTH_SHORT).show();
                        }
                        finish();
                    });
        }
        if (rows.getChildCount() == 0) {
            Rows.add(this, rows, R.drawable.ic_info, getString(R.string.mi5g_cc_no_inputs), null, () -> { });
        }
        rows.getChildAt(0).requestFocus();
    }

    private void global(int action) {
        if (!ControlCenterActivity.global(this, action)) {
            Toast.makeText(this, R.string.mi5g_cc_needs_service, Toast.LENGTH_LONG).show();
        }
        finish();
    }

    @Override
    public void onBackPressed() {
        // Back from the inputs list returns to the panel, not out of it.
        if (title != null && !getString(R.string.mi5g_quick_panel).contentEquals(title.getText())) build();
        else super.onBackPressed();
    }
}
