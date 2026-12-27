package com.midroid.mi5gtv.photos;

import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;
import android.widget.FrameLayout;

/** شاشة توقف الصور: العرض يعمل هنا وفي البطاقة (SlideShow واحد). أي زر يعيد التلفاز لما كان عليه. */
public class PhotosDream extends DreamService {
    private SlideShow show;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        setContentView(root);
        show = new SlideShow(this, root, new Handler(Looper.getMainLooper()));
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        if (show != null) show.start();
    }

    @Override
    public void onDreamingStopped() {
        if (show != null) show.stop();
        super.onDreamingStopped();
    }

    @Override
    public void onDetachedFromWindow() {
        if (show != null) show.stop();
        show = null;
        super.onDetachedFromWindow();
    }
}
