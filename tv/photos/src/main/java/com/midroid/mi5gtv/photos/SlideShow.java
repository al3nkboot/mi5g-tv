package com.midroid.mi5gtv.photos;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.List;

/**
 * العرض: صور المعرض بملء الشاشة بتقاطع ناعم (كل صورة 10 ثوانٍ)، ومقاطع MP4 تُشغّل مرة صامتة
 * مقتصّة لملء الشاشة ثم ينتقل التالي. صورة أو اثنان كحد أقصى في الذاكرة (GPU bitmaps)،
 * وسقف فكّ 8.4 ميجابكسل لعدم إجهاض تلفاز بذاكرة 1 جيجابايت. أي زر يوقفه المضيف بstop().
 */
final class SlideShow {
    private static final long IMAGE_MS = 10_000L, FADE_MS = 1_200L;
    /** 4K UHD وزيادة يسيرة؛ الأكبر يُتخطى بدل فكّه على تلفاز بذاكرة صغيرة. */
    private static final long MAX_PIXELS = 8_400_000L;

    private final Context context;
    private final FrameLayout root;
    private final Handler handler;
    private final TextView empty;
    private final Runnable tick = this::next;
    private List<Gallery.Item> items;
    private int index;
    private View showing, incoming;
    private MediaPlayer player;
    private SurfaceView surface;
    private boolean running, decoding;

    SlideShow(Context context, FrameLayout root, Handler handler) {
        this.context = context;
        this.root = root;
        this.handler = handler;
        empty = new TextView(context);
        empty.setText(R.string.photos_empty);
        empty.setTextSize(18f);
        empty.setTextColor(0xFFB0BEC5);
        empty.setGravity(android.view.Gravity.CENTER);
        root.addView(empty, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    void start() {
        if (running) return;
        running = true;
        index = 0;
        show();
    }

    void stop() {
        running = false;
        handler.removeCallbacks(tick);
        releasePlayer();
        if (showing != null) { root.removeView(showing); showing = null; }
        if (incoming != null) { root.removeView(incoming); incoming = null; }
    }

    private void show() {
        if (!running) return;
        if (items == null) {
            loadAsync();
            return;
        }
        if (items.isEmpty()) { empty.setVisibility(View.VISIBLE); return; }
        empty.setVisibility(View.GONE);
        if (index >= items.size()) index = 0;
        Gallery.Item item = items.get(index++);
        if (item.image) showImage(item.uri); else showVideo(item.uri);
    }

    private void next() {
        if (running) show();
    }

    private void loadAsync() {
        decoding = true;
        Thread t = new Thread(() -> {
            List<Gallery.Item> loaded = Gallery.load(context);
            handler.post(() -> {
                decoding = false;
                items = loaded;
                if (running) show();
            });
        });
        t.setDaemon(true);
        t.start();
    }

    private void showImage(Uri uri) {
        new Thread(() -> {
            Bitmap b = decode(uri);
            handler.post(() -> {
                if (!running || b == null) { if (running) handler.postDelayed(tick, 500L); return; }
                crossfadeTo(makeImage(b));
                handler.postDelayed(tick, IMAGE_MS);
            });
        }).start();
    }

    /** فكّ بحجم الشاشة مع سقف البكسل؛ الأكبر من السقف يُفكّ مصغّراً. */
    private Bitmap decode(Uri uri) {
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (java.io.InputStream in = context.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, o);
        } catch (Exception ignored) {
            return null;
        }
        if (o.outWidth <= 0 || o.outHeight <= 0) return null;
        if ((long) o.outWidth * o.outHeight > MAX_PIXELS) {
            o.inSampleSize = 2;
        }
        o.inJustDecodeBounds = false;
        o.inPreferredConfig = Bitmap.Config.HARDWARE;
        try (java.io.InputStream in = context.getContentResolver().openInputStream(uri)) {
            Bitmap b = BitmapFactory.decodeStream(in, null, o);
            if (b != null && b.getWidth() > dm.widthPixels * 2) return null;
            return b;
        } catch (Exception ignored) {
            return null;
        }
    }

    private ImageView makeImage(Bitmap b) {
        ImageView v = new ImageView(context);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v.setImageBitmap(b);
        v.setBackgroundColor(0xFF000000);
        return v;
    }

    private void showVideo(Uri uri) {
        releasePlayer();
        surface = new SurfaceView(context);
        crossfadeTo(surface);
        surface.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder h) {
                try {
                    player = new MediaPlayer();
                    player.setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build());
                    player.setDataSource(context, uri);
                    player.setSurface(h.getSurface());
                    player.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
                    player.setOnCompletionListener(p -> handler.post(tick));
                    player.setOnErrorListener((p, what, extra) -> { handler.post(tick); return true; });
                    player.setVolume(0f, 0f);
                    player.prepare();
                    player.start();
                } catch (Exception ignored) {
                    handler.postDelayed(tick, 500L);
                }
            }
            @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int ht) {}
            @Override public void surfaceDestroyed(SurfaceHolder h) {}
        });
    }

    private void releasePlayer() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            try { player.release(); } catch (Exception ignored) {}
            player = null;
        }
        if (surface != null) { root.removeView(surface); surface = null; }
    }

    /** تقاطع ناعم: الجديد يظهر من 0 إلى 1 ثم يصبح «المعروض»، والقديم يُزال. */
    private void crossfadeTo(View v) {
        if (showing != null && incoming == null) {
            incoming = v;
            v.setAlpha(0f);
            root.addView(v, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            AnimatorSet s = new AnimatorSet();
            s.playTogether(ObjectAnimator.ofFloat(v, View.ALPHA, 0f, 1f));
            s.setDuration(FADE_MS);
            s.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator a) {
                    if (showing != null) root.removeView(showing);
                    showing = v;
                    incoming = null;
                }
            });
            s.start();
        } else {
            if (showing != null) root.removeView(showing);
            showing = v;
            v.setAlpha(1f);
            root.addView(v, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
    }
}
