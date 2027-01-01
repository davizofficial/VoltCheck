package com.voltcheck.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import com.voltcheck.app.utils.NotificationUtil;

/**
 * BroadcastReceiver untuk mendeteksi event charger connected/disconnected
 */
public class ChargerReceiver extends BroadcastReceiver {
    
    private static final String TAG = "ChargerReceiver";
    
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        
        String action = intent.getAction();
        Log.d(TAG, "Received action: " + action);
        
        if (Intent.ACTION_POWER_CONNECTED.equals(action)) {
            handlePowerConnected(context);
        } else if (Intent.ACTION_POWER_DISCONNECTED.equals(action)) {
            handlePowerDisconnected(context);
        }
    }
    
    /**
     * Handle ketika charger dicolokkan
     */
    private void handlePowerConnected(Context context) {
        Log.d(TAG, "Power connected");

        SharedPreferences prefs = context.getSharedPreferences("VoltCheckSettings", Context.MODE_PRIVATE);
        boolean showNotifications = prefs.getBoolean("show_notifications", true);
        boolean bgServiceEnabled = prefs.getBoolean("background_service", false);

        if (showNotifications) {
            NotificationUtil.sendChargerConnectedNotification(context);
        }

        if (bgServiceEnabled) {
            startBatteryService(context);
        }
    }

    /**
     * Handle ketika charger dicabut
     */
    private void handlePowerDisconnected(Context context) {
        Log.d(TAG, "Power disconnected");

        SharedPreferences prefs = context.getSharedPreferences("VoltCheckSettings", Context.MODE_PRIVATE);
        boolean showNotifications = prefs.getBoolean("show_notifications", true);
        boolean bgServiceEnabled = prefs.getBoolean("background_service", false);

        if (showNotifications) {
            NotificationUtil.sendChargerDisconnectedNotification(context);
        }

        if (!bgServiceEnabled) {
            context.stopService(new Intent(context, BatteryService.class));
        }
    }
    
    /**
     * Memulai BatteryService
     */
    private void startBatteryService(Context context) {
        Intent serviceIntent = new Intent(context, BatteryService.class);
        
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent);
            } else {
                context.startService(serviceIntent);
            }
            Log.d(TAG, "BatteryService started");
        } catch (Exception e) {
            Log.e(TAG, "Failed to start BatteryService: " + e.getMessage());
        }
    }
}
