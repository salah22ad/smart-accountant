package com.hpp.accountantpro.utils;

import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** P2-4: مجموعة خيوط مشتركة بدل المسرّبات المهدرة في كل شاشة. */
public final class AppExecutors {
    private static final class Holder { static final AppExecutors INSTANCE = new AppExecutors(); }
    private final ExecutorService io;
    private final ExecutorService disk;
    private final Handler main;
    private AppExecutors() {
        int procs = Math.max(2, Runtime.getRuntime().availableProcessors());
        io = Executors.newFixedThreadPool(procs);
        disk = Executors.newSingleThreadExecutor();
        main = new Handler(Looper.getMainLooper());
    }
    public static AppExecutors get() { return Holder.INSTANCE; }
    public ExecutorService io() { return io; }
    public ExecutorService disk() { return disk; }
    public void main(Runnable r) { main.post(r); }
}
