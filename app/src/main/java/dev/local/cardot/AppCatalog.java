package dev.local.cardot;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Launcher activities and the user's ordered selection of shortcuts. */
final class AppCatalog {
    private static final String FAVORITES = "apps";
    private static final String[] DEFAULT_PACKAGES = {
            "io.github.gcbond.openhc", "com.ivi.map", "com.tencent.qqmusiccar",
            "cn.kuwo.kwmusiccar", "com.shihab.diplay.wmex5", "com.android.settings"
    };

    private AppCatalog() {}

    static final class App {
        final String key;
        final String name;
        final Drawable icon;

        App(String key, String name, Drawable icon) {
            this.key = key;
            this.name = name;
            this.icon = icon;
        }
    }

    static List<App> installed(Context context) {
        PackageManager manager = context.getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> seen = new HashSet<>();
        List<App> apps = new ArrayList<>();
        for (ResolveInfo info : manager.queryIntentActivities(launcher, 0)) {
            String packageName = info.activityInfo.packageName;
            if (packageName.equals(context.getPackageName())) continue;
            String key = new ComponentName(packageName, info.activityInfo.name).flattenToString();
            if (seen.add(key)) {
                apps.add(new App(key, info.loadLabel(manager).toString(), info.loadIcon(manager)));
            }
        }
        Collator collator = Collator.getInstance(Locale.CHINA);
        Collections.sort(apps, (left, right) -> collator.compare(left.name, right.name));
        return apps;
    }

    static LinkedHashSet<String> selected(Context context) {
        return selected(context, null);
    }

    private static LinkedHashSet<String> selected(Context context, List<App> installedApps) {
        String stored = AppPreferences.get(context).getString(FAVORITES, null);
        LinkedHashSet<String> keys = new LinkedHashSet<>();
        if (stored != null) {
            for (String key : stored.split("\n")) {
                if (!key.isEmpty()) keys.add(key);
            }
            return keys;
        }
        List<App> apps = installedApps != null ? installedApps : installed(context);
        for (String packageName : DEFAULT_PACKAGES) {
            for (App app : apps) {
                if (app.key.startsWith(packageName + "/")) {
                    keys.add(app.key);
                    break;
                }
            }
        }
        return keys;
    }

    static List<App> favorites(Context context) {
        List<App> apps = installed(context);
        Map<String, App> byKey = new LinkedHashMap<>();
        for (App app : apps) byKey.put(app.key, app);
        List<App> result = new ArrayList<>();
        for (String key : selected(context, apps)) {
            App app = byKey.get(key);
            if (app != null) result.add(app);
        }
        return result;
    }

    static void saveSelection(Context context, Set<String> keys) {
        AppPreferences.get(context).edit().putString(FAVORITES, TextUtils.join("\n", keys)).apply();
    }
}
