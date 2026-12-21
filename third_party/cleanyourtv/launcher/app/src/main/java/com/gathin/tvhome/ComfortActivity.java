package com.gathin.tvhome;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Mi5G 3.0 display &amp; comfort panel (Grok task 3), opened from the Control Center and the
 * quick-settings panel: display mode + AFR for the launcher windows, the night dim/warm
 * layer, and a Bluetooth headphone panel (paired/found devices, connect/disconnect, pairing).
 * Same glass side panel as ControlCenterActivity. Every unsupported path — one fixed display
 * mode, no overlay grant, no Bluetooth, a refused permission — shows its reason in the list
 * instead of hiding the option or crashing.
 */
public final class ComfortActivity extends Activity {
    static final String EXTRA_SECTION = "section";
    static final String SECTION_BLUETOOTH = "bluetooth";
    private static final int REQ_BT = 42;

    private LinearLayout rows;
    private BluetoothAdapter adapter;
    private BluetoothProfile a2dp, headset;
    private boolean scanning, btDenied;
    private final Map<String, BluetoothDevice> found = new LinkedHashMap<>();

    private final BroadcastReceiver btReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (BluetoothDevice.ACTION_FOUND.equals(a)) {
                BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (d != null) {
                    try {
                        if (d.getBondState() != BluetoothDevice.BOND_BONDED)
                            found.put(d.getAddress(), d);
                    } catch (SecurityException ignored) { found.put(d.getAddress(), d); }
                }
            } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(a)) {
                scanning = false;
            }
            render();
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        KidsProfile.guard(this);
        DisplayComfort.applyToWindow(this);
        float dp = getResources().getDisplayMetrics().density;
        FrameLayout scrim = new FrameLayout(this);
        scrim.setBackgroundColor(0x66000000);
        scrim.setOnClickListener(v -> finish());
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundResource(R.drawable.glass_panel);
        panel.setPadding((int) (8 * dp), (int) (8 * dp), (int) (8 * dp), (int) (8 * dp));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (380 * dp), -1, Rows.start());
        lp.setMargins((int) (24 * dp), (int) (24 * dp), (int) (24 * dp), (int) (24 * dp));
        TextView title = new TextView(this);
        title.setText(R.string.mi5g_comfort);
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

        BluetoothManager bm = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
        adapter = bm == null ? null : bm.getAdapter();
        IntentFilter f = new IntentFilter();
        f.addAction(BluetoothDevice.ACTION_FOUND);
        f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        registerReceiver(btReceiver, f);
        openProfiles();
        render();
        if (SECTION_BLUETOOTH.equals(getIntent().getStringExtra(EXTRA_SECTION))) focusSection("bt-head");
    }

    @Override
    protected void onResume() {
        super.onResume();
        DisplayComfort.syncNight(this);   // the overlay grant may have just been given
        render();
    }

    @Override
    protected void onDestroy() {
        try { unregisterReceiver(btReceiver); } catch (RuntimeException ignored) {}
        if (adapter != null) {
            try { if (scanning) adapter.cancelDiscovery(); }
            catch (SecurityException ignored) { }   // BLUETOOTH_SCAN revoked mid-scan: nothing to stop
            catch (RuntimeException ignored) { }
            if (a2dp != null) adapter.closeProfileProxy(BluetoothProfile.A2DP, a2dp);
            if (headset != null) adapter.closeProfileProxy(BluetoothProfile.HEADSET, headset);
        }
        super.onDestroy();
    }

    // ---- list building ----

    private void render() {
        if (rows == null) return;
        Object focusTag = null;
        View focused = getCurrentFocus();
        if (focused != null && focused.getParent() == rows) focusTag = focused.getTag();
        rows.removeAllViews();
        displaySection();
        nightSection();
        bluetoothSection();
        if (focusTag == null || !focusTag(String.valueOf(focusTag))) {
            for (int i = 0; i < rows.getChildCount(); i++)
                if (rows.getChildAt(i).isFocusable()) { rows.getChildAt(i).requestFocus(); break; }
        }
    }

    /** Focuses the first focusable row under a section header (headers take no focus). */
    private void focusSection(String headerTag) {
        boolean under = false;
        for (int i = 0; i < rows.getChildCount(); i++) {
            View v = rows.getChildAt(i);
            if (headerTag.equals(v.getTag())) under = true;
            else if (under && v.isFocusable()) { v.requestFocus(); return; }
        }
    }

    private boolean focusTag(String tag) {
        for (int i = 0; i < rows.getChildCount(); i++)
            if (tag.equals(rows.getChildAt(i).getTag())) { rows.getChildAt(i).requestFocus(); return true; }
        return false;
    }

    private void header(String tag, int text) {
        TextView h = new TextView(this);
        h.setTag(tag);
        h.setText(text);
        h.setTextColor(0xFFD4AF37);
        h.setTextSize(15f);
        h.setTypeface(getResources().getFont(R.font.cairo), Typeface.BOLD);
        float dp = getResources().getDisplayMetrics().density;
        h.setPadding((int) (12 * dp), (int) (14 * dp), (int) (12 * dp), (int) (4 * dp));
        h.setGravity(Rows.start());
        h.setFocusable(false);
        rows.addView(h);
    }

    private View row(String tag, int icon, CharSequence title, CharSequence status, Runnable action) {
        View r = Rows.add(this, rows, icon, title, status, action);
        r.setTag(tag);
        return r;
    }

    private void toast(int text) { Toast.makeText(this, text, Toast.LENGTH_LONG).show(); }

    private void start(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException e) {
            toast(R.string.not_available);
        }
    }

    // ---- display modes + AFR ----

    private void displaySection() {
        header("display-head", R.string.mi5g_display);
        List<ComfortLogic.Mode> modes = DisplayComfort.modes(this);
        ComfortLogic.Mode cur = DisplayComfort.current(this);
        ComfortLogic.Support support = ComfortLogic.displaySupport(modes.size());
        String now = cur == null ? getString(R.string.mi5g_display_unknown) : DisplayComfort.label(cur);
        row("display-now", R.drawable.ic_picture, getString(R.string.mi5g_display_now, now),
                support == ComfortLogic.Support.OK ? getString(R.string.mi5g_display_scope)
                        : getString(support == ComfortLogic.Support.SINGLE_MODE
                                ? R.string.mi5g_display_single : R.string.mi5g_display_none),
                () -> start(PictureSettings.target(this)));
        boolean afr = DisplayComfort.afr(this);
        ComfortLogic.Mode pick = (afr && cur != null)
                ? ComfortLogic.afrPick(modes, cur.width, cur.height) : null;
        row("afr", R.drawable.ic_speed, getString(R.string.mi5g_afr),
                support != ComfortLogic.Support.OK
                        ? getString(R.string.mi5g_afr_unsupported)
                        : afr ? getString(R.string.mi5g_afr_on,
                                pick == null ? now : DisplayComfort.label(pick))
                              : getString(R.string.mi5g_off),
                () -> {
                    if (support != ComfortLogic.Support.OK) { toast(R.string.mi5g_afr_unsupported); return; }
                    DisplayComfort.setAfr(this, !afr);
                    DisplayComfort.applyToWindow(this);
                    render();
                });
        int selected = DisplayComfort.selectedModeId(this);
        for (ComfortLogic.Mode m : modes) {
            boolean isCur = cur != null && m.id == cur.id;
            boolean isSel = !afr && m.id == selected;
            row("mode:" + m.id, R.drawable.ic_picture, DisplayComfort.label(m),
                    isSel ? getString(R.string.mi5g_mode_selected)
                            : isCur ? getString(R.string.mi5g_mode_current) : null,
                    () -> {
                        if (support != ComfortLogic.Support.OK) { toast(R.string.mi5g_display_single); return; }
                        DisplayComfort.setAfr(this, false);
                        DisplayComfort.setSelectedModeId(this, m.id);
                        if (DisplayComfort.applyToWindow(this) == null) toast(R.string.mi5g_mode_refused);
                        render();
                    });
        }
        if (support == ComfortLogic.Support.OK && selected != 0)
            row("mode:0", R.drawable.ic_picture, getString(R.string.mi5g_mode_default), null,
                    () -> {
                        DisplayComfort.setAfr(this, false);
                        DisplayComfort.setSelectedModeId(this, 0);
                        render();
                    });
        row("picture", R.drawable.ic_picture, getString(R.string.quick_picture),
                getString(R.string.mi5g_picture_hint), () -> start(PictureSettings.target(this)));
    }

    // ---- night layer ----

    private void nightSection() {
        header("night-head", R.string.mi5g_night);
        boolean on = DisplayComfort.nightOn(this);
        boolean can = DisplayComfort.canOverlay(this);
        row("night", R.drawable.ic_clock, getString(R.string.mi5g_night),
                !can ? getString(R.string.mi5g_night_needs_grant)
                        : on ? getString(R.string.mi5g_on) : getString(R.string.mi5g_off),
                () -> {
                    if (!can) { grantOverlay(); return; }
                    DisplayComfort.setNight(this, !on,
                            DisplayComfort.nightDim(this), DisplayComfort.nightWarmth(this));
                    DisplayComfort.syncNight(this);
                    render();
                });
        if (!can)
            row("night-grant", R.drawable.ic_info, getString(R.string.mi5g_night_grant),
                    getString(R.string.mi5g_night_grant_hint), this::grantOverlay);
        int dim = DisplayComfort.nightDim(this), warmth = DisplayComfort.nightWarmth(this);
        row("night-dim", R.drawable.ic_picture, getString(R.string.mi5g_night_dim),
                dim + "%", () -> {
                    DisplayComfort.setNight(this, on,
                            ComfortLogic.nextStep(dim, DisplayComfort.DIM_STEPS), warmth);
                    DisplayComfort.syncNight(this);
                    render();
                });
        row("night-warmth", R.drawable.ic_picture, getString(R.string.mi5g_night_warmth),
                warmth + "%", () -> {
                    DisplayComfort.setNight(this, on, dim,
                            ComfortLogic.nextStep(warmth, DisplayComfort.WARMTH_STEPS));
                    DisplayComfort.syncNight(this);
                    render();
                });
    }

    private void grantOverlay() {
        try {
            startActivity(DisplayComfort.overlayGrantIntent(this));
        } catch (ActivityNotFoundException | SecurityException e) {
            toast(R.string.mi5g_night_grant_unavailable);
        }
    }

    // ---- Bluetooth headphones ----

    private boolean btPermitted() {
        return Build.VERSION.SDK_INT < 31
                || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                        == PackageManager.PERMISSION_GRANTED;
    }

    private void bluetoothSection() {
        header("bt-head", R.string.mi5g_cc_bluetooth);
        if (adapter == null) {
            row("bt-none", R.drawable.ic_bluetooth, getString(R.string.mi5g_bt_none),
                    getString(R.string.mi5g_bt_none_hint), () -> toast(R.string.mi5g_bt_none));
        } else if (!btPermitted()) {
            row("bt-perm", R.drawable.ic_bluetooth, getString(R.string.mi5g_bt_permission),
                    getString(btDenied ? R.string.mi5g_bt_permission_denied
                            : R.string.mi5g_bt_permission_hint),
                    () -> requestPermissions(new String[]{
                            Manifest.permission.BLUETOOTH_CONNECT,
                            Manifest.permission.BLUETOOTH_SCAN}, REQ_BT));
        } else if (!adapter.isEnabled()) {
            row("bt-off", R.drawable.ic_bluetooth, getString(R.string.mi5g_bt_off),
                    getString(R.string.mi5g_bt_off_hint), () -> {
                        try {
                            startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
                        } catch (ActivityNotFoundException | SecurityException e) {
                            start(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
                        }
                    });
        } else {
            List<BluetoothDevice> devices = new ArrayList<>();
            try {
                devices.addAll(adapter.getBondedDevices());
            } catch (SecurityException ignored) { /* permission row above covers it */ }
            for (BluetoothDevice d : found.values())
                if (!devices.contains(d)) devices.add(d);
            devices.sort((a, b) -> {
                int r = ComfortLogic.btRank(stateOf(a)) - ComfortLogic.btRank(stateOf(b));
                return r != 0 ? r : nameOf(a).compareToIgnoreCase(nameOf(b));
            });
            if (devices.isEmpty())
                row("bt-empty", R.drawable.ic_bluetooth, getString(R.string.mi5g_bt_empty),
                        getString(R.string.mi5g_bt_empty_hint), () -> {});
            for (BluetoothDevice d : devices) deviceRow(d);
            row("bt-scan", R.drawable.ic_bluetooth,
                    getString(scanning ? R.string.mi5g_bt_scanning : R.string.mi5g_bt_scan),
                    getString(R.string.mi5g_bt_scan_hint), this::toggleScan);
        }
        row("bt-settings", R.drawable.ic_settings, getString(R.string.mi5g_bt_settings),
                null, () -> start(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
    }

    private void deviceRow(BluetoothDevice d) {
        ComfortLogic.BtState state = stateOf(d);
        int status;
        switch (state) {
            case CONNECTED: status = R.string.mi5g_bt_connected; break;
            case CONNECTING: status = R.string.mi5g_bt_connecting; break;
            case BONDED: status = R.string.mi5g_bt_paired; break;
            case PAIRING: status = R.string.mi5g_bt_pairing; break;
            case FOUND: status = R.string.mi5g_bt_found; break;
            default: status = R.string.mi5g_bt_unknown; break;
        }
        View r = row("bt:" + d.getAddress(), R.drawable.ic_speaker, nameOf(d),
                getString(status), () -> pressDevice(d, state));
        r.setOnLongClickListener(v -> { unpair(d); return true; });
    }

    private void pressDevice(BluetoothDevice d, ComfortLogic.BtState state) {
        try {
            if (state == ComfortLogic.BtState.FOUND) {
                if (scanning) { adapter.cancelDiscovery(); scanning = false; }
                toast(d.createBond() ? R.string.mi5g_bt_pairing : R.string.mi5g_bt_failed);
            } else if (ComfortLogic.btCanToggle(state)) {
                boolean connect = state == ComfortLogic.BtState.BONDED;
                if (!profileCall(d, connect)) toast(R.string.mi5g_bt_failed);
            } else {
                toast(R.string.mi5g_bt_busy);
            }
        } catch (SecurityException e) {
            toast(R.string.mi5g_bt_permission_denied);
        }
        render();
    }

    /** Connect/disconnect through the A2DP/headset profile (no public API; guarded reflection). */
    private boolean profileCall(BluetoothDevice d, boolean connect) {
        for (BluetoothProfile p : new BluetoothProfile[]{a2dp, headset}) {
            if (p == null) continue;
            try {
                Method m = p.getClass().getMethod(connect ? "connect" : "disconnect", BluetoothDevice.class);
                Object r = m.invoke(p, d);
                if (!(r instanceof Boolean) || (Boolean) r) return true;
            } catch (ReflectiveOperationException | SecurityException ignored) {
                // try the other profile, then report failure in the panel
            }
        }
        return false;
    }

    private void unpair(BluetoothDevice d) {
        try {
            Method m = d.getClass().getMethod("removeBond");
            Object r = m.invoke(d);
            toast(r instanceof Boolean && (Boolean) r
                    ? R.string.mi5g_bt_unpaired : R.string.mi5g_bt_failed);
        } catch (ReflectiveOperationException | SecurityException e) {
            toast(R.string.mi5g_bt_failed);
        }
        render();
    }

    private void toggleScan() {
        try {
            if (scanning) {
                adapter.cancelDiscovery();
                scanning = false;
            } else {
                found.clear();
                scanning = adapter.startDiscovery();
                if (!scanning) toast(R.string.mi5g_bt_scan_failed);
            }
        } catch (SecurityException e) {
            scanning = false;
            toast(R.string.mi5g_bt_permission_denied);
        }
        render();
    }

    private ComfortLogic.BtState stateOf(BluetoothDevice d) {
        int bond = -1, profile = -1;
        try { bond = d.getBondState(); } catch (SecurityException ignored) {}
        for (BluetoothProfile p : new BluetoothProfile[]{a2dp, headset}) {
            if (p == null) continue;
            try {
                int s = p.getConnectionState(d);
                if (s == BluetoothProfile.STATE_CONNECTED) { profile = s; break; }
                if (profile < 0) profile = s;
            } catch (SecurityException ignored) {}
        }
        return ComfortLogic.btState(bond, profile);
    }

    private String nameOf(BluetoothDevice d) {
        try {
            String n = d.getName();
            if (n != null && !n.isEmpty()) return n;
        } catch (SecurityException ignored) {}
        return d.getAddress();
    }

    private void openProfiles() {
        if (adapter == null) return;
        BluetoothProfile.ServiceListener listener = new BluetoothProfile.ServiceListener() {
            @Override public void onServiceConnected(int profile, BluetoothProfile proxy) {
                if (profile == BluetoothProfile.A2DP) a2dp = proxy;
                else if (profile == BluetoothProfile.HEADSET) headset = proxy;
                render();
            }
            @Override public void onServiceDisconnected(int profile) {
                if (profile == BluetoothProfile.A2DP) a2dp = null;
                else if (profile == BluetoothProfile.HEADSET) headset = null;
            }
        };
        try {
            adapter.getProfileProxy(this, listener, BluetoothProfile.A2DP);
            adapter.getProfileProxy(this, listener, BluetoothProfile.HEADSET);
        } catch (RuntimeException ignored) {
            // states fall back to bond state; connect presses report failure honestly
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQ_BT) return;
        btDenied = !btPermitted();
        if (btDenied) toast(R.string.mi5g_bt_permission_denied);
        openProfiles();
        render();
    }
}
