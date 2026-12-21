package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.List;

/** Remote-friendly settings owned by the launcher; system settings stay one row away. */
public final class LauncherSettingsActivity extends Activity {
    private SharedPreferences choices;
    private final TextView[] columnChoices = new TextView[4];
    private final TextView[] rowChoices = new TextView[4];
    private TextView wallpaperChoice;
    private TextView animationsChoice;
    private TextView advancedChoice;
    private TextView followThemeChoice;
    private TextView iconPackChoice, brightnessChoice, blurChoice, bootTargetChoice, categoriesChoice;
    private String iconPack = "", bootTarget = "";
    private int brightness, blur, categoryCount;
    private int columns;
    private int rowsBelowDock;
    private boolean animations;
    private boolean advancedEffects;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        KidsProfile.guard(this);   // 2.4 M7: kids profile PIN
        setContentView(R.layout.activity_launcher_settings);
        choices = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        Config config = Config.load(this);
        columns = config.columns;
        rowsBelowDock = config.rowsBelowDock;
        animations = config.animations;
        advancedEffects = config.animations && config.advancedEffects;
        iconPack = config.iconPack;
        brightness = config.wallpaperBrightness;
        blur = config.wallpaperBlur;
        bootTarget = config.bootTarget;
        categoryCount = config.categories.size();

