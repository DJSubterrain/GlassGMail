package com.glassmail;

import android.app.Application;

public class GlassApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        CrashLog.install(this);
    }
}
