package dev.local.cardot;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import dev.local.cardot.adb.AdbDiagnostics;
import dev.local.cardot.adb.RemoteAdb;
import java.util.*;

public class MainActivity extends Activity {
    private LinearLayout body;
    private String page = "home";
    private LinkedHashSet<String> pending;
    private TextView remoteAdbResult;
    private TextView remoteAdbButton;
    private TextView checkAdbButton;
    private boolean startingRemoteAdb;
    private boolean checkingAdb;
    private boolean autoDiagnosticPending;
    private boolean allowUnauthenticated;
    private String remoteAdbMessage = "Wi-Fi · TCP 5555";

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        render();
    }

    @Override
    public void onNewIntent(Intent i) {
        super.onNewIntent(i);
        page = "home";
        render();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (page.equals("home"))
            render();
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        render();
    }

    @Override
    public void onBackPressed() {
        if (!page.equals("home")) {
            page = "home";
            render();
        } else
            super.onBackPressed();
    }

    private void render() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setBackgroundColor(Ui.BG);
        body = Ui.column(this);
        int p = Ui.px(this, 36);
        body.setPadding(p, p, p, Ui.px(this, 40));
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        setContentView(scroll);
        if (page.equals("apps"))
            picker();
        else if (page.equals("adb"))
            adbPage();
        else
            dashboard();
    }

    private void heading(String eyebrow, String title, String subtitle) {
        LinearLayout top = Ui.row(this);
        Ui.weighted(top, Ui.text(this, eyebrow, 19, Ui.MINT, true), 0);
        TextView badge = Ui.text(
                this, getString(R.string.version_badge, BuildConfig.VERSION_NAME), 18, Ui.MUTED, true);
        top.addView(badge);
        body.addView(top);
        Ui.gap(body, 20);
        body.addView(Ui.text(this, title, 46, Ui.TEXT, true));
        Ui.gap(body, 14);
        TextView sub = Ui.text(this, subtitle, 24, Ui.MUTED, false);
        sub.setLineSpacing(Ui.px(this, 6), 1);
        body.addView(sub);
        Ui.gap(body, 32);
    }

    private void dashboard() {
        heading("CAR DOT    /    车机快捷入口", "常用应用，一触即达", "大屏显示 · 随手拖动 · 自动吸边");
        boolean permission = Settings.canDrawOverlays(this),
                enabled = AppPreferences.get(this).getBoolean("enabled", false);
        LinearLayout hero = Ui.card(this);
        TextView state = Ui.text(this, permission && enabled ? "●  悬浮入口已开启" : "○  悬浮入口未开启", 32,
                permission && enabled ? Ui.MINT : Ui.TEXT, true);
        hero.addView(state);
        Ui.gap(hero, 16);
        hero.addView(Ui.text(this, "点击打开菜单，拖动调整位置，长按进入设置。", 23, Ui.MUTED, false));
        Ui.gap(hero, 28);
        LinearLayout actions = Ui.row(this);
        Ui.weighted(actions,
                Ui.button(this,
                        permission && enabled ? "预览应用菜单"
                                : permission  ? "开启悬浮入口"
                                              : "授权并开启",
                        true, () -> enable(true)),
                0);
        if (enabled)
            Ui.weighted(actions, Ui.button(this, "关闭入口", false, () -> {
                AppPreferences.get(this).edit().putBoolean("enabled", false).apply();
                stopService(new Intent(this, DotService.class));
                render();
            }), 14);
        hero.addView(actions);
        body.addView(hero);
        Ui.gap(body, 26);

        LinearLayout shortcuts = Ui.row(this);
        Ui.weighted(shortcuts,
                shortcut("应用管理", AppCatalog.favorites(this).size() + " 个常用应用", "选择应用  →", () -> {
                    pending = AppCatalog.selected(this);
                    page = "apps";
                    render();
                }), 0);
        Ui.weighted(shortcuts,
                shortcut("远程 ADB", "开启调试 · 环境自检", "进入设置  →", () -> {
                    page = "adb";
                    autoDiagnosticPending = true;
                    render();
                }), 20);
        body.addView(shortcuts);
        Ui.gap(body, 30);

        LinearLayout sizes = Ui.card(this);
        sizes.addView(Ui.text(this, "显示大小", 30, Ui.TEXT, true));
        Ui.gap(sizes, 12);
        sizes.addView(Ui.text(this, "同时调整文字、菜单和触控区域", 23, Ui.MUTED, false));
        Ui.gap(sizes, 22);
        LinearLayout options = Ui.row(this);
        float[] values = {1f, 1.15f, 1.3f};
        String[] labels = {"标准", "大号", "超大"};
        for (int n = 0; n < values.length; n++) {
            final float v = values[n];
            boolean active = Math.abs(AppPreferences.scale(this) - v) < .01;
            Ui.weighted(options, Ui.button(this, labels[n], active, () -> {
                AppPreferences.get(this).edit().putFloat("scale", v).apply();
                refreshOverlay();
                render();
            }), n == 0 ? 0 : 12);
        }
        sizes.addView(options);
        Ui.gap(sizes, 24);
        TextView dotLabel = Ui.text(this, "圆点大小", 26, Ui.TEXT, true);
        sizes.addView(dotLabel);
        Ui.gap(sizes, 14);
        LinearLayout dots = Ui.row(this);
        int[] pixels = {72, 88, 104};
        String[] names = {"小", "中", "大"};
        for (int n = 0; n < 3; n++) {
            final int value = pixels[n];
            Ui.weighted(dots,
                    Ui.button(this, names[n], AppPreferences.get(this).getInt("dot", 88) == value, () -> {
                        AppPreferences.get(this).edit().putInt("dot", value).apply();
                        refreshOverlay();
                        render();
                    }), n == 0 ? 0 : 12);
        }
        sizes.addView(dots);
        body.addView(sizes);
        Ui.gap(body, 24);

        LinearLayout startup = Ui.card(this);
        Switch toggle = new Switch(this);
        toggle.setText("开机恢复悬浮入口");
        toggle.setTextSize(27 * AppPreferences.scale(this));
        toggle.setTextColor(Ui.TEXT);
        toggle.setMinHeight(Ui.px(this, 80));
        toggle.setChecked(AppPreferences.get(this).getBoolean("boot", true));
        toggle.setOnCheckedChangeListener(
                (b, on) -> AppPreferences.get(this).edit().putBoolean("boot", on).apply());
        startup.addView(toggle);
        startup.addView(Ui.text(this, "仅在入口已开启且获得悬浮窗权限时恢复", 21, Ui.MUTED, false));
        body.addView(startup);
        Ui.gap(body, 26);
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        body.addView(Ui.text(this,
                "Android " + Build.VERSION.RELEASE + "  ·  " + m.widthPixels + " × " + m.heightPixels
                        + "  ·  " + m.densityDpi + " DPI",
                19, Ui.MUTED, false));
    }

    private LinearLayout shortcut(String title, String detail, String action, Runnable click) {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, title, 32, Ui.TEXT, true));
        Ui.gap(card, 12);
        card.addView(Ui.text(this, detail, 23, Ui.MUTED, false));
        Ui.gap(card, 24);
        card.addView(Ui.button(this, action, false, click));
        return card;
    }

    private void refreshOverlay() {
        if (AppPreferences.get(this).getBoolean("enabled", false) && Settings.canDrawOverlays(this))
            Ui.service(this, "REFRESH");
    }

    private void enable(boolean preview) {
        if (!Settings.canDrawOverlays(this)) {
            AppPreferences.get(this).edit().putBoolean("permission_pending", true).apply();
            try {
                startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                               Uri.parse("package:" + getPackageName())),
                        10);
            } catch (Exception e) {
                Ui.toast(this, "请在系统设置中允许本应用显示悬浮窗");
            }
            return;
        }
        AppPreferences.get(this).edit().putBoolean("enabled", true).apply();
        Ui.service(this, preview ? "MENU" : "SHOW");
        render();
    }

    @Override
    protected void onActivityResult(int r, int c, Intent d) {
        super.onActivityResult(r, c, d);
        if (r == 10 && Settings.canDrawOverlays(this))
            enable(false);
    }

    private void picker() {
        if (pending == null)
            pending = AppCatalog.selected(this);
        heading("APPLICATIONS    /    常用应用", "选择快捷应用", "勾选后保存，悬浮菜单按选择顺序显示。");
        LinearLayout controls = Ui.row(this);
        Ui.weighted(controls, Ui.button(this, "取消", false, () -> {
            pending = null;
            page = "home";
            render();
        }), 0);
        Ui.weighted(controls, Ui.button(this, "保存选择", true, () -> {
            AppCatalog.saveSelection(this, pending);
            refreshOverlay();
            page = "home";
            render();
        }), 16);
        body.addView(controls);
        Ui.gap(body, 24);
        for (AppCatalog.App app : AppCatalog.installed(this)) {
            LinearLayout row = Ui.row(this);
            row.setPadding(Ui.px(this, 22), Ui.px(this, 18), Ui.px(this, 22), Ui.px(this, 18));
            row.setBackground(Ui.outline(Ui.CARD, 18, this));
            ImageView icon = new ImageView(this);
            icon.setImageDrawable(app.icon);
            row.addView(icon, new LinearLayout.LayoutParams(Ui.px(this, 60), Ui.px(this, 60)));
            LinearLayout words = Ui.column(this);
            words.addView(Ui.text(this, app.name, 28, Ui.TEXT, true));
            Ui.gap(words, 8);
            TextView pkg = Ui.text(this, app.key.split("/")[0], 17, Ui.MUTED, false);
            pkg.setSingleLine(true);
            pkg.setEllipsize(android.text.TextUtils.TruncateAt.END);
            words.addView(pkg);
            Ui.weighted(row, words, 22);
            CheckBox cb = new CheckBox(this);
            cb.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.MINT));
            cb.setChecked(pending.contains(app.key));
            cb.setContentDescription("选择" + app.name);
            cb.setMinWidth(Ui.px(this, 80));
            cb.setMinHeight(Ui.px(this, 80));
            cb.setOnCheckedChangeListener((b, on) -> {
                if (on)
                    pending.add(app.key);
                else
                    pending.remove(app.key);
            });
            row.addView(cb);
            row.setOnClickListener(v -> cb.setChecked(!cb.isChecked()));
            body.addView(row);
            Ui.gap(body, 12);
        }
    }

    private void adbPage() {
        heading("REMOTE ADB    /    调试管理", "远程 ADB", "查看连接信息、开启调试端口，或检查设备是否具备开启条件。");
        LinearLayout nav = Ui.row(this);
        Ui.weighted(nav, Ui.button(this, "←  返回", false, () -> {
            page = "home";
            render();
        }), 0);
        Ui.weighted(nav, Ui.button(this, "刷新状态", false, this::checkEnvironment), 12);
        body.addView(nav);
        Ui.gap(body, 26);

        LinearLayout status = Ui.card(this);
        status.addView(Ui.text(this, "连接信息", 30, Ui.TEXT, true));
        Ui.gap(status, 14);
        remoteAdbResult = Ui.text(this, remoteAdbMessage, 23, Ui.MUTED, false);
        remoteAdbResult.setTextIsSelectable(true);
        status.addView(remoteAdbResult);
        Ui.gap(status, 14);
        status.addView(Ui.text(this,
                "自检会列出系统属性、su 权限、SELinux 上下文与端口状态。",
                20, Ui.MUTED, false));
        body.addView(status);
        Ui.gap(body, 24);

        LinearLayout control = Ui.card(this);
        control.addView(Ui.text(this, "开启选项", 30, Ui.TEXT, true));
        Ui.gap(control, 12);
        control.addView(Ui.text(this, "仅在可信网络开启；无密钥认证意味着同网段设备可直接连接。",
                22, Ui.MUTED, false));
        Ui.gap(control, 16);
        CheckBox insecure = new CheckBox(this);
        insecure.setText("允许无密钥认证（仅可信网络）");
        insecure.setTextSize(21 * AppPreferences.scale(this));
        insecure.setTextColor(Ui.MUTED);
        insecure.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.MINT));
        insecure.setMinHeight(Ui.px(this, 72));
        insecure.setChecked(allowUnauthenticated);
        insecure.setOnCheckedChangeListener((b, on) -> allowUnauthenticated = on);
        control.addView(insecure);
        Ui.gap(control, 14);

        LinearLayout actions = Ui.row(this);
        Ui.weighted(actions, Ui.button(this, "开启远程 ADB", true, this::startRemoteAdb), 0);
        Ui.weighted(actions, Ui.button(this, "环境自检", false, this::checkEnvironment), 12);
        control.addView(actions);
        remoteAdbButton = (TextView) actions.getChildAt(0);
        checkAdbButton = (TextView) actions.getChildAt(1);
        boolean busy = startingRemoteAdb || checkingAdb;
        remoteAdbButton.setEnabled(!busy);
        checkAdbButton.setEnabled(!busy);
        body.addView(control);

        Ui.gap(body, 28);
        body.addView(Ui.text(this,
                "连接命令：adb connect <车机 IP>:5555", 20, Ui.MUTED, false));

        if (autoDiagnosticPending) {
            autoDiagnosticPending = false;
            checkEnvironment();
        }
    }

    private void startRemoteAdb() {
        if (startingRemoteAdb || checkingAdb)
            return;
        startingRemoteAdb = true;
        remoteAdbButton.setEnabled(false);
        checkAdbButton.setEnabled(false);
        remoteAdbMessage = "正在请求开启…";
        remoteAdbResult.setText(remoteAdbMessage);
        final boolean insecure = allowUnauthenticated;
        new Thread(() -> {
            String message = RemoteAdb.enable(getApplicationContext(), insecure);
            runOnUiThread(() -> {
                startingRemoteAdb = false;
                remoteAdbMessage = message;
                if (!isDestroyed()) render();
            });
        }, "cardot-enable-adb").start();
    }

    private void checkEnvironment() {
        if (startingRemoteAdb || checkingAdb)
            return;
        checkingAdb = true;
        if (remoteAdbButton != null) remoteAdbButton.setEnabled(false);
        if (checkAdbButton != null) checkAdbButton.setEnabled(false);
        remoteAdbMessage = "正在读取设备环境…";
        remoteAdbResult.setText(remoteAdbMessage);
        new Thread(() -> {
            String report = AdbDiagnostics.report();
            runOnUiThread(() -> {
                checkingAdb = false;
                remoteAdbMessage = report;
                if (!isDestroyed()) render();
            });
        }, "cardot-diagnose-adb").start();
    }
}
