package com.jarvis.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Display;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;

public class JarvisService extends AccessibilityService {
    public static JarvisService instance;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override public void onServiceConnected() { instance = this; }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        try {
            if (e != null && e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && e.getPackageName() != null)
                GameWatch.onForeground(this, e.getPackageName().toString());
        } catch (Throwable t) { CrashLog.record(this, "Evento de ventana", t); }
    }
    @Override public void onInterrupt() {}
    @Override public boolean onUnbind(Intent i) { instance = null; return super.onUnbind(i); }

    /** Coordenadas relativas (0..1) a la pantalla actual, vertical u horizontal. */
    public void swipe(float x1, float y1, float x2, float y2, long ms, long delay) {
        h.postDelayed(() -> {
            int w = getResources().getDisplayMetrics().widthPixels;
            int hh = getResources().getDisplayMetrics().heightPixels;
            Path p = new Path();
            p.moveTo(x1 * w, y1 * hh);
            p.lineTo(x2 * w, y2 * hh);
            dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, ms)).build(), null, null);
        }, delay);
    }

    public void scroll(int times, long firstDelay, long interval, boolean down) {
        for (int i = 0; i < times; i++) {
            long d = firstDelay + i * interval;
            if (down) swipe(0.5f, 0.75f, 0.5f, 0.25f, 300, d);
            else swipe(0.5f, 0.25f, 0.5f, 0.75f, 300, d);
        }
    }

    public void move(String dir, long delay) {
        float x = Prefs.getInt(this, "joy_x", 18) / 100f;
        float y = Prefs.getInt(this, "joy_y", 72) / 100f;
        float dx = 0, dy = 0;
        switch (dir) {
            case "adelante": dy = -0.15f; break;
            case "atras": dy = 0.15f; break;
            case "izquierda": dx = -0.08f; break;
            case "derecha": dx = 0.08f; break;
        }
        swipe(x, y, x + dx, y + dy, 1500, delay);
    }

    public void tapPx(int x, int y) {
        h.post(() -> {
            Path p = new Path();
            p.moveTo(x, y);
            dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null);
        });
    }

    public void tap(float nx, float ny) {
        DisplayMetrics m = getResources().getDisplayMetrics();
        tapPx((int) (nx * m.widthPixels), (int) (ny * m.heightPixels));
    }

    /** Captura la pantalla (Android 11+). Llamar desde un hilo que no sea el principal. */
    public Bitmap screenshot(long timeoutMs) {
        if (Build.VERSION.SDK_INT < 30) return null;
        final Bitmap[] out = new Bitmap[1];
        final CountDownLatch latch = new CountDownLatch(1);
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
                @Override public void onSuccess(ScreenshotResult r) {
                    try {
                        Bitmap hw = Bitmap.wrapHardwareBuffer(r.getHardwareBuffer(), r.getColorSpace());
                        if (hw != null) out[0] = hw.copy(Bitmap.Config.ARGB_8888, false);
                        r.getHardwareBuffer().close();
                    } catch (Exception ignored) {}
                    latch.countDown();
                }
                @Override public void onFailure(int code) { latch.countDown(); }
            });
            latch.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (Exception ignored) {}
        return out[0];
    }

    public void cancelAll() { h.removeCallbacksAndMessages(null); }
    public void home() { performGlobalAction(GLOBAL_ACTION_HOME); }
    public void back() { performGlobalAction(GLOBAL_ACTION_BACK); }
    public void recents() { performGlobalAction(GLOBAL_ACTION_RECENTS); }
    public void notifications() { performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS); }
    public boolean screenshot() { return performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT); }
    public boolean lock() { return performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN); }

    // ---------------- Macros (secuencias de toques) ----------------
    private View recView;
    private WindowManager recWm;

    private TextView recLabel(String t, int bg) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(0xFFFFFFFF);
        v.setTextSize(16);
        int p = (int) (14 * getResources().getDisplayMetrics().density);
        v.setPadding(p, p, p, p);
        v.setBackgroundColor(bg);
        v.setGravity(Gravity.CENTER);
        return v;
    }

    public void stopRecording() {
        if (recView != null && recWm != null) { try { recWm.removeView(recView); } catch (Exception ignored) {} }
        recView = null;
    }

    /** Muestra una capa para tocar los puntos en orden y guardarlos con un nombre. */
    public void startRecording(final String name, long delay) {
        h.postDelayed(() -> {
            stopRecording();
            recWm = (WindowManager) getSystemService(WINDOW_SERVICE);
            final DisplayMetrics m = getResources().getDisplayMetrics();
            final float d = m.density;
            final FrameLayout root = new FrameLayout(this);
            root.setBackgroundColor(0x44000000);
            final List<float[]> pts = new ArrayList<>();
            final TextView bar = recLabel("Toca los puntos en orden · 0 puntos", 0xCC0B1020);
            root.addView(bar, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
            TextView ok = recLabel("✔ Guardar", 0xFF2EE59D);
            ok.setTextColor(0xFF06101C);
            ok.setClickable(true);
            FrameLayout.LayoutParams okp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
            okp.setMargins((int) (24 * d), 0, 0, (int) (48 * d));
            root.addView(ok, okp);
            TextView cancel = recLabel("✖ Cancelar", 0xFFFF5C7A);
            cancel.setTextColor(0xFF06101C);
            cancel.setClickable(true);
            FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
            cp.setMargins(0, 0, (int) (24 * d), (int) (48 * d));
            root.addView(cancel, cp);
            ok.setOnClickListener(v -> {
                if (pts.isEmpty()) Toast.makeText(this, "No tocaste ningún punto", Toast.LENGTH_SHORT).show();
                else {
                    Macros.save(this, name, pts);
                    Toast.makeText(this, "Macro «" + name + "» guardada con " + pts.size() + " puntos", Toast.LENGTH_LONG).show();
                }
                stopRecording();
            });
            cancel.setOnClickListener(v -> stopRecording());
            root.setOnTouchListener((v, ev) -> {
                if (ev.getAction() == MotionEvent.ACTION_DOWN) {
                    float x = ev.getRawX(), y = ev.getRawY();
                    pts.add(new float[]{x / m.widthPixels, y / m.heightPixels});
                    TextView dot = new TextView(this);
                    dot.setText(String.valueOf(pts.size()));
                    dot.setTextColor(0xFF06101C);
                    dot.setGravity(Gravity.CENTER);
                    GradientDrawable g = new GradientDrawable();
                    g.setShape(GradientDrawable.OVAL);
                    g.setColor(0xFF00E5FF);
                    dot.setBackground(g);
                    int sz = (int) (32 * d);
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(sz, sz, Gravity.TOP | Gravity.START);
                    lp.leftMargin = (int) x - sz / 2;
                    lp.topMargin = (int) y - sz / 2;
                    root.addView(dot, lp);
                    bar.setText("Toca los puntos en orden · " + pts.size() + " puntos");
                }
                return true;
            });
            WindowManager.LayoutParams wl = new WindowManager.LayoutParams(-1, -1,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
            try { recWm.addView(root, wl); recView = root; }
            catch (Exception e) { Toast.makeText(this, "No pude mostrar el grabador", Toast.LENGTH_LONG).show(); }
        }, delay);
    }

    /** times = 0 repite sin parar hasta que digas «para». */
    public void playMacro(final List<float[]> pts, final int times, final long gap, long startDelay) {
        h.postDelayed(() -> macroStep(pts, 0, times, gap), startDelay);
    }

    private void macroStep(final List<float[]> pts, final int i, final int times, final long gap) {
        int n = pts.size();
        if (times > 0 && i / n >= times) return;
        float[] p = pts.get(i % n);
        tap(p[0], p[1]);
        h.postDelayed(() -> macroStep(pts, i + 1, times, gap), gap);
    }
}
