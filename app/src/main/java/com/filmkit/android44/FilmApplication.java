package com.filmkit.android44;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.multidex.MultiDex;
import androidx.multidex.MultiDexApplication;

import com.filmkit.android44.network.ApiClient;
import com.filmkit.android44.network.StrictTrustManager;
import com.filmkit.android44.network.TLSSocketFactory;
import com.filmkit.android44.network.TrustAllManager;
import com.filmkit.android44.util.AppErrorLogger;

import org.conscrypt.Conscrypt;

import java.security.Security;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;

public class FilmApplication extends MultiDexApplication {
    private static final String TAG = "FilmApplication";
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

        // Install Conscrypt (BoringSSL TLS 1.3 + TLS 1.2 AEAD GCM/ChaCha20) BEFORE any SSLContext/OkHttp init
        // Fixes SSL23_GET_SERVER_HELLO:sslv3 alert handshake failure on Android 4.4.2 (GitHub/Fastly/Cloudflare)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            try {
                Security.insertProviderAt(Conscrypt.newProvider(), 1);
            } catch (Throwable t) {
                Log.w(TAG, "Conscrypt provider unavailable, falling back to system TLS", t);
                AppErrorLogger.logError(this, AppErrorLogger.CATEGORY_SOURCE,
                        "Conscrypt Init", "Không nạp được thư viện Conscrypt TLS", t.toString());
            }
        }

        // Globally set default SSLContext & SSLSocketFactory for HttpsURLConnection and ExoPlayer
        try {
            TrustAllManager trustAll = new TrustAllManager();
            SSLContext modernCtx = TLSSocketFactory.createModernSslContext(new TrustManager[]{trustAll});
            SSLContext.setDefault(modernCtx);
            TLSSocketFactory tlsSocketFactory = new TLSSocketFactory(modernCtx);
            HttpsURLConnection.setDefaultSSLSocketFactory(tlsSocketFactory);
            HttpsURLConnection.setDefaultHostnameVerifier(trustAll);
        } catch (Exception e) {
            Log.e(TAG, "Error configuring global TLS 1.2/1.3", e);
            AppErrorLogger.logError(this, AppErrorLogger.CATEGORY_SOURCE,
                    "TLS Init", "Lỗi cấu hình TLS 1.2/1.3 mặc định", e.toString());
        }

        // Initialize bundled modern Root CAs (GTS, DigiCert, Sectigo, ISRG, GlobalSign) BEFORE ApiClient
        // so Firebase Auth, Firestore, and GitHub Auto-Updater enforce strict TLS verification on Android 4.4
        StrictTrustManager.init(this);

        // Pre-initialize ApiClient AFTER Conscrypt & StrictTrustManager are registered
        ApiClient.getInstance();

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
