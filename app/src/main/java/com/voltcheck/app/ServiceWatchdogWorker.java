package com.voltcheck.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.voltcheck.app.utils.ErrorLogger;

import java.util.concurrent.TimeUnit;

/**
 * Periodic WorkManager watchdog to keep BatteryService alive on aggressive OEM ROMs
 */
public class ServiceWatchdogWorker extends Worker {

    private static final String TAG = "ServiceWatchdogWorker";
    private static final String WORK_NAME = "VoltCheckWatchdog";

    public ServiceWatchdogWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        SharedPreferences prefs = context.getSharedPreferences("VoltCheckSettings", Context.MODE_PRIVATE);
        if (prefs.getBoolean("background_service", false)) {
            Intent serviceIntent = new Intent(context, BatteryService.class);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent);
                } else {
                    context.startService(serviceIntent);
                }
            } catch (Exception e) {
                ErrorLogger.log(context, TAG, "Watchdog failed to start BatteryService", e);
            }
        }
        return Result.success();
    }

    public static void schedule(Context context) {
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                ServiceWatchdogWorker.class, 15, TimeUnit.MINUTES
        ).build();
        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request);
    }

    public static void cancel(Context context) {
        WorkManager.getInstance(context.getApplicationContext()).cancelUniqueWork(WORK_NAME);
    }
}
