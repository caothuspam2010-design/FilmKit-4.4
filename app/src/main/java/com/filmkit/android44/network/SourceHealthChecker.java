package com.filmkit.android44.network;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Concurrently probes all 8 active FilmKit movie sources + Firebase Cloud Sync
 * and reports HTTP reachability and response latency in milliseconds.
 */
public final class SourceHealthChecker {

    public static final class Endpoint {
        public final String name;
        public final String url;
        public final boolean strictTls;

        public Endpoint(String name, String url, boolean strictTls) {
            this.name = name;
            this.url = url;
            this.strictTls = strictTls;
        }
    }

    public static final class SourceStatus {
        public final String name;
        public final String url;
        public final boolean online;
        public final int httpCode;
        public final long latencyMs;
        public final String detail;

        public SourceStatus(String name, String url, boolean online, int httpCode, long latencyMs, String detail) {
            this.name = name;
            this.url = url;
            this.online = online;
            this.httpCode = httpCode;
            this.latencyMs = latencyMs;
            this.detail = detail != null ? detail : "";
        }
    }

    public interface Callback {
        void onComplete(List<SourceStatus> statuses);
    }

    private static final List<Endpoint> DEFAULT_ENDPOINTS;

    static {
        List<Endpoint> list = new ArrayList<>();
        list.add(new Endpoint("🎬 PhimAPI / KKPhim", "https://phimapi.com/danh-sach/phim-moi-cap-nhat?page=1", false));
        list.add(new Endpoint("⛩️ HHTM.shop", "https://hhtm.shop/", false));
        list.add(new Endpoint("🐲 HH3DHay.shop", "https://hh3dhay.shop/", false));
        list.add(new Endpoint("🐼 YanHH3D.you", "https://yanhh3d.you/", false));
        list.add(new Endpoint("🗡️ Tu Tiên TV", "https://api.tutien.com.vn/v1/movies?page=1&limit=1", false));
        list.add(new Endpoint("🔥 Trạm HH3D", "https://tramhh3d.biz/", false));
        list.add(new Endpoint("🎥 PhimMoi (vsmov)", "https://vsmov.com/", false));
        list.add(new Endpoint("📺 TVHay", "https://tvhay.buzz/", false));
        list.add(new Endpoint("☁️ Đồng bộ Firebase (TLS Chuẩn)", "https://firestore.googleapis.com/", true));
        DEFAULT_ENDPOINTS = Collections.unmodifiableList(list);
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public static List<Endpoint> getDefaultEndpoints() {
        return DEFAULT_ENDPOINTS;
    }

    public void checkAllAsync(final Callback callback) {
        if (callback == null) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<SourceStatus> results = checkAllSync();
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        callback.onComplete(results);
                    }
                });
            }
        }, "FilmKit-HealthCheck").start();
    }

    public List<SourceStatus> checkAllSync() {
        final OkHttpClient normalClient = ApiClient.getInstance().getOkHttpClient()
                .newBuilder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(6, TimeUnit.SECONDS)
                .build();
        final OkHttpClient strictClient = ApiClient.getInstance().getStrictOkHttpClient()
                .newBuilder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(6, TimeUnit.SECONDS)
                .build();

        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Future<SourceStatus>> futures = new ArrayList<>();
        for (final Endpoint ep : DEFAULT_ENDPOINTS) {
            futures.add(pool.submit(new Callable<SourceStatus>() {
                @Override
                public SourceStatus call() {
                    return probeEndpoint(ep.strictTls ? strictClient : normalClient, ep);
                }
            }));
        }

        List<SourceStatus> out = new ArrayList<>();
        for (int i = 0; i < futures.size(); i++) {
            Endpoint ep = DEFAULT_ENDPOINTS.get(i);
            try {
                out.add(futures.get(i).get(9, TimeUnit.SECONDS));
            } catch (Exception e) {
                out.add(new SourceStatus(ep.name, ep.url, false, 0, 0L, "Hết thời gian chờ"));
            }
        }
        pool.shutdownNow();
        return out;
    }

    static SourceStatus probeEndpoint(OkHttpClient client, Endpoint ep) {
        long start = System.currentTimeMillis();
        Response resp = null;
        try {
            Request req = new Request.Builder()
                    .url(ep.url)
                    .get()
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 4.4.2; FilmKit) AppleWebKit/537.36")
                    .build();
            resp = client.newCall(req).execute();
            long elapsed = Math.max(1L, System.currentTimeMillis() - start);
            int code = resp.code();
            // Firestore root returns 404/401 when reachable without path, which confirms TLS + reachability
            boolean ok = ep.strictTls
                    ? (code >= 200 && code < 500)
                    : (code >= 200 && code < 400);
            String note = ok ? ("Hoạt động (" + elapsed + "ms)") : ("HTTP " + code);
            return new SourceStatus(ep.name, ep.url, ok, code, elapsed, note);
        } catch (Exception e) {
            long elapsed = Math.max(1L, System.currentTimeMillis() - start);
            String msg = (e.getMessage() != null && !e.getMessage().trim().isEmpty())
                    ? e.getMessage().trim()
                    : "Không kết nối được";
            if (msg.length() > 60) {
                msg = msg.substring(0, 60) + "...";
            }
            return new SourceStatus(ep.name, ep.url, false, 0, elapsed, msg);
        } finally {
            if (resp != null) {
                try {
                    resp.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    public static String formatReport(List<SourceStatus> statuses) {
        if (statuses == null || statuses.isEmpty()) {
            return "Chưa có dữ liệu kiểm tra.";
        }
        int onlineCount = 0;
        StringBuilder sb = new StringBuilder();
        for (SourceStatus s : statuses) {
            if (s.online) onlineCount++;
            sb.append(s.online ? "✅ " : "❌ ")
                    .append(s.name)
                    .append("\n    ")
                    .append(s.detail)
                    .append("\n");
        }
        return "Trạng thái: " + onlineCount + "/" + statuses.size() + " dịch vụ đang hoạt động\n\n" + sb.toString().trim();
    }
}
