package com.gathin.tvhome;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.view.View;
import android.view.WindowManager;

/**
 * Mi5G 3.0 night layer (Grok task 3): a full-screen dim/warm veil over everything, for late
 * viewing. It must never intercept the remote: the window is FLAG_NOT_TOUCHABLE and
 * FLAG_NOT_FOCUSABLE (plus NOT_TOUCH_MODAL), the view itself is neither clickable nor
 * focusable, so every key and touch passes straight through to the app behind. Needs the
 * owner's "display over other apps" grant (SYSTEM_ALERT_WINDOW); without it the service
 * stops itself and ComfortActivity shows the reason and the grant path. A foreground
 * service like CaffeineService, because target SDK 34 stops a background one.
 */
public final class NightOverlayService extends Service {
    private static final String CHANNEL = "mi5g_night";
    private static final int NOTE_ID = 3003;

    private View veil;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!DisplayComfort.nightOn(this) || !DisplayComfort.canOverlay(this)
                || ComfortLogic.nightArgb(DisplayComfort.nightDim(this),
                        DisplayComfort.nightWarmth(this)) == 0) {
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            startInForeground();
            show();
        } catch (RuntimeException e) {
            // overlay refused by the system (grant revoked, firmware quirk): stop, no crash;
            // the panel re-checks canDrawOverlays and shows the reason.
            hide();
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void show() {
        int color = ComfortLogic.nightArgb(DisplayComfort.nightDim(this), DisplayComfort.nightWarmth(this));
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null) throw new IllegalStateException("no window manager");
        if (veil != null) {           // a settings change while running: just recolour
            veil.setBackgroundColor(color);
            return;
        }
        View v = new View(this);
        v.setBackgroundColor(color);
        v.setFocusable(false);
        v.setFocusableInTouchMode(false);
        v.setClickable(false);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        wm.addView(v, lp);
        veil = v;
    }

    private void hide() {
        if (veil == null) return;
        try {
            WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            if (wm != null) wm.removeView(veil);
        } catch (RuntimeException ignored) {
            // already gone (system tore the window down)
        }
        veil = null;
    }

    private void startInForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(new NotificationChannel(
                CHANNEL, getString(R.string.mi5g_night), NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_picture)
                .setContentTitle(getString(R.string.mi5g_night_note))
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(NOTE_ID, n);
    }

    @Override
    public void onDestroy() {
        hide();
        super.onDestroy();
    }
}
