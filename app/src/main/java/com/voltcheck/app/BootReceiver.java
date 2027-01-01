package com.voltcheck.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import com.voltcheck.app.utils.ErrorLogger;

/**
 * BroadcastReceiver untuk memulai ulang BatteryService setelah perangkat boot
 */
public class BootReceiver extends BroadcastReceiver {

    private static final String TAG = "BootReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }

        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || "android.intent.action.QUICKBOOT_POWERON".equals(action)
                || "com.voltcheck.app.RESTART_SERVICE".equals(action)) {
            SharedPreferences prefs = context.getSharedPreferences("VoltCheckSettings", Context.MODE_PRIVATE);
            boolean bgServiceEnabled = prefs.getBoolean("background_service", false);

            if (bgServiceEnabled) {
                Intent serviceIntent = new Intent(context, BatteryService.class);
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(serviceIntent);
                    } else {
                        context.startService(serviceIntent);
                    }
                    Log.d(TAG, "BatteryService restarted after boot");
                } catch (Exception e) {
                    ErrorLogger.log(context, TAG, "Failed to restart BatteryService after boot/restart", e);
                }
            }
        }
    }
}
