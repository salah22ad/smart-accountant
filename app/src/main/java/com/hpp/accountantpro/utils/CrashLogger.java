package com.hpp.accountantpro.utils;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.util.Log;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * مسجّل أعطال داخلي يلتقط أي استثناء غير معالج ويحفظ الـ Stack Trace الكامل
 * ويعرضه عند إعادة فتح التطبيق بأمان تام (دون أن يتسبب أبداً في حلقة انهيار).
 */
public class CrashLogger {

    private static final String TAG = "CrashLogger";
    private static final String CRASH_FILE_NAME = "last_crash_trace.txt";

    public static void install(Context context) {
        final Context appCtx = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler defaultHandler = Thread.getDefaultUncaughtExceptionHandler();

        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                StringWriter sw = new StringWriter();
                PrintWriter pw = new PrintWriter(sw);
                pw.println("=== SAFI PRO CRASH REPORT ===");
                pw.println("Time   : " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
                pw.println("Thread : " + thread.getName());
                pw.println("-----------------------------");
                throwable.printStackTrace(pw);
                pw.flush();
                saveCrashText(appCtx, sw.toString());
            } catch (Throwable ignored) {}

            if (defaultHandler != null) {
                defaultHandler.uncaughtException(thread, throwable);
            }
        });
    }

    private static File getCrashFile(Context context) {
        return new File(context.getFilesDir(), CRASH_FILE_NAME);
    }

    private static void saveCrashText(Context context, String text) {
        try (FileWriter fw = new FileWriter(getCrashFile(context), false)) {
            fw.write(text);
            fw.flush();
        } catch (Throwable ignored) {}
    }

    public static void showPendingCrashIfAny(Context activityContext) {
        if (activityContext == null) return;
        File f = getCrashFile(activityContext);
        if (!f.exists() || f.length() == 0) return;

        StringBuilder sb = new StringBuilder();
        try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(f))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append("\n");
            }
        } catch (Exception e) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
            return;
        }
        // حذف الملف فوراً قبل أي عملية UI لمنع تكرار أو حلقة انهيار نهائياً
        //noinspection ResultOfMethodCallIgnored
        f.delete();

        final String trace = sb.toString();
        try {
            new MaterialAlertDialogBuilder(activityContext)
                    .setTitle("Crash Report")
                    .setMessage(trace.length() > 3500 ? trace.substring(0, 3500) : trace)
                    .setPositiveButton("Copy", (d, w) -> {
                        ClipboardManager cm = (ClipboardManager) activityContext.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("CrashTrace", trace));
                            Toast.makeText(activityContext, "Copied", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("Close", null)
                    .show();
        } catch (Throwable t) {
            Log.e(TAG, "Unable to show crash report dialog safely", t);
        }
    }
}
