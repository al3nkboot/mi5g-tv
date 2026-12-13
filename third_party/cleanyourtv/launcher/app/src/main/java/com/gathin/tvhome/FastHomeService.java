package com.gathin.tvhome;
import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import java.util.*;
/** Opt-in package-only Home fallback. It never reads window text or changes installed packages. */
public final class FastHomeService extends AccessibilityService {
 static final String KEY="mi5g_fast_home";
 static final Set<String> STOCK=new HashSet<>(Arrays.asList("com.google.android.tvlauncher","com.google.android.apps.tv.launcherx","com.google.android.leanbacklauncher","com.mitv.tvhome","com.tcl.launcher","com.tcl.tvhome","com.android.tvlauncher","com.tianci.movieplatform","com.droidlogic.mboxlauncher"));
 private long last=-5000;
 /** stock_home_redirect re-check: how long after a redirect the helper looks again, and how many times at most. */
 static final long REDIRECT_RECHECK_MS = 1200L;
 static final int REDIRECT_RECHECKS = 2;
 private int rechecksLeft;
 private boolean otherWindowSinceRedirect;
 private final Handler handler = new Handler(Looper.getMainLooper());
 private final Runnable recheckRedirect = this::recheckRedirect;
 static boolean enabled(Context c){return c.getSharedPreferences(Config.SETTINGS_NAME,Context.MODE_PRIVATE).getBoolean(KEY,false);}
 /** Again only while Home is not in front and nothing but the stock home or Home itself came up meanwhile. */
 static boolean redirectAgain(boolean homeInFront, boolean otherWindowSince, int rechecksLeft) {
  return !homeInFront && !otherWindowSince && rechecksLeft > 0;
 }
 private void openHome() {
  try { startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)); }
  catch (RuntimeException ignored) { }
 }
 /** stock_home_redirect: open this launcher, then look again shortly after, in case launcherx restarts its home over the redirect. Mi5G 2.5 (CYT 7b3c5465). */
 private void redirectFromStockHome() {
  long now = SystemClock.elapsedRealtime();
  if (now - last < 1200L) return;
  last = now;
  otherWindowSinceRedirect = false;
  rechecksLeft = REDIRECT_RECHECKS;
  openHome();
  handler.removeCallbacks(recheckRedirect);
  handler.postDelayed(recheckRedirect, REDIRECT_RECHECK_MS);
 }
 private void recheckRedirect() {
  if (!redirectAgain(MainActivity.inFront, otherWindowSinceRedirect, rechecksLeft)) return;
  rechecksLeft--;
  openHome();
  handler.postDelayed(recheckRedirect, REDIRECT_RECHECK_MS);
 }
 public void onAccessibilityEvent(AccessibilityEvent e){
  if(!enabled(this)||e.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED||e.getPackageName()==null)return;
  String pkg = e.getPackageName().toString();
  if (STOCK.contains(pkg)) {
   redirectFromStockHome();
   return;
  }
  if (getPackageName().equals(pkg)) {
   // Home is (or came) in front: the redirect worked, stop looking.
   handler.removeCallbacks(recheckRedirect);
   return;
  }
  // Any other window: the person moved on, so no second look.
  otherWindowSinceRedirect = true;
 }
 public void onInterrupt(){}
 @Override public void onDestroy() {
  super.onDestroy();
  handler.removeCallbacks(recheckRedirect);
 }
}
