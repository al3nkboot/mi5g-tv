package com.gathin.tvhome;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.KeyEvent;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Button mapper: any remote button, with an action per press, double press, triple press and hold,
 * globally or only inside one chosen app, plus composite shortcuts of up to four actions in order. Runs
 * through InputKeyService (or HomeKeyService alone), so it works over every app once a service is on.
 */
public final class ButtonMapperActivity extends Activity {
    static final String SMARTTUBE = "com.teamsmart.videomanager.tv";
    static final int[] PATTERNS = {PressPattern.SINGLE, PressPattern.DOUBLE, PressPattern.TRIPLE, PressPattern.HOLD};
    private LinearLayout rows;
    private boolean capturing;
    /** Package the captured button will be scoped to; null captures a global rule. */
    private String captureScope;
    /** Action assigned straight to the captured button's single press; null asks as usual. */
    private String captureAction;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        float dp = getResources().getDisplayMetrics().density;
        float fontScale = getResources().getConfiguration().fontScale;
        int width = (int) ((fontScale > 1.3f ? 680 : 560) * dp);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0B1F1E);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (48 * dp);
        col.setPadding(pad, (int) (32 * dp), pad, pad);
        TextView title = new TextView(this);
        title.setText(R.string.mi5g_mapper);
        title.setTextColor(0xFFD4AF37);
        title.setTextSize(26f);
        title.setTypeface(getResources().getFont(R.font.cairo), Typeface.BOLD);
        title.setGravity(Rows.start());
        col.addView(title, new LinearLayout.LayoutParams(width, -2));
        col.setGravity(Rows.start());
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundResource(R.drawable.glass_panel);
        panel.setPadding((int) (6 * dp), (int) (6 * dp), (int) (6 * dp), (int) (6 * dp));
        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        panel.addView(rows);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, -2);
        lp.topMargin = (int) (16 * dp);
        col.addView(panel, lp);
        scroll.addView(col);
        setContentView(scroll);
        build();
    }

    static String keyName(int code) {
        switch (code) {
            case 176: return "Settings (176)";
            case 190: return "YouTube (190)";
            case 4065: return "YouTube · Xiaomi (4065)";
            case 191: return "Netflix (191)";
            case 4062: return "Netflix · Xiaomi (4062)";
            case 284: return "Apps (284)";
            case 82: return "Menu (82)";
            default: break;
        }
        String n = KeyEvent.keyCodeToString(code);
        return n.startsWith("KEYCODE_") ? n.substring(8).replace('_', ' ') + " (" + code + ")" : String.valueOf(code);
    }

    String summary(Map<String, String> byPattern) {
        StringBuilder b = new StringBuilder();
        for (int p : PATTERNS) {
            String a = byPattern.get(PressPattern.suffix(p));
            if (a == null) continue;
            if (b.length() > 0) b.append(" · ");
            b.append(patternLabel(p)).append(": ").append(actionLabel(a));
        }
        return b.toString();
    }

    String patternLabel(int p) {
        switch (p) {
            case PressPattern.DOUBLE: return getString(R.string.mi5g_press_2);
            case PressPattern.TRIPLE: return getString(R.string.mi5g_press_3);
            case PressPattern.HOLD: return getString(R.string.mi5g_press_H);
            default: return getString(R.string.mi5g_press_1);
        }
    }

    String appLabel(String pkg) {
        try {
            return String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            return pkg;
        }
    }

    String actionLabel(String a) {
        if (a.startsWith("seq:")) {
            StringBuilder b = new StringBuilder();
            for (String step : ButtonMap.steps(a)) {
                if (b.length() > 0) b.append(" + ");
                b.append(actionLabel(step));
            }
            return b.toString();
        }
        if (a.startsWith("input:")) {
            String id = a.substring(6);
            String name = HomeLayout.load(this).inputName(id);
            if (!name.isEmpty()) return name;
            for (ArrangeServer.InputRow in : ArrangeServer.inputs(this)) if (in.id.equals(id)) return in.label;
            return id;
        }
        if (a.startsWith("app:")) return appLabel(a.substring(4));
        switch (a) {
            case "quick_panel": return getString(R.string.mi5g_quick_panel);
            case "control_center": return getString(R.string.mi5g_action_control_center);
            case "settings": return getString(R.string.mi5g_action_settings);
            case "home": return getString(R.string.mi5g_action_home);
            case "back": return getString(R.string.mi5g_action_back);
            case "recents": return getString(R.string.mi5g_action_recents);
            case "ignore": return getString(R.string.mi5g_action_ignore);
            case "inputs": return getString(R.string.mi5g_action_inputs);
            case "mute": return getString(R.string.mi5g_action_mute);
            case "sleep": return getString(R.string.mi5g_action_sleep);
            case "screensaver": return getString(R.string.mi5g_action_screensaver);
            case "store": return getString(R.string.mi5g_action_store);
            default: return a;
        }
    }

    private void capture(String scope, String action) {
        capturing = true;
        captureScope = scope;
        captureAction = action;
        Toast.makeText(this, R.string.mi5g_mapper_press, Toast.LENGTH_LONG).show();
    }

    private void build() {
        rows.removeAllViews();
        ButtonMap.Rules rules = ButtonMap.loadRules(this);
        Rows.add(this, rows, R.drawable.ic_keys, getString(R.string.mi5g_mapper_add), null,
                () -> capture(null, null));
        Rows.add(this, rows, R.drawable.ic_apps, getString(R.string.mi5g_mapper_add_app), null, this::pickApp);
        Rows.add(this, rows, R.drawable.ic_settings, getString(R.string.mi5g_mapper_quick_panel), null,
                () -> capture(null, "quick_panel"));
        Rows.add(this, rows, R.drawable.ic_play, getString(R.string.mi5g_mapper_youtube), null, () -> {
            ButtonMap.put(this, 190, PressPattern.SINGLE, "app:" + SMARTTUBE);
            ButtonMap.put(this, 4065, PressPattern.SINGLE, "app:" + SMARTTUBE);
            saved();
        });
        Rows.add(this, rows, R.drawable.ic_settings, getString(R.string.mi5g_mapper_settings_key), null, () -> {
            ButtonMap.put(this, KeyEvent.KEYCODE_SETTINGS, PressPattern.SINGLE, "control_center");
            saved();
        });
        if (rules.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.mi5g_mapper_empty);
            empty.setTextColor(0x99FFFFFF);
            empty.setPadding(24, 16, 24, 16);
            rows.addView(empty);
        }
        for (Map.Entry<Integer, Map<String, String>> e : rules.global.entrySet()) {
            int code = e.getKey();
            Rows.add(this, rows, R.drawable.ic_keys, keyName(code), summary(e.getValue()),
                    () -> pickPattern(code, null));
        }
        for (Map.Entry<String, Map<Integer, Map<String, String>>> app : rules.perApp.entrySet()) {
            for (Map.Entry<Integer, Map<String, String>> e : app.getValue().entrySet()) {
                int code = e.getKey();
                String scope = app.getKey();
                Rows.add(this, rows, R.drawable.ic_apps,
                        getString(R.string.mi5g_mapper_in_app, appLabel(scope), keyName(code)),
                        summary(e.getValue()), () -> pickPattern(code, scope));
            }
        }
        rows.getChildAt(0).requestFocus();
    }

    private void saved() {
        InputKeyService.reloadIfRunning();
        HomeKeyService.reloadIfRunning();
        build();
    }

    /** Chooses the app a new rule will belong to, then captures the button. */
    private void pickApp() {
        LinearLayout list = listDialog(getString(R.string.mi5g_mapper_pick_app));
        for (String[] app : Mi5gSettingsActivity.apps(this)) {
            Rows.add(this, list, 0, app[1], null, () -> {
                dismissList();
                capture(app[0], null);
            });
        }
        showList(list);
    }

    private void pickPattern(int code, String scope) {
        LinearLayout[] r = new LinearLayout[1];
        String title = scope == null ? keyName(code)
                : getString(R.string.mi5g_mapper_in_app, appLabel(scope), keyName(code));
        Dialog d = TileMenu.panel(this, title, r);
        ButtonMap.Rules rules = ButtonMap.loadRules(this);
        Map<Integer, Map<String, String>> byCode = scope == null ? rules.global : rules.perApp.get(scope);
        Map<String, String> cur = byCode == null ? null : byCode.get(code);
        for (int p : PATTERNS) {
            String a = cur == null ? null : cur.get(PressPattern.suffix(p));
            Rows.add(this, r[0], 0, patternLabel(p), a == null ? getString(R.string.mi5g_action_none) : actionLabel(a),
                    () -> { d.dismiss(); pickAction(code, p, scope); });
        }
        d.show();
        r[0].getChildAt(1).requestFocus();
    }

    private void pickAction(int code, int pattern, String scope) {
        LinearLayout list = listDialog(keyName(code) + " · " + patternLabel(pattern));
        Rows.add(this, list, R.drawable.ic_remove, getString(R.string.mi5g_action_none), null, () -> {
            dismissList();
            ButtonMap.put(this, scope, code, pattern, null);
            saved();
        });
        Rows.add(this, list, R.drawable.ic_keys, getString(R.string.mi5g_mapper_composite), null, () -> {
            dismissList();
            pickStep(code, pattern, scope, new ArrayList<>());
        });
        actionRows(list, action -> {
            dismissList();
            ButtonMap.put(this, scope, code, pattern, action);
            saved();
        });
        showList(list);
    }

    /**
     * Composite shortcut: 2 to {@link ButtonMap#MAX_SEQ} actions picked one after the other, run
     * in that order. From the second step on, a Done row saves what is picked so far; the fourth
     * step saves at once. "Ignore" is never offered as a step (ButtonMap.isCompositeStep), so
     * picking it cannot silently invalidate the whole rule.
     */
    private void pickStep(int code, int pattern, String scope, List<String> steps) {
        LinearLayout list = listDialog(getString(steps.isEmpty()
                ? R.string.mi5g_mapper_composite_first : R.string.mi5g_mapper_composite_second));
        if (steps.size() >= 2) {
            Rows.add(this, list, R.drawable.ic_keys, getString(R.string.mi5g_mapper_composite_done),
                    actionLabel("seq:" + String.join("+", steps)), () -> {
                        dismissList();
                        ButtonMap.put(this, scope, code, pattern, "seq:" + String.join("+", steps));
                        saved();
                    });
        }
        actionRows(list, action -> {
            dismissList();
            steps.add(action);
            if (steps.size() >= ButtonMap.MAX_SEQ) {
                ButtonMap.put(this, scope, code, pattern, "seq:" + String.join("+", steps));
                saved();
            } else {
                pickStep(code, pattern, scope, steps);
            }
        }, true);
        showList(list);
    }

    /** Every pickable single action: fixed actions, specific inputs, then installed apps. */
    private void actionRows(LinearLayout list, Consumer<String> picked) {
        actionRows(list, picked, false);
    }

    /** As above; {@code compositeStep} hides actions that cannot be a composite step ("ignore"). */
    private void actionRows(LinearLayout list, Consumer<String> picked, boolean compositeStep) {
        for (String a : ButtonMap.FIXED_ACTIONS) {
            if (compositeStep && !ButtonMap.isCompositeStep(a)) continue;
            Rows.add(this, list, 0, actionLabel(a), null, () -> picked.accept(a));
        }
        for (ArrangeServer.InputRow in : ArrangeServer.inputs(this)) {
            Rows.add(this, list, R.drawable.ic_input, in.label, null, () -> picked.accept("input:" + in.id));
        }
        for (String[] app : Mi5gSettingsActivity.apps(this)) {
            Rows.add(this, list, 0, app[1], null, () -> picked.accept("app:" + app[0]));
        }
    }

    private Dialog listDialog;
    private LinearLayout listRows;

    private LinearLayout listDialog(String title) {
        LinearLayout[] r = new LinearLayout[1];
        listDialog = TileMenu.panel(this, title, r);
        ScrollView sv = new ScrollView(this);
        listRows = new LinearLayout(this);
        listRows.setOrientation(LinearLayout.VERTICAL);
        sv.addView(listRows);
        r[0].addView(sv, new LinearLayout.LayoutParams(-1, (int) (320 * getResources().getDisplayMetrics().density)));
        return listRows;
    }

    private void showList(LinearLayout list) {
        listDialog.show();
        if (list.getChildCount() > 0) list.getChildAt(0).requestFocus();
    }

    private void dismissList() {
        if (listDialog != null) listDialog.dismiss();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (capturing && !isNavigation(keyCode)) {
            capturing = false;
            if (captureAction != null) {
                ButtonMap.put(this, captureScope, keyCode, PressPattern.SINGLE, captureAction);
                captureAction = null;
                saved();
            } else {
                pickPattern(keyCode, captureScope);
            }
            captureScope = null;
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    /** D-pad, OK and Back drive this screen, so they cannot be mapped here. */
    static boolean isNavigation(int k) {
        return k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN || k == KeyEvent.KEYCODE_DPAD_LEFT
                || k == KeyEvent.KEYCODE_DPAD_RIGHT || k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER
                || k == KeyEvent.KEYCODE_BACK;
    }
}
