package com.gathin.tvhome;

import static org.junit.Assert.*;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.ResolveInfo;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/** 2.7.2: the Recently opened row has an off switch in Settings, on by default. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class RecentAppsTest {
  private Context ctx() { return RuntimeEnvironment.getApplication(); }

  private void setRow(boolean on) {
    ctx().getSharedPreferences(com.gathin.tvhome.Config.SETTINGS_NAME, Context.MODE_PRIVATE)
        .edit().putBoolean(RecentApps.KEY, on).apply();
  }

  @Test public void recentAppsRowIsOnByDefault() {
    assertTrue(RecentApps.enabled(ctx()));
  }

  @Test public void recentAppsTogglePersists() {
    setRow(false);
    assertFalse(RecentApps.enabled(ctx()));
    setRow(true);
    assertTrue(RecentApps.enabled(ctx()));
  }

  @Test public void refreshHidesTheRowWhenOff() {
    // One installed, launchable app that Home opened recently (pattern of Mi5g27Test).
    PackageInfo pi = new PackageInfo();
    pi.packageName = "com.example.video";
    pi.applicationInfo = new ApplicationInfo();
    pi.applicationInfo.packageName = pi.packageName;
    pi.applicationInfo.nonLocalizedLabel = "Video";
    pi.applicationInfo.enabled = true;
    Shadows.shadowOf(ctx().getPackageManager()).installPackage(pi);
    Intent launch = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pi.packageName);
    ResolveInfo ri = new ResolveInfo();
    ri.activityInfo = new ActivityInfo();
    ri.activityInfo.packageName = pi.packageName;
    ri.activityInfo.name = pi.packageName + ".Main";
    ri.activityInfo.applicationInfo = pi.applicationInfo;
    Shadows.shadowOf(ctx().getPackageManager()).addResolveInfoForIntent(launch, ri);
    LastOpened.record(ctx(), pi.packageName);

    Activity a = Robolectric.buildActivity(Activity.class).setup().get();
    LinearLayout container = new LinearLayout(a);
    setRow(false);
    RecentApps.refresh(a, container);
    assertEquals(View.GONE, container.getVisibility());
    assertEquals(0, container.getChildCount());
    setRow(true);
    RecentApps.refresh(a, container);
    assertEquals(View.VISIBLE, container.getVisibility());
    assertTrue(container.getChildCount() > 0);
  }

  @Test public void settingsRowTogglesRecentApps() {
    Mi5gSettingsActivity a = Robolectric.buildActivity(Mi5gSettingsActivity.class).setup().get();
    View root = a.getWindow().getDecorView();
    View row = findRow(root, ctx().getString(R.string.mi5g_recent_apps));
    assertNotNull(row);
    row.performClick();
    assertFalse(RecentApps.enabled(ctx()));
    // build() re-rendered the list; the fresh row turns it back on.
    findRow(root, ctx().getString(R.string.mi5g_recent_apps)).performClick();
    assertTrue(RecentApps.enabled(ctx()));
  }

  private static View findRow(View v, String text) {
    if (v instanceof TextView && text.equals(((TextView) v).getText().toString())) {
      View p = v;
      while (p.getParent() instanceof View && !p.isClickable()) p = (View) p.getParent();
      return p;
    }
    if (v instanceof ViewGroup) {
      ViewGroup g = (ViewGroup) v;
      for (int i = 0; i < g.getChildCount(); i++) { View r = findRow(g.getChildAt(i), text); if (r != null) return r; }
    }
    return null;
  }
}
