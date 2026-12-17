package com.midroid.mi5gtv.prayer;

import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;

/**
 * Arabic (and any non-ASCII) text typed on the phone remote. `input text` types only the ASCII
 * keymap and adb shell lines are printable ASCII, so the phone sends the UTF-8 text as hex:
 * am broadcast -a com.midroid.mi5gtv.prayer.CLIP -p com.midroid.mi5gtv.prayer --es hex 'd985…'.
 * This puts it on the TV clipboard; the phone then sends KEYCODE_PASTE into the focused field.
 * Guarded by android.permission.DUMP so only the shell (adb) can send it, not other TV apps.
 */
public class ClipReceiver extends BroadcastReceiver {
    static final int MAX_CHARS = 500;

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String text = BannerReceiver.decode(intent.getStringExtra("hex"), MAX_CHARS);
        if (text == null) return;
        ClipboardManager clipboard = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("Mi5G TV", text));
    }
}