        int[] ids = {R.id.columns4, R.id.columns5, R.id.columns6, R.id.columns7};
        for (int i = 0; i < ids.length; i++) {
            final int value = i + 4;
            columnChoices[i] = findViewById(ids[i]);
            columnChoices[i].setOnClickListener(v -> {
                if (columns == value) return;
                columns = value;
                choices.edit().putInt("columns", value).apply();
                setResult(RESULT_OK);
                refresh();
            });
        }
        int[] rowIds = {R.id.rows0, R.id.rows1, R.id.rows2, R.id.rows3};
        for (int i = 0; i < rowIds.length; i++) {
            final int value = i;
            rowChoices[i] = findViewById(rowIds[i]);
            rowChoices[i].setOnClickListener(v -> {
                if (rowsBelowDock == value) return;
                rowsBelowDock = value;
                choices.edit().putInt(Config.ROWS_BELOW_DOCK_KEY, value).apply();
                setResult(RESULT_OK);
                refresh();
            });
        }
        // Keep the numeric choices increasing in the Hebrew reading direction. Reorder the
        // actual views so D-pad focus follows their positions without changing the saved values.
        if (getResources().getBoolean(R.bool.rtl_app_grid)) {
            reverseRow(columnChoices);
            reverseRow(rowChoices);
        }
        wallpaperChoice = findViewById(R.id.wallpaperChoice);
        wallpaperChoice.setOnClickListener(v -> showWallpaperPicker());
        iconPackChoice = findViewById(R.id.iconPackChoice);
        iconPackChoice.setOnClickListener(v -> showIconPackPicker());
        brightnessChoice = findViewById(R.id.brightnessChoice);
        brightnessChoice.setOnClickListener(v -> {
            brightness = brightness >= Customize.MAX_BRIGHTNESS
                    ? Customize.MIN_BRIGHTNESS : brightness + 10;
            choices.edit().putInt(Customize.KEY_BRIGHTNESS, brightness).apply();
            Config.mirrorCustomize(this, Customize.KEY_BRIGHTNESS);
            setResult(RESULT_OK);
            refresh();
        });
        blurChoice = findViewById(R.id.blurChoice);
        blurChoice.setOnClickListener(v -> {
            int[] steps = {0, 5, 10, 15, 25};
            int next = 0;
            for (int step : steps) if (step > blur) { next = step; break; }
            blur = next;
            choices.edit().putInt(Customize.KEY_BLUR, blur).apply();
            Config.mirrorCustomize(this, Customize.KEY_BLUR);
            setResult(RESULT_OK);
            refresh();
        });
        bootTargetChoice = findViewById(R.id.bootTargetChoice);
        bootTargetChoice.setOnClickListener(v -> showBootTargetPicker());
        categoriesChoice = findViewById(R.id.categoriesChoice);
        categoriesChoice.setOnClickListener(v ->
                Toast.makeText(this, R.string.mi5g_categories_hint, Toast.LENGTH_LONG).show());
        animationsChoice = findViewById(R.id.animationsChoice);
        animationsChoice.setOnClickListener(v -> {
            animations = !animations;
            if (!animations) advancedEffects = false;
            choices.edit().putBoolean("animations", animations)
                    .putBoolean("advanced_effects", advancedEffects).apply();
            setResult(RESULT_OK);
            refresh();
        });
        advancedChoice = findViewById(R.id.advancedChoice);
        advancedChoice.setOnClickListener(v -> {
            if (advancedEffects) {
                setAdvanced(false);
            } else {
                new AlertDialog.Builder(this)
                        .setTitle(R.string.advanced_effects)
                        .setMessage(R.string.advanced_effects_warning)
                        .setPositiveButton(R.string.enable, (dialog, which) -> setAdvanced(true))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            }
        });
        followThemeChoice = findViewById(R.id.followThemeChoice);
        followThemeChoice.setOnClickListener(v -> {
            if (!hasOnTvChoices()) return;
            choices.edit().remove("columns").remove(Config.ROWS_BELOW_DOCK_KEY).remove("animations")
                    .remove("advanced_effects").remove(Config.WALLPAPER_CHOICE_KEY)
                    .remove(Customize.KEY_ICON_PACK).remove(Customize.KEY_BRIGHTNESS)
                    .remove(Customize.KEY_BLUR).remove(Customize.KEY_BOOT_TARGET)
                    .remove(Customize.KEY_CATEGORIES).commit();
            // Cleared choices leave config.json too, or the mirrored values would become the theme.
            Config.mirrorCustomize(this, Customize.KEY_ICON_PACK, Customize.KEY_BRIGHTNESS,
                    Customize.KEY_BLUR, Customize.KEY_BOOT_TARGET, Customize.KEY_CATEGORIES);
            Config current = Config.load(this);
            columns = current.columns;
            rowsBelowDock = current.rowsBelowDock;
            animations = current.animations;
            advancedEffects = current.animations && current.advancedEffects;
            iconPack = current.iconPack;
            brightness = current.wallpaperBrightness;
            blur = current.wallpaperBlur;
            bootTarget = current.bootTarget;
            categoryCount = current.categories.size();
            setResult(RESULT_OK);
            refresh();
        });
        findViewById(R.id.defaultHomeChoice).setOnClickListener(v -> {
            Toast.makeText(this, R.string.home_settings_help, Toast.LENGTH_LONG).show();
            open(new Intent(Settings.ACTION_HOME_SETTINGS));
        });
        findViewById(R.id.tvSettingsChoice).setOnClickListener(v ->
                open(new Intent(Settings.ACTION_SETTINGS)));
        refresh();
        columnChoices[Math.max(0, Math.min(columns - 4, 3))].requestFocus();
    }

    private void reverseRow(TextView[] views) {
        LinearLayout row = (LinearLayout) views[0].getParent();
        row.removeAllViews();
        for (int i = views.length - 1; i >= 0; i--) row.addView(views[i]);
    }

    private void showWallpaperPicker() {
        File dir = Config.dir(this);
        List<File> images = new java.util.ArrayList<>(WallpaperRotation.images(
                dir == null ? null : new File(dir, "wallpapers")));
        // A theme with a single wallpaper.jpg offers that picture too (Config maps the choice back to it).
        File single = dir == null ? null : new File(dir, Config.WALLPAPER_NAME);
        if (single != null && single.isFile()) images.add(0, single);
        String[] labels = new String[images.size() + 1];
        for (int i = 0; i < images.size(); i++) labels[i] = images.get(i).getName();
        labels[images.size()] = getString(R.string.wallpaper_none);
        String current = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
        int checked = "none".equals(current) ? images.size()
                : indexOf(images, current);
        new AlertDialog.Builder(this)
                .setTitle(R.string.wallpaper_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == images.size()) {
                        choices.edit().putString(Config.WALLPAPER_CHOICE_KEY, "none").apply();
                    } else {
                        choices.edit().putString(Config.WALLPAPER_CHOICE_KEY,
                                images.get(which).getName()).apply();
                    }
                    setResult(RESULT_OK);
                    Toast.makeText(this, R.string.wallpaper_applied, Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .setNeutralButton(R.string.wallpaper_theme_default, (dialog, which) -> {
                    choices.edit().remove(Config.WALLPAPER_CHOICE_KEY).apply();
                    setResult(RESULT_OK);
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static int indexOf(List<File> images, String name) {
        if (name == null) return -1;
        for (int i = 0; i < images.size(); i++) {
            if (images.get(i).getName().equals(name)) return i;
        }
        return -1;
    }

    private void setAdvanced(boolean enabled) {
        advancedEffects = enabled;
        choices.edit().putBoolean("advanced_effects", enabled).apply();
        setResult(RESULT_OK);
        refresh();
    }

    private void refresh() {
        for (int i = 0; i < columnChoices.length; i++) {
            columnChoices[i].setSelected(columns == i + 4);
        }
        for (int i = 0; i < rowChoices.length; i++) {
            rowChoices[i].setSelected(rowsBelowDock == i);
        }
        animationsChoice.setText(getString(R.string.animations_state,
                getString(animations ? R.string.on : R.string.off)));
        advancedChoice.setText(getString(R.string.advanced_effects_state,
                getString(advancedEffects ? R.string.on : R.string.off)));
        advancedChoice.setEnabled(animations);
        advancedChoice.setAlpha(animations ? 1f : 0.5f);
        String wallpaperCurrent = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
        wallpaperChoice.setText(getString(R.string.wallpaper_state,
                "none".equals(wallpaperCurrent) ? getString(R.string.wallpaper_none)
                        : wallpaperCurrent != null ? wallpaperCurrent
                        : getString(R.string.wallpaper_theme_default)));
        followThemeChoice.setSelected(!hasOnTvChoices());
        iconPackChoice.setText(getString(R.string.mi5g_icon_pack_state,
                iconPack.isEmpty() ? getString(R.string.mi5g_icon_pack_none) : packLabel(iconPack)));
        brightnessChoice.setText(getString(R.string.mi5g_wallpaper_brightness_state, brightness));
        blurChoice.setText(getString(R.string.mi5g_wallpaper_blur_state, blur));
        bootTargetChoice.setText(getString(R.string.mi5g_boot_target_state, bootLabel()));
        categoriesChoice.setText(getString(R.string.mi5g_categories_state, categoryCount));
    }

    private boolean hasOnTvChoices() {
        return choices.contains("columns") || choices.contains(Config.ROWS_BELOW_DOCK_KEY)
                || choices.contains("animations") || choices.contains("advanced_effects")
                || choices.contains(Config.WALLPAPER_CHOICE_KEY)
                || choices.contains(Customize.KEY_ICON_PACK) || choices.contains(Customize.KEY_BRIGHTNESS)
                || choices.contains(Customize.KEY_BLUR) || choices.contains(Customize.KEY_BOOT_TARGET)
                || choices.contains(Customize.KEY_CATEGORIES);
    }

    private String packLabel(String pkg) {
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            return pkg;   // chosen pack was uninstalled; tiles already fell back to app art
        }
    }

    private void showIconPackPicker() {
        List<IconPacks.Pack> packs = IconPacks.installed(this);
        if (packs.isEmpty() && iconPack.isEmpty()) {
            Toast.makeText(this, R.string.mi5g_icon_pack_missing, Toast.LENGTH_LONG).show();
            return;
        }
        String[] labels = new String[packs.size() + 1];
        labels[0] = getString(R.string.mi5g_icon_pack_none);
        int checked = iconPack.isEmpty() ? 0 : -1;
        for (int i = 0; i < packs.size(); i++) {
            labels[i + 1] = packs.get(i).label;
            if (packs.get(i).pkg.equals(iconPack)) checked = i + 1;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.mi5g_icon_pack)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    iconPack = which == 0 ? "" : packs.get(which - 1).pkg;
                    choices.edit().putString(Customize.KEY_ICON_PACK, iconPack).apply();
                    Config.mirrorCustomize(this, Customize.KEY_ICON_PACK);
                    setResult(RESULT_OK);
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private String bootLabel() {
        if (bootTarget.startsWith("app:")) return packLabel(bootTarget.substring(4));
        if (bootTarget.startsWith("input:")) {
            for (ArrangeServer.InputRow row : ArrangeServer.inputs(this)) {
                if (row.id.equals(bootTarget.substring(6))) return row.label;
            }
            return bootTarget.substring(6);
        }
        return getString(R.string.mi5g_boot_home);
    }

    private void showBootTargetPicker() {
        // Home, then the TV inputs (HDMI first as listed), then leanback apps by label.
        java.util.List<String> labels = new java.util.ArrayList<>();
        java.util.List<String> values = new java.util.ArrayList<>();
        labels.add(getString(R.string.mi5g_boot_home));
        values.add("");
        for (ArrangeServer.InputRow row : ArrangeServer.inputs(this)) {
            labels.add(row.label);
            values.add("input:" + row.id);
        }
        android.content.pm.PackageManager pm = getPackageManager();
        java.util.List<android.content.pm.ResolveInfo> apps = new java.util.ArrayList<>(
                pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0));
        java.util.Set<String> seen = new java.util.HashSet<>();
        apps.sort((a, b) -> String.valueOf(a.loadLabel(pm))
                .compareToIgnoreCase(String.valueOf(b.loadLabel(pm))));
        for (android.content.pm.ResolveInfo ri : apps) {
            if (ri.activityInfo == null || !seen.add(ri.activityInfo.packageName)
                    || ri.activityInfo.packageName.equals(getPackageName())) continue;
            labels.add(String.valueOf(ri.loadLabel(pm)));
            values.add("app:" + ri.activityInfo.packageName);
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.mi5g_boot_target)
                .setSingleChoiceItems(labels.toArray(new String[0]), values.indexOf(bootTarget),
                        (dialog, which) -> {
                            dialog.dismiss();
                            bootTarget = values.get(which);
                            choices.edit().putString(Customize.KEY_BOOT_TARGET, bootTarget).apply();
                            Config.mirrorCustomize(this, Customize.KEY_BOOT_TARGET);
                            setResult(RESULT_OK);
                            refresh();
                        })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
        }
    }
}
