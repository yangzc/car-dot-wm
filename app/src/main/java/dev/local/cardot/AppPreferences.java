package dev.local.cardot;

import android.content.Context;
import android.content.SharedPreferences;

final class AppPreferences {
    private AppPreferences() {}

    static SharedPreferences get(Context context) {
        return context.getSharedPreferences("cardot", Context.MODE_PRIVATE);
    }

    static float scale(Context context) {
        return get(context).getFloat("scale", 1f);
    }
}
