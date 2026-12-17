package com.filmkit.android44.network;

import android.content.Context;
import android.util.Log;

import com.filmkit.android44.R;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/**
 * Strict RFC-compliant X509TrustManager that combines the Android platform trust store
 * with bundled modern Root CAs (Google Trust Services, ISRG/Let's Encrypt, DigiCert,
 * Sectigo, GlobalSign, USERTrust, Amazon) from res/raw/trusted_roots.pem.
 *
 * Enables genuine HTTPS certificate + hostname verification on Android 4.4 KitKat
 * for sensitive endpoints (Firebase Auth, Cloud Firestore, GitHub Auto-Updater)
 * without trusting self-signed or MITM certificates.
 */
public final class StrictTrustManager implements X509TrustManager {
    private static final String TAG = "StrictTrustManager";
    private static volatile StrictTrustManager sharedInstance;

    private final List<X509TrustManager> delegates;
    private final X509Certificate[] acceptedIssuers;

    public static synchronized void init(Context context) {
        if (context == null) return;
        InputStream in = null;
        try {
            in = context.getApplicationContext().getResources().openRawResource(R.raw.trusted_roots);
            sharedInstance = fromPemStream(in);
        } catch (Throwable t) {
            Log.e(TAG, "Failed to load bundled trusted_roots.pem; falling back to system trust store", t);
            sharedInstance = createSystemOnly();
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    public static StrictTrustManager getOrCreateDefault() {
        StrictTrustManager current = sharedInstance;
        if (current != null) {
            return current;
        }
        synchronized (StrictTrustManager.class) {
            if (sharedInstance == null) {
                sharedInstance = createSystemOnly();
            }
            return sharedInstance;
        }
    }

    public static StrictTrustManager fromPemStream(InputStream pemStream) throws Exception {
        List<X509TrustManager> list = new ArrayList<>();
        if (pemStream != null) {
            X509TrustManager bundled = buildBundledTrustManager(pemStream);
            if (bundled != null) {
                list.add(bundled);
            }
        }
        X509TrustManager systemTm = buildSystemTrustManager();
        if (systemTm != null) {
            list.add(systemTm);
        }
        if (list.isEmpty()) {
            throw new IllegalStateException("No X509TrustManager available");
        }
        return new StrictTrustManager(list);
    }

    private static StrictTrustManager createSystemOnly() {
        List<X509TrustManager> list = new ArrayList<>();
        X509TrustManager systemTm = buildSystemTrustManager();
        if (systemTm != null) {
            list.add(systemTm);
        }
        return new StrictTrustManager(list);
    }

    private StrictTrustManager(List<X509TrustManager> delegates) {
        this.delegates = delegates;
        List<X509Certificate> issuers = new ArrayList<>();
        for (X509TrustManager tm : delegates) {
            X509Certificate[] arr = tm.getAcceptedIssuers();
            if (arr != null && arr.length > 0) {
                issuers.addAll(Arrays.asList(arr));
            }
        }
        this.acceptedIssuers = issuers.toArray(new X509Certificate[0]);
    }

    @Override
    public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
        CertificateException lastError = null;
        for (X509TrustManager tm : delegates) {
            try {
                tm.checkClientTrusted(chain, authType);
                return;
            } catch (CertificateException e) {
                lastError = e;
            }
        }
        throw lastError != null ? lastError : new CertificateException("Client certificate untrusted");
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
        if (chain == null || chain.length == 0) {
            throw new CertificateException("Empty server certificate chain");
        }
        CertificateException lastError = null;
        for (X509TrustManager tm : delegates) {
            try {
                tm.checkServerTrusted(chain, authType);
                return;
            } catch (CertificateException e) {
                lastError = e;
            }
        }
        throw lastError != null ? lastError : new CertificateException("Server certificate untrusted");
    }

    @Override
    public X509Certificate[] getAcceptedIssuers() {
        return acceptedIssuers.clone();
    }

    public int getTrustedRootCount() {
        return acceptedIssuers.length;
    }

    private static X509TrustManager buildBundledTrustManager(InputStream pemStream) throws Exception {
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        Collection<? extends Certificate> certs = cf.generateCertificates(new BufferedInputStream(pemStream));
        if (certs == null || certs.isEmpty()) {
            return null;
        }
        KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
        ks.load(null, null);
        int idx = 0;
        for (Certificate cert : certs) {
            ks.setCertificateEntry("ca_" + (idx++), cert);
        }
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(ks);
        return extractX509(tmf.getTrustManagers());
    }

    private static X509TrustManager buildSystemTrustManager() {
        try {
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init((KeyStore) null);
            return extractX509(tmf.getTrustManagers());
        } catch (Throwable t) {
            return null;
        }
    }

    private static X509TrustManager extractX509(TrustManager[] managers) {
        if (managers == null) return null;
        for (TrustManager tm : managers) {
            if (tm instanceof X509TrustManager) {
                return (X509TrustManager) tm;
            }
        }
        return null;
    }
}
