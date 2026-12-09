package com.filmkit.android44.network;

import android.util.Log;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.Socket;
import java.net.UnknownHostException;
import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;

import org.conscrypt.Conscrypt;

/**
 * Custom SSLSocketFactory to enable modern TLS 1.3 / TLS 1.2 (via Conscrypt BoringSSL on Android 4.4+)
 * and SNI (Server Name Indication).
 *
 * Fixes both:
 * - "SSL23_GET_SERVER_HELLO:sslv3 alert handshake failure" on GitHub/Fastly (requires AEAD GCM/TLS 1.3)
 * - "SSL23_GET_SERVER_HELLO:tlsv1 alert inappropriate fallback" on Cloudflare (strips TLS_FALLBACK_SCSV)
 */
public class TLSSocketFactory extends SSLSocketFactory {
    private static final String TAG = "TLSSocketFactory";
    private final SSLSocketFactory internalSSLSocketFactory;

    public static SSLContext createModernSslContext(TrustManager[] trustManagers)
            throws KeyManagementException, NoSuchAlgorithmException {
        SSLContext context = null;
        String[] protocols = {"TLSv1.3", "TLSv1.2", "TLS"};
        for (String proto : protocols) {
            try {
                context = SSLContext.getInstance(proto);
                break;
            } catch (NoSuchAlgorithmException ignored) {
            }
        }
        if (context == null) {
            context = SSLContext.getInstance("TLS");
        }
        context.init(null, trustManagers, new SecureRandom());
        return context;
    }

    public TLSSocketFactory() throws KeyManagementException, NoSuchAlgorithmException {
        TrustAllManager trustAll = new TrustAllManager();
        SSLContext context = createModernSslContext(new TrustManager[]{trustAll});
        internalSSLSocketFactory = context.getSocketFactory();
    }

    public TLSSocketFactory(TrustManager[] trustManagers) throws KeyManagementException, NoSuchAlgorithmException {
        SSLContext context = createModernSslContext(trustManagers);
        internalSSLSocketFactory = context.getSocketFactory();
    }

    public TLSSocketFactory(SSLContext context) {
        internalSSLSocketFactory = context.getSocketFactory();
    }

    @Override
    public String[] getDefaultCipherSuites() {
        return filterCiphers(internalSSLSocketFactory.getDefaultCipherSuites());
    }

    @Override
    public String[] getSupportedCipherSuites() {
        return filterCiphers(internalSSLSocketFactory.getSupportedCipherSuites());
    }

    @Override
    public Socket createSocket() throws IOException {
        return enableTLSOnSocket(internalSSLSocketFactory.createSocket(), null);
    }

