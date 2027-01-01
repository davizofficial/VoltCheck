package com.voltcheck.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.EditText;
import android.text.TextWatcher;
import android.text.Editable;
import com.google.android.material.slider.Slider;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import com.voltcheck.app.utils.LocaleHelper;

/**
 * SettingsActivity - Halaman pengaturan aplikasi
 */
public class SettingsActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "VoltCheckSettings";
    private SharedPreferences prefs;

    // UI Components - Notifications
    private SwitchCompat switchFastCharging;
    private SwitchCompat switchSlowCharging;
    private SwitchCompat switchBatteryFull;
    private SwitchCompat switchTemperature;
    
    // UI Components - Alarm
    private SwitchCompat switchFullChargeAlarm;
    private Slider sliderAlarmLevel;
    private TextView tvAlarmLevel;
    private TextView tvAlarmSoundValue;
    private ActivityResultLauncher<Intent> ringtonePickerLauncher;
    
    // UI Components - Battery Info
    private SwitchCompat switchAlmostFull;
    private SwitchCompat switchTimeToFull;
    private EditText etDesignCapacity;
    
    // UI Components - Measurement
    private SwitchCompat switchDecimalPrecision;

    // UI Components - Permissions
    private SwitchCompat switchBackgroundService;

    // UI Components - About
    private TextView tvAppVersion;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Apply theme before super.onCreate
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        int theme = prefs.getInt("theme", 2); // 0: Light, 1: Dark, 2: System
        switch (theme) {
            case 0: // Light
                androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
                    androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
                );
                break;
            case 1: // Dark
                androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
                    androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
                );
                break;
            case 2: // System Default
                androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
                    androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                );
                break;
        }
        
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        ringtonePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        Uri uri;
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            uri = result.getData().getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri.class);
                        } else {
                            uri = result.getData().getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
                        }
                        prefs.edit().putString("alarm_sound_uri", uri != null ? uri.toString() : "").apply();
                        updateAlarmSoundLabel(uri);
                    }
                }
        );

        // Initialize views
        initializeViews();
        
        // Load saved settings
        loadSettings();
        
        // Setup listeners
        setupListeners();
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.onAttach(newBase));
    }
    
    /**
     * Initialize all views
     */
    private void initializeViews() {
        // Back button
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        // Notifications
        switchFastCharging = findViewById(R.id.switchFastCharging);
        switchSlowCharging = findViewById(R.id.switchSlowCharging);
        switchBatteryFull = findViewById(R.id.switchBatteryFull);
        switchTemperature = findViewById(R.id.switchTemperature);
        
        // Alarm
        switchFullChargeAlarm = findViewById(R.id.switchFullChargeAlarm);
        sliderAlarmLevel = findViewById(R.id.sliderAlarmLevel);
        tvAlarmLevel = findViewById(R.id.tvAlarmLevel);
        tvAlarmSoundValue = findViewById(R.id.tvAlarmSoundValue);
        
        // Battery Info
        switchAlmostFull = findViewById(R.id.switchAlmostFull);
        switchTimeToFull = findViewById(R.id.switchTimeToFull);
        etDesignCapacity = findViewById(R.id.etDesignCapacity);
        
        // Measurement
        switchDecimalPrecision = findViewById(R.id.switchDecimalPrecision);

        // Permissions
        switchBackgroundService = findViewById(R.id.switchBackgroundService);

        // About
        tvAppVersion = findViewById(R.id.tvAppVersion);

        // Set app version
        try {
            String version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            tvAppVersion.setText(version);
        } catch (Exception e) {
            tvAppVersion.setText("1.0");
        }
    }
    
    /**
     * Load saved settings from SharedPreferences
     */
    private void loadSettings() {
        // Load Dark Mode
        int theme = prefs.getInt("theme", 2); // 0: Light, 1: Dark, 2: System
        
        // Load Language
        String language = LocaleHelper.getLanguage(this);
        TextView tvLanguageValue = findViewById(R.id.tvLanguageValue);
        tvLanguageValue.setText(language.equals("in") ? "Indonesia" : "English");
        
        // Load Show Notifications
        SwitchCompat switchShowNotifications = findViewById(R.id.switchShowNotifications);
        switchShowNotifications.setChecked(prefs.getBoolean("show_notifications", true));
        
        // Load Battery Full Alert
        switchBatteryFull.setChecked(prefs.getBoolean("alert_battery_full", true));
        
        // Load Battery Low Alert (Slow Charging)
        switchSlowCharging.setChecked(prefs.getBoolean("alert_slow_charging", true));
        

        // Load Fast Charging Alert
        switchFastCharging.setChecked(prefs.getBoolean("alert_fast_charging", true));
        
        // Load Temperature Alert
        switchTemperature.setChecked(prefs.getBoolean("alert_temperature", true));
        
        // Load Full Charge Alarm
        switchFullChargeAlarm.setChecked(prefs.getBoolean("alarm_full_charge", false));
        int savedAlarmLevel = prefs.getInt("alarm_level", 100);
        sliderAlarmLevel.setValue(savedAlarmLevel);
        tvAlarmLevel.setText(String.format(getString(R.string.alarm_level_format), savedAlarmLevel));

        String savedSoundUri = prefs.getString("alarm_sound_uri", "");
        updateAlarmSoundLabel(savedSoundUri.isEmpty() ? null : Uri.parse(savedSoundUri));
        
        // Load Almost Full Alert
        switchAlmostFull.setChecked(prefs.getBoolean("alert_almost_full", false));

        // Load Show Time to Full
        if (switchTimeToFull != null) {
            switchTimeToFull.setChecked(prefs.getBoolean("show_time_to_full", false));
        }
        
        // Load Refresh Interval
        int refreshIntervalIndex = prefs.getInt("refresh_interval", 0);
        String[] intervals = {"1s", "5s", "10s"};
        TextView tvRefreshIntervalValue = findViewById(R.id.tvRefreshIntervalValue);
        if (tvRefreshIntervalValue != null && refreshIntervalIndex >= 0 && refreshIntervalIndex < intervals.length) {
            tvRefreshIntervalValue.setText(intervals[refreshIntervalIndex]);
        }
        // Load Design Capacity
        etDesignCapacity.setText(String.valueOf(prefs.getInt("design_capacity", 4500)));
        
        // Load Units
        int units = prefs.getInt("units", 0);
        String[] unitsArray = {"mA", "Ampere"};
        TextView tvUnitsValue = findViewById(R.id.tvUnitsValue);
        tvUnitsValue.setText(unitsArray[units]);
        
        // Load Decimal Precision
        switchDecimalPrecision.setChecked(prefs.getBoolean("decimal_precision", true));
        
        // Load Background Service
        switchBackgroundService.setChecked(prefs.getBoolean("background_service", false));
        
        // Load App Version
        try {
            String version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            tvAppVersion.setText(version);
        } catch (Exception e) {
            tvAppVersion.setText("1.0");
        }
    }
    
    /**
     * Setup all listeners
     */
    private void setupListeners() {
        
        // Language Item Click
        TextView tvLanguageValue = findViewById(R.id.tvLanguageValue);
        findViewById(R.id.itemLanguage).setOnClickListener(v -> {
            String[] languages = {"English", "Indonesia"};
            String currentLang = LocaleHelper.getLanguage(this);
            int selectedIndex = currentLang.equals("in") ? 1 : 0;
            
            new MaterialAlertDialogBuilder(this)
                .setTitle("Select Language")
                .setSingleChoiceItems(languages, selectedIndex, (dialog, which) -> {
                    String newLang = which == 1 ? "in" : "en";
                    if (!newLang.equals(currentLang)) {
                        LocaleHelper.setLocale(this, newLang);
                        tvLanguageValue.setText(languages[which]);
                        
                        // Restart app
                        Intent intent = new Intent(this, MainActivity.class);
                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        startActivity(intent);
                    }
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
        });
        
        // Show Notifications Switch
        SwitchCompat switchShowNotifications = findViewById(R.id.switchShowNotifications);
        switchShowNotifications.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!buttonView.isPressed()) return; // Ignore programmatic changes
            prefs.edit().putBoolean("show_notifications", isChecked).apply();
            Toast.makeText(this, "Notifications " + (isChecked ? "enabled" : "disabled"), Toast.LENGTH_SHORT).show();
        });
        
        // Battery Full Alert Switch
        switchBatteryFull.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!buttonView.isPressed()) return;
            prefs.edit().putBoolean("alert_battery_full", isChecked).apply();
            Toast.makeText(this, "Battery full alert " + (isChecked ? "enabled" : "disabled"), Toast.LENGTH_SHORT).show();
        });
        
        // Battery Low Alert Switch (Slow Charging)
        switchSlowCharging.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!buttonView.isPressed()) return;
            prefs.edit().putBoolean("alert_slow_charging", isChecked).apply();
            Toast.makeText(this, "Battery low alert " + (isChecked ? "enabled" : "disabled"), Toast.LENGTH_SHORT).show();
        });

        // App Permissions Click
        findViewById(R.id.itemAppPermissions).setOnClickListener(v -> {
            try {
                Intent intent = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                startActivity(intent);
            } catch (Exception e) {
                try {
                    Intent fallbackIntent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(fallbackIntent);
                } catch (Exception ex) {
                    Toast.makeText(this, "Unable to open battery optimization settings", Toast.LENGTH_SHORT).show();
                }
            }
        });
        
        // Terms of Service Click
        findViewById(R.id.itemTermsOfService).setOnClickListener(v -> {
            new MaterialAlertDialogBuilder(this)
                .setTitle("Terms of Service")
                .setMessage("VoltCheck Terms of Service\n\n" +
                    "By using this app, you agree to:\n" +
                    "• Use the app for personal battery monitoring\n" +
                    "• Not hold the developer liable for any battery issues\n" +
                    "• Accept that battery readings may vary by device")
                .setPositiveButton("OK", null)
                .show();
        });
        
        // About Developer Click
        findViewById(R.id.btnAboutDeveloper).setOnClickListener(v -> {
            String message = "VoltCheck - Battery Monitoring Application\n\n" +
                    "OPEN SOURCE PROJECT\n\n" +
                    "This project is open source and free to use for anyone. " +
                    "You are welcome to use, modify, and distribute this application " +
                    "for educational and learning purposes.\n\n" +
                    "DEVELOPER\n" +
                    "Created by davizofficial\n\n" +
                    "GITHUB REPOSITORY\n" +
                    "https://github.com/davizofficial/VoltCheck\n\n" +
                    "Feel free to contribute, report issues, or fork the project. " +
                    "Your feedback and contributions are highly appreciated!\n\n" +
                    "LICENSE\n" +
                    "This project is provided as-is for educational purposes. " +
                    "Please check the GitHub repository for detailed license information.";
            
            new MaterialAlertDialogBuilder(this)
                .setTitle("About Developer")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .setNeutralButton("Visit GitHub", (dialog, which) -> {
                    try {
                        Intent browserIntent = new Intent(Intent.ACTION_VIEW, 
                            Uri.parse("https://github.com/davizofficial/VoltCheck"));
                        startActivity(browserIntent);
                    } catch (Exception e) {
                        Toast.makeText(this, "Unable to open browser", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
        });
        
        // Refresh Interval Click
        TextView tvRefreshIntervalValue = findViewById(R.id.tvRefreshIntervalValue);
        findViewById(R.id.itemRefreshInterval).setOnClickListener(v -> {
            String[] intervals = {"1s", "5s", "10s"};
            int currentInterval = prefs.getInt("refresh_interval", 0); // Default to index 0 (1s)
            
            new MaterialAlertDialogBuilder(this)
                .setTitle("Refresh Interval")
                .setSingleChoiceItems(intervals, currentInterval, (dialog, which) -> {
                    prefs.edit().putInt("refresh_interval", which).apply();
                    if (tvRefreshIntervalValue != null) tvRefreshIntervalValue.setText(intervals[which]);
                    Toast.makeText(this, "Refresh interval set to " + intervals[which], Toast.LENGTH_SHORT).show();
                    
                    // Restart BatteryService if it is running to apply the new interval
                    if (prefs.getBoolean("background_service", false)) {
                        Intent serviceIntent = new Intent(SettingsActivity.this, BatteryService.class);
                        stopService(serviceIntent);
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            startForegroundService(serviceIntent);
                        } else {
                            startService(serviceIntent);
                        }
                    }
                    
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
        });

        // Fast Charging Alert Switch
        switchFastCharging.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!buttonView.isPressed()) return;
            prefs.edit().putBoolean("alert_fast_charging", isChecked).apply();
            Toast.makeText(this, "Fast charging alert " + (isChecked ? "enabled" : "disabled"), Toast.LENGTH_SHORT).show();
        });
        
        // Temperature Alert Switch
        switchTemperature.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!buttonView.isPressed()) return;
            prefs.edit().putBoolean("alert_temperature", isChecked).apply();
            Toast.makeText(this, "Temperature alert " + (isChecked ? "enabled" : "disabled"), Toast.LENGTH_SHORT).show();
        });
        
        // Full Charge Alarm Switch
        switchFullChargeAlarm.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!buttonView.isPressed()) return;
            prefs.edit().putBoolean("alarm_full_charge", isChecked).apply();
            Toast.makeText(this, "Full charge alarm " + (isChecked ? "enabled" : "disabled"), Toast.LENGTH_SHORT).show();
        });
        
        // Alarm Level Slider
        sliderAlarmLevel.addOnChangeListener((slider, value, fromUser) -> {
            int level = (int) value;
            tvAlarmLevel.setText(String.format(getString(R.string.alarm_level_format), level));
            prefs.edit().putInt("alarm_level", level).apply();
        });

        // Alarm Sound Picker
        findViewById(R.id.itemAlarmSound).setOnClickListener(v -> {
            try {
                String savedUriStr = prefs.getString("alarm_sound_uri", "");
                Uri existingUri = savedUriStr.isEmpty()
                        ? RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        : Uri.parse(savedUriStr);

                Intent intent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);
                intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL);
                intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, getString(R.string.set_alarm_sound));
                intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true);
                intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false);
                intent.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri);
                ringtonePickerLauncher.launch(intent);
            } catch (Exception e) {
                Toast.makeText(this, "Unable to open sound picker", Toast.LENGTH_SHORT).show();
            }
        });
        
        // Almost Full Alert Switch
        switchAlmostFull.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!buttonView.isPressed()) return;
            prefs.edit().putBoolean("alert_almost_full", isChecked).apply();
            Toast.makeText(this, "Almost full alert " + (isChecked ? "enabled" : "disabled"), Toast.LENGTH_SHORT).show();
        });

        // Show Time to Full Switch
        if (switchTimeToFull != null) {
            switchTimeToFull.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (!buttonView.isPressed()) return;
                prefs.edit().putBoolean("show_time_to_full", isChecked).apply();
                Toast.makeText(this, "Time to full " + (isChecked ? "enabled" : "disabled"), Toast.LENGTH_SHORT).show();
            });
        }
        
        // Design Capacity EditText
        etDesignCapacity.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            
            @Override
            public void afterTextChanged(Editable s) {
                try {
                    if (s.length() > 0) {
                        int capacity = Integer.parseInt(s.toString());
                        prefs.edit().putInt("design_capacity", capacity).apply();
                    }
                } catch (NumberFormatException e) {
                    // Ignore
                }
            }
        });
        
        // Units Click
        TextView tvUnitsValue = findViewById(R.id.tvUnitsValue);
        findViewById(R.id.itemUnits).setOnClickListener(v -> {
            String[] units = {"mA", "Ampere"};
            int currentUnit = prefs.getInt("units", 0);
            
            new MaterialAlertDialogBuilder(this)
                .setTitle("Select Units")
                .setSingleChoiceItems(units, currentUnit, (dialog, which) -> {
                    prefs.edit().putInt("units", which).apply();
                    tvUnitsValue.setText(units[which]);
                    Toast.makeText(this, "Unit changed to " + units[which], Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
        });
        
        // Decimal Precision Switch
        switchDecimalPrecision.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!buttonView.isPressed()) return;
            prefs.edit().putBoolean("decimal_precision", isChecked).apply();
            Toast.makeText(this, "Decimal precision " + (isChecked ? "enabled" : "disabled"), Toast.LENGTH_SHORT).show();
        });

        // Background Service Switch
        switchBackgroundService.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!buttonView.isPressed()) return;
            prefs.edit().putBoolean("background_service", isChecked).apply();
            
            Intent serviceIntent = new Intent(SettingsActivity.this, BatteryService.class);
            if (isChecked) {
                // Start background service
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent);
                } else {
                    startService(serviceIntent);
                }
                ServiceWatchdogWorker.schedule(SettingsActivity.this);
                Toast.makeText(this, "Background service enabled", Toast.LENGTH_SHORT).show();
            } else {
                // Stop background service
                stopService(serviceIntent);
                ServiceWatchdogWorker.cancel(SettingsActivity.this);
                Toast.makeText(this, "Background service disabled", Toast.LENGTH_SHORT).show();
            }
        });

        // About - Privacy Policy
        findViewById(R.id.btnPrivacyPolicy).setOnClickListener(v -> showPrivacyPolicy());
    }
    
    private void updateAlarmSoundLabel(Uri uri) {
        if (tvAlarmSoundValue == null) return;
        if (uri == null) {
            tvAlarmSoundValue.setText(getString(R.string.set_alarm_sound_default));
            return;
        }
        try {
            Ringtone ringtone = RingtoneManager.getRingtone(this, uri);
            if (ringtone != null) {
                String title = ringtone.getTitle(this);
                tvAlarmSoundValue.setText(title != null && !title.isEmpty()
                        ? title
                        : getString(R.string.set_alarm_sound_default));
            } else {
                tvAlarmSoundValue.setText(getString(R.string.set_alarm_sound_default));
            }
        } catch (Exception e) {
            tvAlarmSoundValue.setText(getString(R.string.set_alarm_sound_default));
        }
    }

    /**
     * Show privacy policy dialog
     */
    private void showPrivacyPolicy() {
        String policy = "Privacy Policy\n\n" +
                "VoltCheck does not collect any personal data.\n\n" +
                "All battery measurements are processed locally on your device.\n\n" +
                "No data is sent to external servers.";
        
        new MaterialAlertDialogBuilder(this)
            .setTitle("Privacy Policy")
            .setMessage(policy)
            .setPositiveButton("OK", null)
            .show();
    }
    
    /**
     * Get refresh interval from SharedPreferences
     */
    public static long getRefreshInterval(android.content.Context context) {
        android.content.SharedPreferences prefs = context.getSharedPreferences("VoltCheckSettings", android.content.Context.MODE_PRIVATE);
        int position = prefs.getInt("refresh_interval", 0); // Default to 0 -> 1s
        switch (position) {
            case 0: return 1000L;  // 1s
            case 1: return 5000L;  // 5s
            case 2: return 10000L; // 10s
            default: return 1000L; // Fallback 1s
        }
    }
    
    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.slide_in_left_fade, R.anim.slide_out_right_fade);
    }
}
