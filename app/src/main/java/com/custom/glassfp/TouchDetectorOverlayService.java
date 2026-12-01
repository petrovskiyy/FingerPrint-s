package com.custom.glassfp;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.app.WallpaperManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.hardware.camera2.CameraManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TouchDetectorOverlayService extends AccessibilityService {

    public static final int SCANNER_OPTICAL = 0;
    public static final int SCANNER_ULTRASONIC = 1;

    private static final long WALLPAPER_SYNC_MS = 60_000L;
    private static final long TOUCH_COOLDOWN_MS = 650L;
    private static final long TOUCH_VALID_WINDOW_MS = 3_000L;
    private static final long LOCKSCREEN_TIMEOUT_MS = 1_800L;

    private WindowManager wm;
    private KeyguardManager km;
    private PowerManager pm;
    private CameraManager camMgr;

    private LiquidDropView dropView;
    private View touchWatcher;
    private WindowManager.LayoutParams dropParams;

    private boolean isAttached = false;
    private boolean prevLocked = true;
    private boolean animActive = false;
    private boolean unlockHandled = false;
    private boolean blockedByNonFp = false;
    private boolean scannerTouched = false;

    private long lastTouchMs = 0L;
    private long lastAnimMs = 0L;

    private Bitmap wallpaperCache;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService bgPool = Executors.newSingleThreadExecutor();

    private final Runnable lockscreenTimeoutRunnable = () -> {
        if (isLocked() && (dropView == null || !dropView.isRunning())) {
            destroyOverlay();
        }
    };

    private final CameraManager.AvailabilityCallback cameraAvailabilityCallback =
        new CameraManager.AvailabilityCallback() {
            @Override
            public void onCameraAvailable(String cameraId) {
            }
        };

    private final Runnable wallpaperSyncRunnable = new Runnable() {
        @Override
        public void run() {
            syncWallpaper();
            uiHandler.postDelayed(this, WALLPAPER_SYNC_MS);
        }
    };

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            switch (intent.getAction()) {
                case Intent.ACTION_WALLPAPER_CHANGED:
                    syncWallpaper();
                    break;
                case Intent.ACTION_SCREEN_ON:
                    resetState(isLocked());
                    if (prevLocked) {
                        mountTouchWatcher();
                    } else {
                        unmountTouchWatcher();
                        destroyOverlay();
                    }
                    syncWallpaper();
                    break;
                case Intent.ACTION_SCREEN_OFF:
                    resetState(true);
                    uiHandler.removeCallbacks(lockscreenTimeoutRunnable);
                    unmountTouchWatcher();
                    destroyOverlay();
                    break;
                case Intent.ACTION_USER_PRESENT:
                    onUnlocked();
                    break;
            }
        }
    };

    private void resetState(boolean locked) {
        prevLocked = locked;
        animActive = false;
        unlockHandled = false;
        blockedByNonFp = false;
        scannerTouched = false;
        lastTouchMs = 0L;
        lastAnimMs = 0L;
    }

    @Override
    public void onServiceConnected() {
        super.onServiceConnected();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        pm = (PowerManager) getSystemService(POWER_SERVICE);
        camMgr = (CameraManager) getSystemService(Context.CAMERA_SERVICE);

        if (camMgr != null) {
            try {
                camMgr.registerAvailabilityCallback(cameraAvailabilityCallback, uiHandler);
            } catch (Throwable ignored) {}
        }

        loadWallpaperFromDisk();
        syncWallpaper();

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_WALLPAPER_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(receiver, filter);
        }

        uiHandler.removeCallbacks(wallpaperSyncRunnable);
        uiHandler.postDelayed(wallpaperSyncRunnable, WALLPAPER_SYNC_MS);

        resetState(isLocked());
        if (prevLocked) {
            mountTouchWatcher();
        }
    }

    private boolean isScreenOn() {
        return pm == null || pm.isInteractive();
    }

    private boolean isLocked() {
        return km != null && km.isKeyguardLocked();
    }

    private boolean isNearScanner(MotionEvent ev) {
        float x = (ev.getRawX() != 0f) ? ev.getRawX() : ev.getX();
        float y = (ev.getRawY() != 0f) ? ev.getRawY() : ev.getY();
        if (x <= 0f && y <= 0f) {
            return true;
        }
        SharedPreferences sp = getSharedPreferences("fp_prefs", MODE_PRIVATE);
        int cx = sp.getInt("pos_x", 540);
        int cy = sp.getInt("pos_y", 1750);
        int legacySize = sp.getInt("size", 260);
        int iconSize = sp.getInt("icon_size", legacySize);
        float radius = Math.max(260f, iconSize * 1.45f);
        return Math.hypot(x - cx, y - cy) <= radius;
    }

    private void mountTouchWatcher() {
        if (touchWatcher != null || !isLocked() || !isScreenOn()) return;
        try {
            touchWatcher = new View(this);
            touchWatcher.setOnTouchListener((v, ev) -> {
                int action = ev.getActionMasked();
                if (action == MotionEvent.ACTION_OUTSIDE || action == MotionEvent.ACTION_DOWN) {
                    if (!isLocked() || !isScreenOn() || blockedByNonFp) return false;
                    if (!isNearScanner(ev)) return false;

                    scannerTouched = true;
                    lastTouchMs = SystemClock.uptimeMillis();
                    uiHandler.post(this::onLockscreenTouch);
                }
                return false;
            });

            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                1, 1,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL |
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH |
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED |
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN |
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            );
            params.gravity = Gravity.TOP | Gravity.START;
            params.x = 0;
            params.y = 0;

            wm.addView(touchWatcher, params);
        } catch (Throwable t) {
            touchWatcher = null;
        }
    }

    private void unmountTouchWatcher() {
        if (touchWatcher != null) {
            try {
                wm.removeViewImmediate(touchWatcher);
            } catch (Throwable ignored) {}
            touchWatcher = null;
        }
    }

    private void onLockscreenTouch() {
        long now = SystemClock.uptimeMillis();
        if (!isScreenOn() || !isLocked() || blockedByNonFp) {
            destroyOverlay();
            return;
        }
        if (animActive && isAttached && dropView != null && dropView.isRunning()) {
            return;
        }
        if (lastAnimMs > 0L && (now - lastAnimMs) < TOUCH_COOLDOWN_MS) {
            return;
        }

        uiHandler.removeCallbacks(lockscreenTimeoutRunnable);
        uiHandler.postDelayed(lockscreenTimeoutRunnable, LOCKSCREEN_TIMEOUT_MS);
        playAnimation(true);
    }

    private void onUnlocked() {
        if (unlockHandled) return;
        unlockHandled = true;
        prevLocked = false;
        unmountTouchWatcher();
        uiHandler.removeCallbacks(lockscreenTimeoutRunnable);

        if (blockedByNonFp) {
            destroyOverlay();
            return;
        }

        if (isAttached && dropView != null && dropView.isRunning()) {
            dropView.onUnlockTransition();
            return;
        }

        long now = SystemClock.uptimeMillis();
        boolean recentTouch = scannerTouched || (lastTouchMs > 0L && (now - lastTouchMs) <= TOUCH_VALID_WINDOW_MS);
        SharedPreferences sp = getSharedPreferences("fp_prefs", MODE_PRIVATE);
        int scannerType = sp.getInt("scanner_type", SCANNER_ULTRASONIC);

        if (scannerType == SCANNER_ULTRASONIC && recentTouch && !animActive) {
            playAnimation(false);
            return;
        }

        destroyOverlay();
    }

    private void detectNonFingerprintEvent(AccessibilityEvent event) {
        CharSequence pkgCs = event.getPackageName();
        String pkg = (pkgCs != null) ? pkgCs.toString().toLowerCase(Locale.ROOT) : "";
        if (pkg.contains("camera") || pkg.contains("com.google.android.googlecamera")) {
            blockedByNonFp = true;
            if (animActive) destroyOverlay();
            return;
        }

        int type = event.getEventType();
        String cls = event.getClassName() != null ? event.getClassName().toString().toLowerCase(Locale.ROOT) : "";
        String desc = event.getContentDescription() != null ? event.getContentDescription().toString().toLowerCase(Locale.ROOT) : "";

        StringBuilder sb = new StringBuilder();
        List<CharSequence> texts = event.getText();
        if (texts != null) {
            for (CharSequence cs : texts) {
                if (cs != null) sb.append(cs.toString().toLowerCase(Locale.ROOT)).append(' ');
            }
        }
        String txt = sb.toString();

        boolean isPinOrPassword = cls.contains("pin") || cls.contains("password") || cls.contains("pattern")
            || cls.contains("numpad") || cls.contains("bouncer") || cls.contains("securitycontainer")
            || cls.contains("lockpattern") || cls.contains("edittext")
            || desc.contains("pin") || desc.contains("digit") || desc.contains("password")
            || desc.contains("пароль") || desc.contains("пин") || desc.contains("графическ")
            || desc.contains("delete") || desc.contains("стереть")
            || txt.contains("pin") || txt.contains("password") || txt.contains("пароль")
            || txt.contains("пин") || txt.contains("графическ");

        boolean isFace = cls.contains("face") || desc.contains("face") || desc.contains("лиц")
            || txt.contains("face") || txt.contains("лиц");

        if (type == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED || isPinOrPassword || isFace) {
            blockedByNonFp = true;
            if (animActive) destroyOverlay();
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!isScreenOn()) {
            if (!animActive) destroyOverlay();
            return;
        }
        if (event == null) return;

        boolean lockedNow = isLocked();
        if (lockedNow) {
            detectNonFingerprintEvent(event);
            if (blockedByNonFp) {
                return;
            }
            if (touchWatcher == null && !animActive) {
                mountTouchWatcher();
            }

            int type = event.getEventType();
            String cls = event.getClassName() != null ? event.getClassName().toString().toLowerCase(Locale.ROOT) : "";
            String desc = event.getContentDescription() != null ? event.getContentDescription().toString().toLowerCase(Locale.ROOT) : "";
            boolean isFpView = cls.contains("fingerprint") || cls.contains("udfps") || cls.contains("gxzw")
                || desc.contains("fingerprint") || desc.contains("отпечат");

            if (isFpView && (type == AccessibilityEvent.TYPE_VIEW_CLICKED
                || type == AccessibilityEvent.TYPE_VIEW_SELECTED
                || type == AccessibilityEvent.TYPE_VIEW_FOCUSED)) {
                scannerTouched = true;
                lastTouchMs = SystemClock.uptimeMillis();
                onLockscreenTouch();
            }
        }

        if (prevLocked && !lockedNow) {
            onUnlocked();
            return;
        }
        prevLocked = lockedNow;

        if (lockedNow && isAttached && !animActive && dropView != null) {
            dropView.refreshThemeColors();
        }
    }

    private void playAnimation(boolean requireLocked) {
        if (!isScreenOn()) return;
        if (requireLocked && !isLocked()) return;
        if (blockedByNonFp) return;

        lastAnimMs = SystemClock.uptimeMillis();
        animActive = true;

        if (isAttached && dropView != null) {
            dropView.triggerDrop(this::onAnimationDone);
            return;
        }

        SharedPreferences prefs = getSharedPreferences("fp_prefs", MODE_PRIVATE);
        int scannerType = prefs.getInt("scanner_type", SCANNER_ULTRASONIC);
        int speedPct = Math.max(50, Math.min(200, prefs.getInt("anim_speed_pct", 100)));
        float baseSpeed = speedPct / 100f;
        float speed = (scannerType == SCANNER_OPTICAL)
            ? Math.max(0.5f, baseSpeed * 0.92f)
            : Math.min(2.5f, baseSpeed * 1.15f);

        int cx = prefs.getInt("pos_x", 540);
        int cy = prefs.getInt("pos_y", 1750);
        int legacySize = prefs.getInt("size", 260);
        int iconSize = prefs.getInt("icon_size", legacySize);
        int effectSize = prefs.getInt("effect_size", legacySize);
        int mode = prefs.getInt("anim_mode", LiquidDropView.MODE_EMOJI);
        int trail = prefs.getInt("emoji_trail", LiquidDropView.EMOJI_TRAIL_FAN);
        int iconType = prefs.getInt("icon_type", LiquidDropView.ICON_NONE);
        String symbol = prefs.getString("custom_symbol", "FP");
        String emojiSet = prefs.getString("emoji_burst_set", LiquidDropView.DEFAULT_EMOJI_SET);

        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        int screenW = dm.widthPixels;
        int screenH = dm.heightPixels;

        int maxDia = Math.max(iconSize, effectSize);
        boolean fullscreen = (mode == LiquidDropView.MODE_FULLSCREEN);
        int boxW = fullscreen ? screenW : Math.round(maxDia * 3.7f);
        int boxH = fullscreen ? screenH : Math.round(maxDia * 3.7f);
        int left = fullscreen ? 0 : (cx - boxW / 2);
        int top = fullscreen ? 0 : (cy - boxH / 2);
        float localCx = fullscreen ? cx : (boxW / 2f);
        float localCy = fullscreen ? cy : (boxH / 2f);

        dropView = new LiquidDropView(this);
        dropView.setPreviewMode(false);
        dropView.setAnimMode(mode);
        dropView.setEmojiTrail(trail);
        dropView.setEmojiBurstSet(emojiSet);
        dropView.setAnimSpeedMultiplier(speed);
        dropView.setGeometry(localCx, localCy, iconSize, effectSize);

        File gifFile = new File(getFilesDir(), "custom_fp_icon.gif");
        dropView.setCustomIcon(iconType, symbol, gifFile);
        dropView.refreshThemeColors();

        if (wallpaperCache != null && !wallpaperCache.isRecycled()) {
            dropView.setBackground(wallpaperCache, screenW, screenH, left, top);
        }

        dropParams = new WindowManager.LayoutParams(
            boxW,
            boxH,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE |
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED |
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN |
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        );
        dropParams.gravity = Gravity.TOP | Gravity.START;
        dropParams.x = left;
        dropParams.y = top;

        try {
            wm.addView(dropView, dropParams);
            isAttached = true;
            dropView.triggerDrop(this::onAnimationDone);
        } catch (Throwable t) {
            animActive = false;
            t.printStackTrace();
        }
    }

    private void onAnimationDone() {
        uiHandler.post(this::destroyOverlay);
    }

    private void destroyOverlay() {
        animActive = false;
        uiHandler.removeCallbacks(lockscreenTimeoutRunnable);
        if (!isLocked()) {
            unmountTouchWatcher();
        }
        if (dropView != null) {
            dropView.cancelRevealAnimation();
            dropView.setAlpha(0f);
            dropView.setVisibility(View.GONE);
            if (isAttached) {
                try { wm.removeViewImmediate(dropView); } catch (Throwable ignored) {}
            }
            dropView = null;
            dropParams = null;
            isAttached = false;
        }
    }

    private void loadWallpaperFromDisk() {
        bgPool.execute(() -> {
            try {
                File wpFile = new File(getFilesDir(), "wallpaper_source.png");
                if (!wpFile.exists()) return;
                DisplayMetrics dm = new DisplayMetrics();
                wm.getDefaultDisplay().getRealMetrics(dm);
                int maxW = dm.widthPixels;
                int maxH = dm.heightPixels;

                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(wpFile.getAbsolutePath(), opts);
                if (opts.outWidth <= 0 || opts.outHeight <= 0) return;

                int sample = 1;
                while ((opts.outWidth / sample) > maxW * 1.25f || (opts.outHeight / sample) > maxH * 1.25f) {
                    sample *= 2;
                }
                opts.inSampleSize = Math.max(1, sample);
                opts.inJustDecodeBounds = false;
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;

                Bitmap decoded = BitmapFactory.decodeFile(wpFile.getAbsolutePath(), opts);
                if (decoded == null) return;

                float scale = Math.max((float) maxW / decoded.getWidth(), (float) maxH / decoded.getHeight());
                int tw = Math.max(1, Math.round(decoded.getWidth() * scale));
                int th = Math.max(1, Math.round(decoded.getHeight() * scale));
                if (tw != decoded.getWidth() || th != decoded.getHeight()) {
                    Bitmap scaled = Bitmap.createScaledBitmap(decoded, tw, th, true);
                    if (scaled != decoded) {
                        decoded.recycle();
                        decoded = scaled;
                    }
                }
                final Bitmap ready = decoded;
                uiHandler.post(() -> {
                    Bitmap old = wallpaperCache;
                    wallpaperCache = ready;
                    refreshWallpaperOnView();
                    if (old != null && old != ready && !old.isRecycled()) {
                        old.recycle();
                    }
                });
            } catch (Throwable ignored) {}
        });
    }

    @SuppressWarnings("MissingPermission")
    private void syncWallpaper() {
        SharedPreferences prefs = getSharedPreferences("fp_prefs", MODE_PRIVATE);
        if (prefs.getBoolean("has_custom_wallpaper", false)) {
            loadWallpaperFromDisk();
            return;
        }
        bgPool.execute(() -> {
            try {
                WallpaperManager wpm = WallpaperManager.getInstance(TouchDetectorOverlayService.this);
                Drawable d = wpm.getDrawable();
                if (d != null) {
                    DisplayMetrics dm = new DisplayMetrics();
                    wm.getDefaultDisplay().getRealMetrics(dm);
                    int w = dm.widthPixels;
                    int h = dm.heightPixels;
                    Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    Canvas c = new Canvas(bmp);
                    d.setBounds(0, 0, w, h);
                    d.draw(c);

                    File outFile = new File(getFilesDir(), "wallpaper_source.png");
                    try (FileOutputStream fos = new FileOutputStream(outFile)) {
                        bmp.compress(Bitmap.CompressFormat.JPEG, 90, fos);
                    }
                    final Bitmap ready = bmp;
                    uiHandler.post(() -> {
                        Bitmap old = wallpaperCache;
                        wallpaperCache = ready;
                        refreshWallpaperOnView();
                        if (old != null && old != ready && !old.isRecycled()) {
                            old.recycle();
                        }
                    });
                }
            } catch (Throwable ignored) {}
        });
    }

    private void refreshWallpaperOnView() {
        if (isAttached && dropView != null && dropParams != null && wallpaperCache != null && !wallpaperCache.isRecycled()) {
            DisplayMetrics dm = new DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(dm);
            dropView.setBackground(wallpaperCache, dm.widthPixels, dm.heightPixels, dropParams.x, dropParams.y);
            dropView.invalidate();
        }
    }

    @Override
    public void onInterrupt() {
        destroyOverlay();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        uiHandler.removeCallbacksAndMessages(null);
        bgPool.shutdown();
        unmountTouchWatcher();
        if (camMgr != null) {
            try {
                camMgr.unregisterAvailabilityCallback(cameraAvailabilityCallback);
            } catch (Throwable ignored) {}
        }
        try { unregisterReceiver(receiver); } catch (Throwable ignored) {}
        destroyOverlay();
    }
}