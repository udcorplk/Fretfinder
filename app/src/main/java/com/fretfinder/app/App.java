package com.fretfinder.app;

import android.app.Application;

/** Starts the crash recorder before any screen opens. */
public class App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        CrashLog.install(this);
    }
}
