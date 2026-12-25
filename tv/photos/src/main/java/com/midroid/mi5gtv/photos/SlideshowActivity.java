package com.midroid.mi5gtv.photos;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.widget.FrameLayout;

/**
 * البطاقة على الرئيسية: نفس العرض فوراً. Back يخرج (أي زر يخرج، لأن البطاقة تشغّل يدوياً
 * لا شاشة توقف)، والدورة تستمر حتى زر.
 */
public class SlideshowActivity extends Activity {
    private SlideShow show;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        setContentView(root);
        show = new SlideShow(this, root, new Handler(Looper.getMainLooper()));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (show != null) show.start();
    }

    @Override
    protected void onPause() {
        if (show != null) show.stop();
        super.onPause();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        finish();
        return true;
    }
}
