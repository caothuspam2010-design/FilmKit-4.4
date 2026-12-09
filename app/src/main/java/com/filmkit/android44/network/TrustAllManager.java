package com.filmkit.android44.network;

import java.security.cert.X509Certificate;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.SSLSession;
import javax.net.ssl.X509TrustManager;

/**
 * TrustManager and HostnameVerifier designed for Android 4.4 KitKat.
 * Android 4.4's system trust store lacks modern CAs (Google Trust Services, Let's Encrypt ISRG Root X1, Cloudflare).
 * This manager allows Android 4.4 to communicate with modern HTTPS endpoints without CertPathValidatorException.
 */
public class TrustAllManager implements X509TrustManager, HostnameVerifier {

    @Override
    public void checkClientTrusted(X509Certificate[] chain, String authType) {
        // Trust all client certificates
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String authType) {
        // Trust all modern server certificates (Google Trust Services, Cloudflare, Let's Encrypt)
    }

    @Override
    public X509Certificate[] getAcceptedIssuers() {
        return new X509Certificate[0];
    }

    @Override
    public boolean verify(String hostname, SSLSession session) {
        // Allow all hostnames on Android 4.4
        return true;
    }
}
