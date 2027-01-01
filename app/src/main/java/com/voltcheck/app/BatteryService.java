package com.voltcheck.app;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;

import androidx.annotation.Nullable;

import com.voltcheck.app.utils.ErrorLogger;
import com.voltcheck.app.utils.NotificationUtil;
import com.voltcheck.app.SettingsActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Foreground Service untuk monitoring baterai di background
 */
public class BatteryService extends Service {
    
    private static final String TAG = "BatteryService";
    private static final long MONITORING_INTERVAL = 2000; // 2 detik
    private static final int STABILITY_SAMPLE_SIZE = 10; // Sample untuk cek stabilitas
    
    private Handler handler;
    private Runnable monitoringRunnable;
    private BatteryManager batteryManager;
    private SharedPreferences preferences;
    
    private List<Float> recentCurrentSamples = new ArrayList<>();
    private long lastLowCurrentAlert = 0;
    private long lastHighTempAlert = 0;
    private long lastUnstableAlert = 0;
    private static final long ALERT_COOLDOWN = 60000; // 1 menit cooldown antar alert
    private boolean hasAlarmPlayed = false;
    private boolean hasBatteryFullNotified = false;
    private boolean hasAlmostFullPlayed = false;
    private boolean hasFastChargingAlerted = false;
    private MediaPlayer currentMediaPlayer = null;
    private boolean wasCharging = false;
    private PowerManager.WakeLock wakeLock;
    
