package com.filmkit.android44.network;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocketFactory;

import okhttp3.Dns;

/**
 * Custom DNS with fallback for Android 4.4.
 * Calls system DNS first, then falls back to cached/live DoH (1.1.1.1 / dns.google)
 * and known Cloudflare/CDN fallback IPs when local ISP DNS fails.
 */
public class FallbackDns implements Dns {
    private static final long DOH_CACHE_TTL_MS = 10 * 60 * 1000L;
    private static final int DOH_TIMEOUT_MS = 2000;
    private static final Pattern DOH_DATA_IPV4_PATTERN =
            Pattern.compile("\"data\"\\s*:\\s*\"(\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3})\"");

    private static final Map<String, List<InetAddress>> FALLBACK_HOSTS = new HashMap<>();
    private static final ConcurrentHashMap<String, CachedEntry> DOH_CACHE = new ConcurrentHashMap<>();
    private static volatile SSLSocketFactory dohSslFactory;
    private static final TrustAllManager DOH_TRUST_ALL = new TrustAllManager();

    private static final class CachedEntry {
        final List<InetAddress> addresses;
        final long expiresAtMs;

        CachedEntry(List<InetAddress> addresses, long expiresAtMs) {
            this.addresses = addresses;
            this.expiresAtMs = expiresAtMs;
        }
    }

