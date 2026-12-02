package dev.local.cardot;

import android.animation.ValueAnimator;
import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

public class DotService extends Service {
    private WindowManager windows;
    private WindowManager.LayoutParams position;
    private View dot, menu;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ValueAnimator snap;
    private final Runnable idle = () -> closeMenu();
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            closeMenu();
        }
    };
    private int top, bottom, width, height;

    @Override
    public void onCreate() {
        super.onCreate();
        windows = (WindowManager) getSystemService(WINDOW_SERVICE);
        registerReceiver(screen, new IntentFilter(Intent.ACTION_SCREEN_OFF));
        foreground();
    }

    private void foreground() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch =
                    new NotificationChannel("entry", "悬浮快捷入口", NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(ch);
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "entry")
                                                             : new Notification.Builder(this);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), flags);
        startForeground(7,
                b.setSmallIcon(dev.local.cardot.R.drawable.ic_dot)
                        .setContentTitle(getString(R.string.app_name))
                        .setContentText("点击管理悬浮入口和常用应用")
                        .setContentIntent(pi)
                        .setOngoing(true)
                        .setPriority(Notification.PRIORITY_MIN)
                        .build());
    }

    private int systemInset(String name, int fallback) {
        int id = getResources().getIdentifier(name, "dimen", "android");
        return id == 0 ? fallback : getResources().getDimensionPixelSize(id);
    }

    private void bounds() {
        Point p = new Point();
        windows.getDefaultDisplay().getRealSize(p);
        width = p.x;
        height = p.y;
        top = systemInset("status_bar_height", Ui.px(this, 60));
        bottom = systemInset("navigation_bar_height", Ui.px(this, 200));
        // On this WM head unit the bottom navigation area is also the climate panel.
        if ("j6headunit".equals(Build.DEVICE))
            bottom = Math.max(bottom, Math.round(240 * getResources().getDisplayMetrics().density));
    }

    private WindowManager.LayoutParams params(int w, int h, boolean floating) {
        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                                               : WindowManager.LayoutParams.TYPE_PHONE;
        int flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        if (floating)
            flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        else
            flags |= WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                    | WindowManager.LayoutParams.FLAG_DIM_BEHIND;
        WindowManager.LayoutParams p =
                new WindowManager.LayoutParams(w, h, type, flags, PixelFormat.TRANSLUCENT);
        // Saved x/y and touch events use physical screen coordinates.
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.dimAmount = .38f;
        return p;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        if (!Settings.canDrawOverlays(this) || !AppPreferences.get(this).getBoolean("enabled", false)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        String action = intent == null ? "SHOW" : intent.getAction();
        if ("REFRESH".equals(action)) {
            removeDot();
            closeMenu();
        }
        showDot();
        if ("MENU".equals(action))
            showMenu();
        return START_STICKY;
    }

    private void showDot() {
        if (dot != null)
            return;
        bounds();
        int size = Ui.px(this, AppPreferences.get(this).getInt("dot", 88));
        position = params(size, size, true);
        position.x =
                clamp(AppPreferences.get(this).getInt("x", width - size - 12), 0, Math.max(0, width - size));
        position.y = clamp(AppPreferences.get(this).getInt("y", top + (height - top - bottom) / 2), top,
                Math.max(top, height - bottom - size));
        dot = new View(this) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override
            protected void onDraw(Canvas c) {
                float s = getWidth(), r = s / 2;
                paint.setColor(0xee203b46);
                c.drawCircle(r, r, r - 2, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(s * .018f);
                paint.setColor(0xff639f9b);
                c.drawCircle(r, r, r - 3, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Ui.MINT);
                float a = s * .12f;
                for (int x = -1; x <= 1; x += 2)
                    for (int y = -1; y <= 1; y += 2)
                        c.drawCircle(r + x * a, r + y * a, s * .058f, paint);
            }
        };
        dot.setContentDescription("快捷应用菜单，拖动可移动，长按进入设置");
        dot.setClickable(true);
        dot.setOnClickListener(v -> showMenu());
        dot.setOnTouchListener(new View.OnTouchListener() {
            float startX, startY;
            int initialX, initialY;
            boolean moved, longPressed;
            final Runnable longClick = () -> {
                longPressed = true;
                closeMenu();
                Ui.settings(DotService.this);
            };
            @Override
            public boolean onTouch(View v, android.view.MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        if (snap != null)
                            snap.cancel();
                        startX = e.getRawX();
                        startY = e.getRawY();
                        initialX = position.x;
                        initialY = position.y;
                        moved = false;
                        longPressed = false;
                        handler.postDelayed(longClick, 650);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - startX, dy = e.getRawY() - startY;
                        if (Math.abs(dx) + Math.abs(dy) > Ui.px(DotService.this, 10)) {
                            moved = true;
                            handler.removeCallbacks(longClick);
                        }
                        if (moved && !longPressed) {
                            closeMenu();
                            position.x = clamp(initialX + (int) dx, 0, width - position.width);
                            position.y = clamp(initialY + (int) dy, top,
                                    Math.max(top, height - bottom - position.height));
                            updateDot();
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        handler.removeCallbacks(longClick);
                        if (moved)
                            snapToEdge();
                        else if (!longPressed)
                            v.performClick();
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        handler.removeCallbacks(longClick);
                        if (moved)
                            snapToEdge();
                        return true;
                }
                return false;
            }
        });
        try {
            windows.addView(dot, position);
        } catch (Exception e) {
            dot = null;
            AppPreferences.get(this).edit().putBoolean("enabled", false).apply();
            Ui.toast(this, "悬浮窗未能显示，请检查系统授权");
            stopSelf();
        }
    }

    private int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private void updateDot() {
        if (dot != null)
            try {
                windows.updateViewLayout(dot, position);
            } catch (Exception ignored) {
            }
    }

    private void snapToEdge() {
        int target = position.x + position.width / 2 < width / 2 ? Ui.px(this, 8)
                                                                 : width - position.width - Ui.px(this, 8);
        snap = ValueAnimator.ofInt(position.x, Math.max(0, target));
        snap.setDuration(180);
        snap.addUpdateListener(a -> {
            position.x = (int) a.getAnimatedValue();
            updateDot();
            AppPreferences.get(this).edit().putInt("x", position.x).putInt("y", position.y).apply();
        });
        snap.start();
    }

    private void showMenu() {
        if (menu != null) {
            closeMenu();
            return;
        }
        bounds();
        LinearLayout panel = new LinearLayout(this) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_OUTSIDE) {
                    closeMenu();
                    return true;
                }
                handler.removeCallbacks(idle);
                handler.postDelayed(idle, 30000);
                return super.dispatchTouchEvent(e);
            }
            @Override
            public boolean dispatchKeyEvent(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                    if (e.getAction() == KeyEvent.ACTION_UP)
                        closeMenu();
                    return true;
                }
                return super.dispatchKeyEvent(e);
            }
        };
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(Ui.px(this, 28), Ui.px(this, 28), Ui.px(this, 28), Ui.px(this, 28));
        panel.setBackground(Ui.outline(Ui.CARD, 28, this));
        LinearLayout header = Ui.row(this);
        Ui.weighted(header, Ui.text(this, "常用应用", 36, Ui.TEXT, true), 0);
        header.addView(Ui.button(this, "设置", false, () -> {
            closeMenu();
            Ui.settings(this);
        }));
        panel.addView(header);
        Ui.gap(panel, 12);
        panel.addView(Ui.text(this, "选择应用，立即切换", 23, Ui.MUTED, false));
        Ui.gap(panel, 24);
        List<AppCatalog.App> apps = AppCatalog.favorites(this);
        LinearLayout grid = Ui.column(this);
        int columns = width >= Ui.px(this, 700) ? 3 : 2;
        if (apps.isEmpty())
            grid.addView(Ui.text(this, "还没有快捷应用，请到设置中添加。", 26, Ui.MUTED, false));
        for (int i = 0; i < apps.size(); i += columns) {
            LinearLayout row = Ui.row(this);
            row.setGravity(Gravity.TOP);
            for (int col = 0; col < columns; col++) {
                int index = i + col;
                if (index >= apps.size()) {
                    Ui.weighted(row, new View(this), col == 0 ? 0 : 14);
                    continue;
                }
                AppCatalog.App app = apps.get(index);
                LinearLayout tile = Ui.column(this);
                tile.setGravity(Gravity.CENTER);
                tile.setPadding(Ui.px(this, 10), Ui.px(this, 20), Ui.px(this, 10), Ui.px(this, 20));
                tile.setBackground(Ui.bg(0xff2a3d4b, 20, this));
                ImageView image = new ImageView(this);
                image.setImageDrawable(app.icon);
                tile.addView(image, new LinearLayout.LayoutParams(Ui.px(this, 68), Ui.px(this, 68)));
                Ui.gap(tile, 14);
                TextView label = Ui.text(this, app.name, 27, Ui.TEXT, true);
                label.setGravity(Gravity.CENTER);
                label.setMaxLines(2);
                label.setEllipsize(android.text.TextUtils.TruncateAt.END);
                tile.addView(label, new LinearLayout.LayoutParams(-1, Ui.px(this, 68)));
                tile.setContentDescription("打开" + app.name);
                tile.setClickable(true);
                tile.setOnClickListener(v -> {
                    closeMenu();
                    Ui.launch(this, app.key);
                });
                Ui.weighted(row, tile, col == 0 ? 0 : 14);
            }
            grid.addView(row);
            Ui.gap(grid, 14);
        }
        int maxPanel = Math.max(Ui.px(this, 300), height - top - bottom - Ui.px(this, 48));
        int maxGrid = Math.max(Ui.px(this, 100), maxPanel - Ui.px(this, 300));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(grid);
        int rowCount = (apps.size() + columns - 1) / columns;
        int gridHeight = Math.min(maxGrid, Ui.px(this, Math.max(100, rowCount * 204)));
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, gridHeight));
        Ui.gap(panel, 18);
        LinearLayout footer = Ui.row(this);
        Ui.weighted(footer, Ui.button(this, "回到桌面", true, () -> {
            closeMenu();
            Ui.home(this);
        }), 0);
        Ui.weighted(footer, Ui.button(this, "收起菜单", false, () -> closeMenu()), 14);
        panel.addView(footer);
        int panelWidth = Math.min(width - Ui.px(this, 48), Ui.px(this, 900));
        WindowManager.LayoutParams p = params(panelWidth, ViewGroup.LayoutParams.WRAP_CONTENT, false);
        panel.measure(View.MeasureSpec.makeMeasureSpec(panelWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(maxPanel, View.MeasureSpec.AT_MOST));
        p.x = (width - panelWidth) / 2;
        p.y = top + Math.max(Ui.px(this, 16), (height - top - bottom - panel.getMeasuredHeight()) / 2);
        try {
            windows.addView(panel, p);
            menu = panel;
            handler.postDelayed(idle, 30000);
        } catch (Exception e) {
            Ui.toast(this, "无法显示菜单，请检查悬浮窗权限");
        }
    }

    private void closeMenu() {
        handler.removeCallbacks(idle);
        if (menu != null) {
            try {
                windows.removeView(menu);
            } catch (Exception ignored) {
            }
            menu = null;
        }
    }

    private void removeDot() {
        if (snap != null)
            snap.cancel();
        if (dot != null) {
            try {
                windows.removeView(dot);
            } catch (Exception ignored) {
            }
            dot = null;
        }
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        closeMenu();
        removeDot();
        showDot();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        closeMenu();
        removeDot();
        try {
            unregisterReceiver(screen);
        } catch (Exception ignored) {
        }
        stopForeground(true);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }
}
