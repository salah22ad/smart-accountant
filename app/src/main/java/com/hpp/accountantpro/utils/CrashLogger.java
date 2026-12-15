package com.hpp.accountantpro.utils;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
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
 * ويعرضه عند إعادة فتح التطبيق مع زر نسخ مباشر للتشخيص الدقيق.
 */
public class CrashLogger {

    private static final String CRASH_FILE_NAME = "last_crash_trace.txt";

    public static void install(Context context) {
        final Context appCtx = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler defaultHandler = Thread.getDefaultUncaughtExceptionHandler();

        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                StringWriter sw = new StringWriter();
                PrintWriter pw = new PrintWriter(sw);
                pw.println("=== SMART ACCOUNTANT CRASH REPORT ===");
                pw.println("Time   : " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
                pw.println("Thread : " + thread.getName());
                pw.println("-------------------------------------");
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
        File f = getCrashFile(activityContext);
        if (!f.exists() || f.length() == 0) return;

        StringBuilder sb = new StringBuilder();
        try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(f))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append("\n");
            }
        } catch (Exception e) {
            return;
        }
        final String trace = sb.toString();
        // حذف الملف بعد قراءته حتى لا يتكرر ظهوره
        //noinspection ResultOfMethodCallIgnored
        f.delete();

        new MaterialAlertDialogBuilder(activityContext)
                .setTitle("Crash Report (Debug)")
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
    }
}
