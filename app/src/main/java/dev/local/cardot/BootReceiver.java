package dev.local.cardot;

import android.content.*;
import android.provider.Settings;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String action = i.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action))
            return;
        if (AppPreferences.get(c).getBoolean("boot", true)
                && AppPreferences.get(c).getBoolean("enabled", false) && Settings.canDrawOverlays(c))
            try {
                Ui.service(c, "SHOW");
            } catch (Exception ignored) {
            }
    }
}
