package com.filmkit.android44;

import android.content.Context;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.multidex.MultiDex;
import androidx.multidex.MultiDexApplication;

import com.filmkit.android44.network.ApiClient;
import com.filmkit.android44.util.AppErrorLogger;

public class FilmApplication extends MultiDexApplication {
    private static FilmApplication instance;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        MultiDex.install(this);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;

        // Enable vector drawables on KitKat
        AppCompatDelegate.setCompatVectorFromResourcesEnabled(true);

        // Pre-initialize ApiClient to configure TLS 1.2
        ApiClient.getInstance();

        // Globally set default SSLSocketFactory for all HttpsURLConnection (ExoPlayer DefaultHttpDataSource)
        try {
            com.filmkit.android44.network.TLSSocketFactory tlsSocketFactory = new com.filmkit.android44.network.TLSSocketFactory();
            com.filmkit.android44.network.TrustAllManager trustAll = new com.filmkit.android44.network.TrustAllManager();
            javax.net.ssl.HttpsURLConnection.setDefaultSSLSocketFactory(tlsSocketFactory);
            javax.net.ssl.HttpsURLConnection.setDefaultHostnameVerifier(trustAll);
        } catch (Exception e) {
            android.util.Log.e("FilmApplication", "Error configuring global TLS 1.2", e);
            AppErrorLogger.logError(this, AppErrorLogger.CATEGORY_SOURCE,
                    "TLS 1.2 Init", "Lỗi cấu hình TLS 1.2 mặc định", e.toString());
        }

        final Thread.UncaughtExceptionHandler defaultHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable ex) {
                android.util.Log.e("FilmKitCrash", "FATAL CRASH on thread " + thread.getName(), ex);
                try {
                    AppErrorLogger.getInstance(FilmApplication.this)
                            .recordCrash("FilmKit Uncaught Crash", thread, ex);
                } catch (Throwable ignored) {
                }
                if (defaultHandler != null) {
                    defaultHandler.uncaughtException(thread, ex);
                }
            }
        });
    }

    public static FilmApplication getInstance() {
        return instance;
    }
}