    private final android.content.BroadcastReceiver stopAlarmReceiver = new android.content.BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if ("com.voltcheck.app.STOP_ALARM".equals(intent.getAction())) {
                stopAlarmSound();
                NotificationManager manager = context.getSystemService(NotificationManager.class);
                if (manager != null) {
                    manager.cancel(NotificationUtil.NOTIFICATION_ID_ALARM);
                    manager.cancel(NotificationUtil.NOTIFICATION_ID_ALERT);
                }
            }
        }
    };
    
    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "Service created");
        
        batteryManager = (BatteryManager) getSystemService(Context.BATTERY_SERVICE);
        preferences = getSharedPreferences("VoltCheckSettings", MODE_PRIVATE);
        handler = new Handler(Looper.getMainLooper());
        
        // Buat notification channels
        NotificationUtil.createNotificationChannels(this);

        // Acquire partial wake lock to prevent Android 9+ Doze throttling
        PowerManager powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (powerManager != null) {
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VoltCheck::BatteryMonitoringLock");
            wakeLock.setReferenceCounted(false);
        }
        
        // Register receiver to stop alarm
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(stopAlarmReceiver, new android.content.IntentFilter("com.voltcheck.app.STOP_ALARM"), Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stopAlarmReceiver, new android.content.IntentFilter("com.voltcheck.app.STOP_ALARM"));
        }
    }
    
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "Service started");

        // Jika di-restart sistem (intent == null), pastikan fitur memang masih aktif
        if (intent == null && !preferences.getBoolean("background_service", false)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        // Start foreground dengan notifikasi
        try {
            startForeground(
                    NotificationUtil.NOTIFICATION_ID_FOREGROUND,
                    NotificationUtil.createForegroundNotification(this, "Monitoring aktif...")
            );
        } catch (Exception e) {
            ErrorLogger.log(this, TAG, "Failed to start foreground service", e);
            stopSelf();
            return START_NOT_STICKY;
        }

        if (wakeLock != null && !wakeLock.isHeld()) {
            wakeLock.acquire();
        }

        // Mulai monitoring
        startMonitoring();

        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.d(TAG, "Service destroyed");
        stopMonitoring();
        stopAlarmSound();
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
        try {
            unregisterReceiver(stopAlarmReceiver);
        } catch (Exception e) {}
    }
    
    @Override
    public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        if (preferences != null && preferences.getBoolean("background_service", false)) {
            try {
                Intent restartIntent = new Intent(getApplicationContext(), BootReceiver.class);
                restartIntent.setAction("com.voltcheck.app.RESTART_SERVICE");
                PendingIntent pendingIntent = PendingIntent.getBroadcast(
                        getApplicationContext(),
                        1003,
                        restartIntent,
                        PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_IMMUTABLE
                );
                AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
                if (alarmManager != null) {
                    alarmManager.set(
                            AlarmManager.ELAPSED_REALTIME_WAKEUP,
                            SystemClock.elapsedRealtime() + 1500,
                            pendingIntent
                    );
                }
            } catch (Exception e) {
                ErrorLogger.log(this, TAG, "Failed to schedule service restart in onTaskRemoved", e);
            }
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null; // Unbound service
    }
    
    /**
     * Memulai monitoring periodik
     */
    private void startMonitoring() {
        stopMonitoring();
        final long interval = SettingsActivity.getRefreshInterval(this);
        monitoringRunnable = new Runnable() {
            @Override
            public void run() {
                checkBatteryStatus();
                handler.postDelayed(this, interval);
            }
        };
        handler.post(monitoringRunnable);
    }
    
    /**
     * Menghentikan monitoring
     */
    private void stopMonitoring() {
        if (handler != null && monitoringRunnable != null) {
            handler.removeCallbacks(monitoringRunnable);
        }
    }
    
    /**
     * Memeriksa status baterai dan threshold
     */
    private void checkBatteryStatus() {
        try {
            Intent batteryStatus = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));

            // Baca data baterai
            float current = getCurrentNow();
            float voltage = getVoltageNow(batteryStatus);
            float temperature = getTemperature(batteryStatus);
            boolean isCharging = isCharging(batteryStatus);
            int level = getBatteryLevel(batteryStatus);
            
            // Format current dengan tanda yang benar
            // Positif saat charging, negatif saat discharging
            float displayCurrent;
            if (isCharging) {
                displayCurrent = Math.abs(current);
            } else {
                displayCurrent = -Math.abs(current);
            }
            
            // Update foreground notification sesuai unit & presisi desimal
            int units = preferences.getInt("units", 0); // 0 = mA, 1 = Ampere
            boolean decimalPrecision = preferences.getBoolean("decimal_precision", true);
            String currentStr;
            if (units == 1) {
                float amps = displayCurrent / 1000f;
                currentStr = String.format(Locale.US, decimalPrecision ? "%.2f A" : "%.1f A", amps);
            } else {
                currentStr = String.format(Locale.US, "%.0f mA", displayCurrent);
            }
            String voltageStr = String.format(Locale.US, decimalPrecision ? "%.2f V" : "%.1f V", voltage);
            String tempStr = String.format(Locale.US, decimalPrecision ? "%.1f°C" : "%.0f°C", temperature);
            String status = currentStr + " | " + voltageStr + " | " + tempStr;
            updateForegroundNotification(status);

            if (isCharging && !wasCharging) {
                // Just plugged in
                if (level >= 80) hasAlmostFullPlayed = true;
                if (level >= 100) hasBatteryFullNotified = true;
                if (level >= preferences.getInt("alarm_level", 100)) hasAlarmPlayed = true;
                hasFastChargingAlerted = false;
            }
            wasCharging = isCharging;

            // Cek threshold jika sedang charging
            if (isCharging) {
                checkThresholds(current, voltage, temperature, level);
                ensureAlarmNotificationVisible(level);
            } else {
                // Reset alarm flags if not charging
                hasAlarmPlayed = false;
                hasBatteryFullNotified = false;
                hasAlmostFullPlayed = false;
                hasFastChargingAlerted = false;
                stopAlarmSound();
            }
            
        } catch (Exception e) {
            Log.e(TAG, "Error checking battery status: " + e.getMessage());
        }
    }
    
    /**
     * Memeriksa threshold dan kirim alert jika perlu
     */
    private void checkThresholds(float current, float voltage, float temperature, int level) {
        long currentTime = System.currentTimeMillis();
        boolean showNotifications = preferences.getBoolean("show_notifications", true);

        // Cek Alarm Baterai Penuh
        boolean alarmEnabled = preferences.getBoolean("alarm_full_charge", false);
        if (alarmEnabled) {
            int alarmLevel = preferences.getInt("alarm_level", 100);
            if (level >= alarmLevel && !hasAlarmPlayed) {
                playAlarmSound();
                NotificationUtil.sendBatteryFullAlert(this, level);
                hasAlarmPlayed = true;
                if (level >= 100) {
                    hasBatteryFullNotified = true;
                }
            }
        }

        // Cek Battery Full Alert (notifikasi tanpa alarm jika alarm tidak aktif)
        boolean batteryFullAlert = preferences.getBoolean("alert_battery_full", true);
        if (showNotifications && batteryFullAlert && level >= 100 && !hasBatteryFullNotified) {
            NotificationUtil.sendBatteryFullAlert(this, level);
            hasBatteryFullNotified = true;
        }

        // Cek Almost Full (80%)
        boolean almostFullAlert = preferences.getBoolean("alert_almost_full", false);
        if (almostFullAlert && level >= 80 && !hasAlmostFullPlayed) {
            NotificationUtil.sendBatteryAlmostFullAlert(this, level);
            playAlarmSound(); // also play alarm sound for almost full
            hasAlmostFullPlayed = true;
        }

        // Cek arus rendah
        float thresholdLowCurrent = preferences.getFloat("threshold_low_current", 500f);
        if (showNotifications && current > 0 && current < thresholdLowCurrent) {
            boolean alertEnabled = preferences.getBoolean("alert_slow_charging", true);
            if (alertEnabled && currentTime - lastLowCurrentAlert > ALERT_COOLDOWN) {
                NotificationUtil.sendLowCurrentAlert(this, current);
                lastLowCurrentAlert = currentTime;
            }
        }

        // Cek suhu tinggi
        float thresholdHighTemp = preferences.getFloat("threshold_high_temp", 45f);
        if (showNotifications && temperature > thresholdHighTemp) {
            boolean alertEnabled = preferences.getBoolean("alert_temperature", true);
            if (alertEnabled && currentTime - lastHighTempAlert > ALERT_COOLDOWN) {
                NotificationUtil.sendHighTemperatureAlert(this, temperature);
                lastHighTempAlert = currentTime;
            }
        }

        // Cek Fast Charging (> 2000 mA)
        boolean fastChargingAlert = preferences.getBoolean("alert_fast_charging", true);
        if (showNotifications && fastChargingAlert && current > 2000 && !hasFastChargingAlerted) {
            NotificationUtil.sendFastChargingAlert(this, current);
            hasFastChargingAlerted = true;
        }

        // Cek stabilitas charging
        recentCurrentSamples.add(current);
        if (recentCurrentSamples.size() > STABILITY_SAMPLE_SIZE) {
            recentCurrentSamples.remove(0);
        }

        if (showNotifications && recentCurrentSamples.size() >= STABILITY_SAMPLE_SIZE) {
            if (isChargingUnstable() && currentTime - lastUnstableAlert > ALERT_COOLDOWN) {
                NotificationUtil.sendUnstableChargingAlert(this);
                lastUnstableAlert = currentTime;
            }
        }
    }
    
    /**
     * Cek apakah charging tidak stabil
     */
    private boolean isChargingUnstable() {
        if (recentCurrentSamples.size() < STABILITY_SAMPLE_SIZE) {
            return false;
        }
        
        float avg = 0;
        for (Float sample : recentCurrentSamples) {
            avg += sample;
        }
        avg /= recentCurrentSamples.size();
        
        // Hitung standard deviation
        float variance = 0;
        for (Float sample : recentCurrentSamples) {
            variance += Math.pow(sample - avg, 2);
        }
        variance /= recentCurrentSamples.size();
        float stdDev = (float) Math.sqrt(variance);
        
        // Jika coefficient of variation > 20%, dianggap tidak stabil
        if (avg == 0f) {
            return false;
        }
        float cv = (stdDev / avg) * 100f;
        float thresholdStability = preferences.getFloat("threshold_stability", 80f);
        
        return cv > (100f - thresholdStability);
    }
    
    /**
     * Update foreground notification
     */
    private void updateForegroundNotification(String status) {
        try {
            NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) {
                manager.notify(
                        NotificationUtil.NOTIFICATION_ID_FOREGROUND,
                        NotificationUtil.createForegroundNotification(this, status)
                );
            }
        } catch (Exception e) {
            Log.e(TAG, "Error updating notification: " + e.getMessage());
        }
    }
    
    // ===== Battery Reading Methods =====
    
    /**
     * Membaca arus dengan deteksi otomatis unit
     */
    private float getCurrentNow() {
        try {
            int currentNow = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            
            Log.d(TAG, "Raw CURRENT_NOW: " + currentNow);
            
            if (currentNow != Integer.MIN_VALUE && currentNow != 0) {
                return autoScaleCurrent(currentNow);
            }
            
            // Fallback: CURRENT_AVERAGE
            int currentAvg = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE);
            
            if (currentAvg != Integer.MIN_VALUE && currentAvg != 0) {
                return autoScaleCurrent(currentAvg);
            }
            
            return 0f;
        } catch (Exception e) {
            return 0f;
        }
    }

    private float autoScaleCurrent(int currentRaw) {
        float current = currentRaw;
        if (Math.abs(current) > 10000) {
            return Math.abs(current / 1000f);
        }
        return Math.abs(current);
    }

    private float getVoltageNow(Intent batteryStatus) {
        if (batteryStatus != null) {
            int voltage = batteryStatus.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
            return voltage / 1000f; // Convert to V
        }
        return 0f;
    }

    private float getTemperature(Intent batteryStatus) {
        if (batteryStatus != null) {
            int temp = batteryStatus.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
            return temp / 10f; // Convert to Celsius
        }
        return 0f;
    }

    private boolean isCharging(Intent batteryStatus) {
        if (batteryStatus != null) {
            int status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            return status == BatteryManager.BATTERY_STATUS_CHARGING ||
                   status == BatteryManager.BATTERY_STATUS_FULL;
        }
        return false;
    }

    private int getBatteryLevel(Intent batteryStatus) {
        if (batteryStatus != null) {
            int level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level >= 0 && scale > 0) {
                return (int) ((level / (float) scale) * 100);
            }
        }
        return 0;
    }

    private void playAlarmSound() {
        try {
            stopAlarmSound(); // Stop previous if any
            String savedUriStr = preferences.getString("alarm_sound_uri", "");
            Uri soundUri = savedUriStr.isEmpty() ? null : Uri.parse(savedUriStr);

            if (soundUri == null) {
                soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
                if (soundUri == null) {
                    soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
                }
            }

            currentMediaPlayer = new MediaPlayer();
            try {
                currentMediaPlayer.setDataSource(getApplicationContext(), soundUri);
            } catch (Exception customUriError) {
                // Fallback ke suara alarm default jika URI custom gagal/dihapus
                Uri fallbackUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
                if (fallbackUri == null) {
                    fallbackUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
                }
                currentMediaPlayer.reset();
                currentMediaPlayer.setDataSource(getApplicationContext(), fallbackUri);
            }
            currentMediaPlayer.setAudioAttributes(
                    new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
            );
            currentMediaPlayer.setLooping(true);
            currentMediaPlayer.prepare();
            currentMediaPlayer.start();

        } catch (Exception e) {
            ErrorLogger.log(this, TAG, "Failed to play alarm", e);
        }
    }

    private void ensureAlarmNotificationVisible(int level) {
        try {
            if (currentMediaPlayer != null && currentMediaPlayer.isPlaying()) {
                NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                if (manager != null) {
                    boolean found = false;
                    for (android.service.notification.StatusBarNotification sbn : manager.getActiveNotifications()) {
                        if (sbn.getId() == NotificationUtil.NOTIFICATION_ID_ALARM) {
                            found = true;
                            break;
                        }
                    }
                    if (!found) {
                        NotificationUtil.sendBatteryFullAlert(this, level);
                    }
                }
            }
        } catch (Exception e) {
            ErrorLogger.log(this, TAG, "Failed to verify alarm notification visibility", e);
        }
    }

    public void stopAlarmSound() {
        try {
            if (currentMediaPlayer != null) {
                if (currentMediaPlayer.isPlaying()) {
                    currentMediaPlayer.stop();
                }
                currentMediaPlayer.release();
                currentMediaPlayer = null;
            }
            NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) {
                manager.cancel(NotificationUtil.NOTIFICATION_ID_ALARM);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