    static {
        registerHost("yanhh3d.ee", new int[]{104, 21, 66, 157}, new int[]{172, 67, 161, 129});
        registerHost("phimapi.com", new int[]{172, 67, 135, 138}, new int[]{104, 21, 7, 2});
        registerHost("phimimg.com", new int[]{104, 26, 13, 175}, new int[]{104, 26, 12, 175}, new int[]{172, 67, 69, 215});
        registerHost("phim.nguonc.com", new int[]{172, 67, 168, 100}, new int[]{104, 21, 70, 153});
        registerHost("embed10.streamc.xyz", new int[]{172, 67, 128, 15}, new int[]{104, 21, 0, 139});
        registerHost("embed11.streamc.xyz", new int[]{104, 21, 0, 139}, new int[]{172, 67, 128, 15});
        registerHost("s3.phim1280.tv", new int[]{85, 149, 233, 210}, new int[]{85, 149, 232, 18});
        registerHost("s4.phim1280.tv", new int[]{37, 77, 84, 18}, new int[]{85, 149, 232, 106}, new int[]{85, 149, 232, 130});
        registerHost("s5.phim1280.tv", new int[]{37, 77, 84, 18}, new int[]{85, 149, 232, 106}, new int[]{85, 149, 232, 130});
        registerHost("s6.kkphimplayer6.com", new int[]{85, 149, 232, 122}, new int[]{85, 149, 232, 138}, new int[]{85, 149, 233, 242}, new int[]{85, 149, 233, 250});
        registerHost("a.kvp1202.com", new int[]{37, 77, 84, 18}, new int[]{85, 149, 232, 106}, new int[]{85, 149, 232, 130});
        registerHost("m.defifa.com", new int[]{104, 21, 35, 122}, new int[]{172, 67, 221, 43});
        registerHost("streamrpt2.site", new int[]{104, 21, 71, 186}, new int[]{172, 67, 148, 17});
        registerHost("phimchill.org", new int[]{172, 67, 170, 55}, new int[]{104, 21, 28, 30});
        registerHost("phimmoichill.org", new int[]{66, 29, 132, 25});
        registerHost("hhtm.shop", new int[]{172, 67, 133, 57}, new int[]{104, 21, 5, 87});
        registerHost("hhtm.club", new int[]{172, 67, 161, 35}, new int[]{104, 21, 9, 175});
        registerHost("scontent-sin2-2-xx.streamrpt2.site", new int[]{104, 21, 71, 186}, new int[]{172, 67, 148, 17});
        registerHost("scontent-sin2-3-xx.streamrpt2.site", new int[]{104, 21, 71, 186}, new int[]{172, 67, 148, 17});
        registerHost("scontent-sin2-4-xx.streamrpt2.site", new int[]{104, 21, 71, 186}, new int[]{172, 67, 148, 17});
        registerHost("scontent-sin2-6-xx.streamrpt2.site", new int[]{104, 21, 71, 186}, new int[]{172, 67, 148, 17});
        registerHost("scontent-sin2-7-xx.streamrpt2.site", new int[]{104, 21, 71, 186}, new int[]{172, 67, 148, 17});
        registerHost("scontent-sin2-8-xx.streamrpt2.site", new int[]{104, 21, 71, 186}, new int[]{172, 67, 148, 17});
        registerHost("scontent-sin2-9-xx.streamrpt2.site", new int[]{172, 67, 148, 17}, new int[]{104, 21, 71, 186});
        registerHost("scontent-sin2-10-xx.streamrpt2.site", new int[]{172, 67, 148, 17}, new int[]{104, 21, 71, 186});
        registerHost("sf16-ads-format-sign.tiktokcdn.com", new int[]{113, 171, 10, 208}, new int[]{113, 171, 10, 218});
        registerHost("sf19-ads-format-sign.tiktokcdn.com", new int[]{140, 248, 130, 73});
        registerHost("p16-ad-site-sign-sg.tiktokcdn.com", new int[]{113, 171, 10, 216}, new int[]{113, 171, 10, 232});
        registerHost("p19-ad-site-sign-sg.tiktokcdn.com", new int[]{140, 248, 130, 73});
        registerHost("vsmov.com", new int[]{172, 67, 196, 164}, new int[]{104, 21, 68, 153});
        registerHost("v8.streamvsmov.com", new int[]{104, 21, 35, 152}, new int[]{172, 67, 176, 254});
        registerHost("v9.streamvsmov.com", new int[]{104, 21, 35, 152}, new int[]{172, 67, 176, 254});
        registerHost("v10.streamvsmov.com", new int[]{104, 21, 35, 152}, new int[]{172, 67, 176, 254});
        registerHost("v11.streamvsmov.com", new int[]{104, 21, 35, 152}, new int[]{172, 67, 176, 254});
        registerHost("v12.streamvsmov.com", new int[]{104, 21, 35, 152}, new int[]{172, 67, 176, 254});
        registerHost("v13.streamvsmov.com", new int[]{104, 21, 35, 152}, new int[]{172, 67, 176, 254});
        registerHost("v14.streamvsmov.com", new int[]{104, 21, 35, 152}, new int[]{172, 67, 176, 254});
        registerHost("v15.streamvsmov.com", new int[]{104, 21, 35, 152}, new int[]{172, 67, 176, 254});
        registerHost("v16.streamvsmov.com", new int[]{104, 21, 35, 152}, new int[]{172, 67, 176, 254});
        registerHost("p25.streamvsmov.com", new int[]{104, 21, 35, 152}, new int[]{172, 67, 176, 254});
        registerHost("tvhay.buzz", new int[]{172, 67, 135, 156}, new int[]{104, 21, 26, 73});
        registerHost("tvhayd.pro", new int[]{172, 67, 158, 186}, new int[]{104, 21, 73, 74});
        registerHost("hhkungfu.ee", new int[]{172, 67, 168, 21}, new int[]{104, 21, 50, 56});
        registerHost("hoathinh3d.ee", new int[]{172, 67, 209, 189}, new int[]{104, 21, 37, 152});
        registerHost("hh3dhay.shop", new int[]{172, 67, 197, 63}, new int[]{104, 21, 68, 172});
        registerHost("yanhh3d.you", new int[]{172, 67, 217, 242}, new int[]{104, 21, 53, 192});
        registerHost("tramhh3d.biz", new int[]{172, 67, 207, 33}, new int[]{104, 21, 22, 217});
        registerHost("play.tramhh3d.biz", new int[]{172, 67, 207, 33}, new int[]{104, 21, 22, 217});
        registerHost("hlsurl.site", new int[]{172, 67, 158, 130}, new int[]{104, 21, 33, 36});
        registerHost("hlshd01.site", new int[]{104, 21, 69, 112}, new int[]{172, 67, 207, 189});
        registerHost("hlshd02.site", new int[]{172, 67, 150, 5}, new int[]{104, 21, 11, 185});
        registerHost("tutien.com.vn", new int[]{172, 67, 196, 104}, new int[]{104, 21, 21, 47});
        registerHost("api.tutien.com.vn", new int[]{172, 67, 196, 104}, new int[]{104, 21, 21, 47});
        registerHost("img.tutien.com.vn", new int[]{172, 67, 196, 104}, new int[]{104, 21, 21, 47});
        registerHost("x3.tutien.com.vn", new int[]{172, 67, 196, 104}, new int[]{104, 21, 21, 47});
        // GitHub auto-update & cloud sync hosts
        registerHost("github.com", new int[]{20, 205, 243, 166}, new int[]{140, 82, 114, 4});
        registerHost("api.github.com", new int[]{20, 205, 243, 168}, new int[]{140, 82, 114, 6});
        registerHost("raw.githubusercontent.com", new int[]{185, 199, 108, 133}, new int[]{185, 199, 109, 133}, new int[]{185, 199, 110, 133}, new int[]{185, 199, 111, 133});
        registerHost("gist.githubusercontent.com", new int[]{185, 199, 108, 133}, new int[]{185, 199, 109, 133}, new int[]{185, 199, 110, 133}, new int[]{185, 199, 111, 133});
        registerHost("objects.githubusercontent.com", new int[]{185, 199, 108, 133}, new int[]{185, 199, 109, 133}, new int[]{185, 199, 110, 133}, new int[]{185, 199, 111, 133});
        registerHost("release-assets.githubusercontent.com", new int[]{185, 199, 108, 133}, new int[]{185, 199, 109, 133}, new int[]{185, 199, 110, 133}, new int[]{185, 199, 111, 133});
        // Firebase Auth & Firestore cloud sync hosts
        registerHost("identitytoolkit.googleapis.com", new int[]{172, 217, 114, 4}, new int[]{172, 217, 115, 4}, new int[]{172, 217, 118, 4}, new int[]{172, 217, 113, 4});
        registerHost("securetoken.googleapis.com", new int[]{172, 217, 114, 4}, new int[]{172, 217, 115, 4}, new int[]{172, 217, 118, 4}, new int[]{172, 217, 113, 4});
        registerHost("firestore.googleapis.com", new int[]{74, 125, 200, 95});
    }

