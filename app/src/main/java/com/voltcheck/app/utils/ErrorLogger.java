package com.voltcheck.app.utils;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight local error logger for background service & compatibility errors
 */
public class ErrorLogger {

    private static final String FILE_NAME = "error_log.txt";
    private static final int MAX_LINES = 100;

    public static synchronized void log(Context context, String tag, String message, Throwable throwable) {
        Log.e(tag, message, throwable);
        if (context == null) return;
        try {
            File file = new File(context.getFilesDir(), FILE_NAME);
            List<String> lines = new ArrayList<>();
            if (file.exists()) {
                try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        lines.add(line);
                    }
                }
            }

            String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
            String errorDetail = throwable != null ? " | " + throwable.getClass().getSimpleName() + ": " + throwable.getMessage() : "";
            lines.add(timestamp + " [" + tag + "] " + message + errorDetail);

            if (lines.size() > MAX_LINES) {
                lines = lines.subList(lines.size() - MAX_LINES, lines.size());
            }

            try (FileWriter writer = new FileWriter(file, false)) {
                for (String l : lines) {
                    writer.write(l + "\n");
                }
            }
        } catch (Exception ignored) {
        }
    }
}