    @Override
    public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
        return enableTLSOnSocket(internalSSLSocketFactory.createSocket(s, host, port, autoClose), host);
    }

    @Override
    public Socket createSocket(String host, int port) throws IOException, UnknownHostException {
        return enableTLSOnSocket(internalSSLSocketFactory.createSocket(host, port), host);
    }

    @Override
    public Socket createSocket(String host, int port, InetAddress localHost, int localPort) throws IOException, UnknownHostException {
        return enableTLSOnSocket(internalSSLSocketFactory.createSocket(host, port, localHost, localPort), host);
    }

    @Override
    public Socket createSocket(InetAddress host, int port) throws IOException {
        return enableTLSOnSocket(internalSSLSocketFactory.createSocket(host, port), host != null ? host.getHostName() : null);
    }

    @Override
    public Socket createSocket(InetAddress address, int port, InetAddress localAddress, int localPort) throws IOException {
        return enableTLSOnSocket(internalSSLSocketFactory.createSocket(address, port, localAddress, localPort), address != null ? address.getHostName() : null);
    }

    static String[] filterCiphers(String[] ciphers) {
        if (ciphers == null) return new String[0];
        List<String> list = new ArrayList<>();
        for (String c : ciphers) {
            if (c == null) continue;
            String upper = c.toUpperCase(Locale.US);
            // RFC 7507: TLS_FALLBACK_SCSV triggers "inappropriate fallback" alert from Cloudflare when sent with TLS < 1.3
            if (upper.contains("FALLBACK")) continue;
            if (upper.contains("NULL")) continue;
            if (upper.contains("EXPORT")) continue;
            if (upper.contains("ANON")) continue;
            list.add(c);
        }
        return list.toArray(new String[0]);
    }

    private static boolean isConscryptSocket(SSLSocket socket) {
        try {
            return Conscrypt.isConscrypt(socket);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private Socket enableTLSOnSocket(Socket socket, String host) {
        if (socket instanceof SSLSocket) {
            SSLSocket sslSocket = (SSLSocket) socket;
            boolean conscrypt = isConscryptSocket(sslSocket);

            // 1. Bật TLS 1.3 + TLS 1.2, loại bỏ giao thức cũ dễ lỗi fallback
            try {
                String[] supported = sslSocket.getSupportedProtocols();
                if (supported != null && supported.length > 0) {
                    List<String> suppList = Arrays.asList(supported);
                    List<String> modernProtocols = new ArrayList<>();
                    if (suppList.contains("TLSv1.3")) {
                        modernProtocols.add("TLSv1.3");
                    }
                    if (suppList.contains("TLSv1.2")) {
                        modernProtocols.add("TLSv1.2");
                    }
                    if (!modernProtocols.isEmpty()) {
                        sslSocket.setEnabledProtocols(modernProtocols.toArray(new String[0]));
                    } else {
                        List<String> fallbackProtocols = new ArrayList<>();
                        for (String p : supported) {
                            if (!"SSLv3".equalsIgnoreCase(p)) fallbackProtocols.add(p);
                        }
                        sslSocket.setEnabledProtocols(fallbackProtocols.toArray(new String[0]));
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "Error setting enabled protocols", e);
            }

            // 2. Cipher suites: Conscrypt already ships modern TLS 1.3 + TLS 1.2 AEAD GCM/ChaCha20 defaults;
            // legacy Android 4.4 OpenSSL needs explicit filtering of TLS_FALLBACK_SCSV / weak suites.
            try {
                String[] baseCiphers = conscrypt
                        ? sslSocket.getEnabledCipherSuites()
                        : sslSocket.getSupportedCipherSuites();
                String[] filtered = filterCiphers(baseCiphers);
                if (filtered.length > 0) {
                    sslSocket.setEnabledCipherSuites(filtered);
                }
            } catch (Exception e) {
                Log.w(TAG, "Error filtering cipher suites", e);
            }

            // 3. Disable fallback SCSV flag on legacy sockets via reflection if present
            if (!conscrypt) {
                try {
                    Method setTlsFallbackScsv = sslSocket.getClass().getMethod("setTlsFallbackScsv", boolean.class);
                    setTlsFallbackScsv.invoke(sslSocket, false);
                } catch (Exception ignored) {
                }
            }

            // 4. CRITICAL FOR GITHUB / FASTLY / CLOUDFLARE ON ANDROID 4.4: SNI (Server Name Indication)
            if (host != null && !host.isEmpty()) {
                if (conscrypt) {
                    try {
                        Conscrypt.setHostname(sslSocket, host);
                        Conscrypt.setUseSessionTickets(sslSocket, true);
                    } catch (Throwable ignored) {
                    }
                } else {
                    try {
                        Method setHostname = sslSocket.getClass().getMethod("setHostname", String.class);
                        setHostname.invoke(sslSocket, host);
                    } catch (Exception ignored) {
                    }
                    try {
                        Method setUseSessionTickets = sslSocket.getClass().getMethod("setUseSessionTickets", boolean.class);
                        setUseSessionTickets.invoke(sslSocket, true);
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        return socket;
    }
}