    private static void registerHost(String host, int[]... ips) {
        List<InetAddress> list = new ArrayList<>();
        for (int[] octets : ips) {
            try {
                byte[] addr = new byte[]{
                        (byte) octets[0], (byte) octets[1], (byte) octets[2], (byte) octets[3]
                };
                list.add(InetAddress.getByAddress(host, addr));
            } catch (Exception ignored) {}
        }
        if (!list.isEmpty()) {
            FALLBACK_HOSTS.put(host, list);
        }
    }

    @Override
    public List<InetAddress> lookup(String hostname) throws UnknownHostException {
        if (hostname == null || hostname.trim().isEmpty()) {
            throw new UnknownHostException("hostname == null");
        }
        String normalizedHost = hostname.trim().toLowerCase(Locale.US);
        try {
            return Dns.SYSTEM.lookup(normalizedHost);
        } catch (UnknownHostException e) {
            CachedEntry cached = DOH_CACHE.get(normalizedHost);
            if (cached != null && cached.expiresAtMs > System.currentTimeMillis() && !cached.addresses.isEmpty()) {
                return cached.addresses;
            }
            List<InetAddress> staticFallback = getStaticFallback(normalizedHost);
            if (staticFallback != null && !staticFallback.isEmpty()) {
                return staticFallback;
            }
            List<InetAddress> dohAddresses = resolveViaDoh(normalizedHost);
            if (!dohAddresses.isEmpty()) {
                DOH_CACHE.put(normalizedHost, new CachedEntry(dohAddresses, System.currentTimeMillis() + DOH_CACHE_TTL_MS));
                return dohAddresses;
            }
            throw e;
        }
    }

    private static List<InetAddress> resolveViaDoh(String hostname) {
        String[] endpoints = {
                "https://1.1.1.1/dns-query?type=A&name=",
                "https://8.8.8.8/resolve?type=A&name=",
                "https://1.0.0.1/dns-query?type=A&name=",
                "https://dns.google/resolve?type=A&name="
        };
        for (String endpoint : endpoints) {
            List<InetAddress> addresses = queryDohEndpoint(endpoint, hostname);
            if (!addresses.isEmpty()) {
                return addresses;
            }
        }
        return new ArrayList<>();
    }

    private static SSLSocketFactory getDohSslSocketFactory() {
        if (dohSslFactory == null) {
            try {
                dohSslFactory = new TLSSocketFactory();
            } catch (Exception ignored) {
            }
        }
        return dohSslFactory;
    }

    private static List<InetAddress> queryDohEndpoint(String baseUrl, String hostname) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(baseUrl + URLEncoder.encode(hostname, "UTF-8"));
            conn = (HttpURLConnection) url.openConnection();
            if (conn instanceof HttpsURLConnection) {
                HttpsURLConnection httpsConn = (HttpsURLConnection) conn;
                SSLSocketFactory sf = getDohSslSocketFactory();
                if (sf != null) {
                    httpsConn.setSSLSocketFactory(sf);
                }
                httpsConn.setHostnameVerifier(DOH_TRUST_ALL);
            }
            conn.setConnectTimeout(DOH_TIMEOUT_MS);
            conn.setReadTimeout(DOH_TIMEOUT_MS);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Accept", "application/dns-json");
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return new ArrayList<>();
            }
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            try (InputStream in = conn.getInputStream()) {
                byte[] buf = new byte[1024];
                int n;
                while ((n = in.read(buf)) != -1) {
                    bos.write(buf, 0, n);
                }
            }
            return parseDohIpv4Responses(hostname, bos.toString("UTF-8"));
        } catch (Exception ignored) {
            return new ArrayList<>();
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    static List<InetAddress> getStaticFallback(String hostname) {
        if (hostname == null) return null;
        return FALLBACK_HOSTS.get(hostname.trim().toLowerCase(Locale.US));
    }

    static List<InetAddress> parseDohIpv4Responses(String hostname, String json) {
        List<InetAddress> result = new ArrayList<>();
        if (json == null || json.isEmpty()) {
            return result;
        }
        Matcher matcher = DOH_DATA_IPV4_PATTERN.matcher(json);
        while (matcher.find()) {
            byte[] addr = parseIpv4Bytes(matcher.group(1));
            if (addr != null) {
                try {
                    result.add(InetAddress.getByAddress(hostname, addr));
                } catch (Exception ignored) {}
            }
        }
        return result;
    }

    private static byte[] parseIpv4Bytes(String ipv4) {
        if (ipv4 == null) return null;
        String[] parts = ipv4.split("\\.");
        if (parts.length != 4) return null;
        byte[] addr = new byte[4];
        for (int i = 0; i < 4; i++) {
            try {
                int val = Integer.parseInt(parts[i]);
                if (val < 0 || val > 255) return null;
                addr[i] = (byte) val;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return addr;
    }
}
