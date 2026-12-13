package com.jarvis.app;

import android.app.Application;

public class JarvisApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            CrashLog.record(this, "CIERRE de Jarvis (hilo " + t.getName() + ")", e);
            if (prev != null) prev.uncaughtException(t, e);
        });
    }
}
