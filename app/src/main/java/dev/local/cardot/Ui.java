package dev.local.cardot;

import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.os.Build;
import android.view.*;
import android.widget.*;

final class Ui {
    static final int BG = 0xff101820, CARD = 0xff1b2935, LINE = 0xff344754;
    static final int TEXT = 0xfff0f5f6, MUTED = 0xffa6b8c3, MINT = 0xff80e0c5, INK = 0xff102a24;

    static int px(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density * AppPreferences.scale(c));
    }

    static GradientDrawable bg(int color, int radius, Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(px(c, radius));
        return d;
    }

    static GradientDrawable outline(int color, int radius, Context c) {
        GradientDrawable d = bg(color, radius, c);
        d.setStroke(px(c, 1), LINE);
        return d;
    }

    static TextView text(Context c, String value, int size, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextColor(color);
        t.setTextSize(size * AppPreferences.scale(c));
        t.setFontFeatureSettings("kern");
        t.setIncludeFontPadding(false);
        if (bold)
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static LinearLayout column(Context c) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    static LinearLayout row(Context c) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    static void gap(LinearLayout l, int h) {
        View v = new View(l.getContext());
        l.addView(v, new LinearLayout.LayoutParams(1, px(l.getContext(), h)));
    }

    static TextView button(Context c, String label, boolean primary, Runnable action) {
        TextView v = text(c, label, 27, primary ? INK : TEXT, true);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(px(c, 88));
        v.setPadding(px(c, 18), px(c, 16), px(c, 18), px(c, 16));
        v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x337fffff),
                bg(primary ? MINT : 0xff293e4c, 18, c), null));
        v.setClickable(true);
        v.setFocusable(true);
        v.setOnClickListener(w -> action.run());
        return v;
    }

    static void weighted(LinearLayout row, View view, int margin) {
        LinearLayout.LayoutParams p =
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p.setMargins(px(row.getContext(), margin), 0, 0, 0);
        row.addView(view, p);
    }

    static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        int p = px(c, 28);
        l.setPadding(p, p, p, p);
        l.setBackground(outline(CARD, 24, c));
        return l;
    }

    static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_LONG).show();
    }

    static void open(Context c, Intent i) {
        try {
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            toast(c, "无法打开，请检查应用是否已安装或被禁用");
        }
    }

    static void home(Context c) {
        open(c, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
    }

    static void settings(Context c) {
        open(c, new Intent(c, MainActivity.class));
    }

    static void launch(Context c, String component) {
        ComponentName n = ComponentName.unflattenFromString(component);
        if (n != null)
            open(c, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(n));
    }

    static void service(Context c, String action) {
        Intent i = new Intent(c, DotService.class).setAction(action);
        if (Build.VERSION.SDK_INT >= 26)
            c.startForegroundService(i);
        else
            c.startService(i);
    }
}
