package com.voltcheck.app;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.appcompat.app.AppCompatDelegate;

import com.voltcheck.app.utils.LocaleHelper;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class VoltCheckApplication extends Application {

    private static final String TAG = "VoltCheckApp";

    @Override
    public void onCreate() {
        super.onCreate();

        installCrashHandler();
        
        // Initialize Theme
        SharedPreferences prefs = getSharedPreferences("VoltCheckSettings", MODE_PRIVATE);
        int theme = prefs.getInt("theme", 2); // Default: System Default
        
        switch (theme) {
            case 0: // Light
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                break;
            case 1: // Dark
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                break;
            case 2: // System Default
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
                break;
        }
    }

    private void installCrashHandler() {
        final Thread.UncaughtExceptionHandler defaultHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                StringWriter sw = new StringWriter();
                throwable.printStackTrace(new PrintWriter(sw));
                String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
                File crashFile = new File(getFilesDir(), "last_crash.txt");
                try (FileWriter writer = new FileWriter(crashFile, false)) {
                    writer.write("Time: " + timestamp + "\nThread: " + thread.getName() + "\n\n" + sw.toString());
                }
            } catch (Exception e) {
                Log.e(TAG, "Failed to write crash log: " + e.getMessage());
            }
            if (defaultHandler != null) {
                defaultHandler.uncaughtException(thread, throwable);
            }
        });
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleHelper.onAttach(base, "en"));
    }
}
