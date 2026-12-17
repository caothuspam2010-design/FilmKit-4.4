package com.filmkit.android44.network;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.filmkit.android44.model.MovieDetailResponse;
import com.filmkit.android44.model.MovieItem;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.TrustManager;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.ConnectionSpec;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okhttp3.TlsVersion;

public class ApiClient {
    private static final String TAG = "ApiClient";
    private static final String USER_AGENT = "FilmKit/1.0 (Android KitKat 4.4)";

    private static ApiClient instance;
    private final OkHttpClient okHttpClient;
    private final OkHttpClient streamingOkHttpClient;
    private final OkHttpClient strictOkHttpClient;
    private final Gson gson;
    private final Handler mainHandler;

    public interface ApiCallback<T> {
        void onSuccess(T result);
        void onError(String errorMessage);
    }

    private ApiClient() {
        mainHandler = new Handler(Looper.getMainLooper());
        gson = new Gson();

        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .dns(new FallbackDns())
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true);

        // Hỗ trợ TLS 1.3 & TLS 1.2 (Conscrypt BoringSSL + chứng chỉ hiện đại GitHub/Fastly/Cloudflare/GTS) trên Android 4.4
        try {
            TrustAllManager trustAllManager = new TrustAllManager();
            TLSSocketFactory tlsSocketFactory = new TLSSocketFactory(new TrustManager[]{trustAllManager});
            builder.sslSocketFactory(tlsSocketFactory, trustAllManager);
            builder.hostnameVerifier(trustAllManager);
            builder.protocols(Collections.singletonList(Protocol.HTTP_1_1));

            ConnectionSpec modernTlsSpec = new ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
                    .tlsVersions(TlsVersion.TLS_1_3, TlsVersion.TLS_1_2)
                    .allEnabledCipherSuites()
                    .build();

            builder.connectionSpecs(Arrays.asList(modernTlsSpec, ConnectionSpec.CLEARTEXT));
        } catch (Exception e) {
            Log.e(TAG, "Error enabling TLS/SSL support", e);
        }

        okHttpClient = builder.build();
        streamingOkHttpClient = okHttpClient.newBuilder()
                .protocols(Collections.singletonList(Protocol.HTTP_1_1))
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .retryOnConnectionFailure(true)
                .build();

        // Strict TLS OkHttpClient (verifies X.509 cert chain against bundled modern Root CAs + system CAs
        // and enforces strict RFC-2818 hostname verification) for Firebase Auth, Firestore, and GitHub Updater
        OkHttpClient.Builder strictBuilder = new OkHttpClient.Builder()
                .dns(new FallbackDns())
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .retryOnConnectionFailure(true)
                .protocols(Collections.singletonList(Protocol.HTTP_1_1));
        try {
            StrictTrustManager strictTrustManager = StrictTrustManager.getOrCreateDefault();
            TLSSocketFactory strictSocketFactory = new TLSSocketFactory(new TrustManager[]{strictTrustManager});
            strictBuilder.sslSocketFactory(strictSocketFactory, strictTrustManager);
            ConnectionSpec strictModernTls = new ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
                    .tlsVersions(TlsVersion.TLS_1_3, TlsVersion.TLS_1_2)
                    .allEnabledCipherSuites()
                    .build();
            strictBuilder.connectionSpecs(Arrays.asList(strictModernTls, ConnectionSpec.CLEARTEXT));
        } catch (Exception e) {
            Log.e(TAG, "Error configuring strict TLS OkHttpClient", e);
        }
        strictOkHttpClient = strictBuilder.build();
    }

    public static synchronized ApiClient getInstance() {
        if (instance == null) {
            instance = new ApiClient();
        }
        return instance;
    }

    public OkHttpClient getOkHttpClient() {
        return okHttpClient;
    }

    public OkHttpClient getStreamingOkHttpClient() {
        return streamingOkHttpClient;
    }

    /**
     * Returns an OkHttpClient enforcing strict X.509 certificate + hostname verification
     * (using bundled modern Root CAs + platform CAs over Conscrypt TLS 1.3/1.2).
     * Use for Firebase Auth, Firestore sync, and GitHub auto-update requests.
     */
    public OkHttpClient getStrictOkHttpClient() {
        return strictOkHttpClient;
    }

    public void getLatestMovies(int page, final ApiCallback<List<MovieItem>> callback) {
        fetchMovieList("https://phimapi.com/danh-sach/phim-moi-cap-nhat?page=" + page, callback);
    }

    public void getSingleMovies(int page, final ApiCallback<List<MovieItem>> callback) {
        fetchMovieList("https://phimapi.com/v1/api/danh-sach/phim-le?page=" + page, callback);
    }

    public void getSeriesMovies(int page, final ApiCallback<List<MovieItem>> callback) {
        fetchMovieList("https://phimapi.com/v1/api/danh-sach/phim-bo?page=" + page, callback);
    }

    public void getAnimeMovies(int page, final ApiCallback<List<MovieItem>> callback) {
        fetchMovieList("https://phimapi.com/v1/api/danh-sach/hoat-hinh?page=" + page, callback);
    }

    public void getThuyetMinhMovies(int page, final ApiCallback<List<MovieItem>> callback) {
        fetchMovieList("https://phimapi.com/v1/api/danh-sach/phim-thuyet-minh?page=" + page, callback);
    }

    public void getLongTiengMovies(int page, final ApiCallback<List<MovieItem>> callback) {
        fetchMovieList("https://phimapi.com/v1/api/danh-sach/phim-long-tieng?page=" + page, callback);
    }

    public void getTheaterMovies(int page, final ApiCallback<List<MovieItem>> callback) {
        fetchMovieList("https://phimapi.com/v1/api/danh-sach/phim-chieu-rap?page=" + page, callback);
    }

    public void getCategoryMovies(String categorySlug, int page, final ApiCallback<List<MovieItem>> callback) {
        if (categorySlug == null || categorySlug.trim().isEmpty()) {
            getLatestMovies(page, callback);
            return;
        }
        fetchMovieList("https://phimapi.com/v1/api/the-loai/" + categorySlug.trim() + "?page=" + page, callback);
    }

    /**
     * Nguồn Hoạt Hình Thuyết Minh: Lọc các bộ phim hoạt hình / 3D có thuyết minh tiếng Việt.
     */
    public void getAnimeThuyetMinhMovies(final ApiCallback<List<MovieItem>> callback) {
        getThuyetMinhMovies(1, new ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(final List<MovieItem> p1List) {
                final List<MovieItem> filtered = new ArrayList<>();
                if (p1List != null) {
                    for (MovieItem m : p1List) {
                        if (m != null && m.isAnimation()) {
                            filtered.add(m);
                        }
                    }
                }

                addCurated3DIfMissing(filtered, "tien-nghich", "Tiên Nghịch", "Tập 164 [4K]", "https://phimimg.com/upload/vod/20230925-1/1e626e27ab6f675840bf24cf16154117.jpg");
                addCurated3DIfMissing(filtered, "dau-pha-thuong-khung-phan-5", "Đấu Phá Thương Khung (Phần 5)", "Tập 218 [4K]", "https://phimimg.com/upload/vod/20230903-1/c9f28df622956beeb59cfd417757ee92.jpg");
                addCurated3DIfMissing(filtered, "muc-than-ky", "Mục Thần Ký", "Tập 111 [4K]", "https://phimimg.com/upload/vod/20241027-1/7cfd3e8e2fa5349e5d6fece1a54fa2f8.jpg");
                addCurated3DIfMissing(filtered, "pham-nhan-tu-tien", "Phàm Nhân Tu Tiên", "Tập 197 [4K]", "https://phimimg.com/upload/vod/20230903-1/7df63071d79c629ad59f518e3f94ba00.jpg");

                if (filtered.size() < 8) {
                    getThuyetMinhMovies(2, new ApiCallback<List<MovieItem>>() {
                        @Override
                        public void onSuccess(List<MovieItem> p2List) {
                            if (p2List != null) {
                                for (MovieItem m : p2List) {
                                    if (m != null && m.isAnimation() && !containsSlug(filtered, m.getSlug())) {
                                        filtered.add(m);
                                    }
                                }
                            }
                            postSuccess(callback, filtered);
                        }

                        @Override
                        public void onError(String errorMessage) {
                            postSuccess(callback, filtered);
                        }
                    });
                } else {
                    postSuccess(callback, filtered);
                }
            }

            @Override
            public void onError(String errorMessage) {
                postSuccess(callback, getCurated3DList());
            }
        });
    }

    /**
     * Nguồn Hoạt Hình Lồng Tiếng: Lọc các bộ phim hoạt hình / anime có lồng tiếng tiếng Việt.
     */
    public void getAnimeLongTiengMovies(final ApiCallback<List<MovieItem>> callback) {
        getLongTiengMovies(1, new ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(final List<MovieItem> p1List) {
                final List<MovieItem> filtered = new ArrayList<>();
                if (p1List != null) {
                    for (MovieItem m : p1List) {
                        if (m != null && m.isAnimation()) {
                            filtered.add(m);
                        }
                    }
                }

                if (filtered.size() < 10) {
                    getLongTiengMovies(2, new ApiCallback<List<MovieItem>>() {
                        @Override
                        public void onSuccess(List<MovieItem> p2List) {
                            if (p2List != null) {
                                for (MovieItem m : p2List) {
                                    if (m != null && m.isAnimation() && !containsSlug(filtered, m.getSlug())) {
                                        filtered.add(m);
                                    }
                                }
                            }
                            postSuccess(callback, filtered);
                        }

                        @Override
                        public void onError(String errorMessage) {
                            postSuccess(callback, filtered);
                        }
                    });
                } else {
                    postSuccess(callback, filtered);
                }
            }

            @Override
            public void onError(String errorMessage) {
                postError(callback, errorMessage);
            }
        });
    }

    /**
     * Nguồn Hoạt Hình 3D Trung Quốc & Tu Tiên đặc sắc.
     */
    public void getAnime3DMovies(final ApiCallback<List<MovieItem>> callback) {
        final List<MovieItem> list = getCurated3DList();
        getAnimeMovies(1, new ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (result != null) {
                    for (MovieItem m : result) {
                        if (m != null && !containsSlug(list, m.getSlug())) {
                            list.add(m);
                        }
                    }
                }
                postSuccess(callback, list);
            }

            @Override
            public void onError(String errorMessage) {
                postSuccess(callback, list);
            }
        });
    }

    private static boolean containsSlug(List<MovieItem> list, String slug) {
        if (list == null || slug == null) return false;
        for (MovieItem item : list) {
            if (item != null && slug.equalsIgnoreCase(item.getSlug())) return true;
        }
        return false;
    }

    private static void addCurated3DIfMissing(List<MovieItem> list, String slug, String name, String ep, String poster) {
        if (!containsSlug(list, slug)) {
            MovieItem item = new MovieItem();
            item.setSlug(slug);
            item.setName(name);
            item.setOriginName("Hoạt Hình 3D Thuyết Minh");
            item.setEpisodeCurrent(ep);
            item.setPosterUrl(poster);
            item.setQuality("4K 1080p");
            item.setLang("Vietsub + Thuyết Minh");
            item.setType("hoathinh");
            item.setYear(2025);
            list.add(0, item);
        }
    }

    public List<MovieItem> getCurated3DList() {
        List<MovieItem> list = new ArrayList<>();
        addCuratedItem(list, "tien-nghich", "Tiên Nghịch", "Tập 164/180 [4K]", "https://phimimg.com/upload/vod/20230925-1/1e626e27ab6f675840bf24cf16154117.jpg");
        addCuratedItem(list, "dau-pha-thuong-khung-phan-5", "Đấu Phá Thương Khung (Phần 5)", "Tập 218 [4K]", "https://phimimg.com/upload/vod/20230903-1/c9f28df622956beeb59cfd417757ee92.jpg");
        addCuratedItem(list, "muc-than-ky", "Mục Thần Ký", "Tập 111 [4K]", "https://phimimg.com/upload/vod/20241027-1/7cfd3e8e2fa5349e5d6fece1a54fa2f8.jpg");
        addCuratedItem(list, "thon-phe-tinh-khong", "Thôn Phệ Tinh Không", "Tập 246 [4K]", "https://phimimg.com/upload/vod/20230903-1/e59325603ca9b6f8f5370d046d3e9112.jpg");
        addCuratedItem(list, "gia-thien", "Già Thiên", "Tập 186 [4K]", "https://phimimg.com/upload/vod/20230903-1/7a42a9816024976c6c7478d531a7b3db.jpg");
        addCuratedItem(list, "pham-nhan-tu-tien", "Phàm Nhân Tu Tiên", "Tập 197 [4K]", "https://phimimg.com/upload/vod/20230903-1/7df63071d79c629ad59f518e3f94ba00.jpg");
        addCuratedItem(list, "dau-la-dai-luc", "Đấu La Đại Lục", "Tập 266 [Full 4K]", "https://phimimg.com/upload/vod/20230903-1/4ca67ea1887e2f5ff51db933f11d1eb9.jpg");
        addCuratedItem(list, "bach-luyen-thanh-than", "Bách Luyện Thành Thần", "Tập 130 [4K]", "https://phimimg.com/upload/vod/20230903-1/8dcbdb2492f254b23ce5b1fece1d3ff5.jpg");
        addCuratedItem(list, "nghich-thien-ta-than", "Nghịch Thiên Tà Thần", "Tập 60 [4K]", "https://phimimg.com/upload/vod/20231201-1/9bb376170ce84b39b56f8f041b31174d.jpg");
        addCuratedItem(list, "su-huynh-a-su-huynh", "Sư Huynh À Sư Huynh", "Tập 164 [4K]", "https://phimimg.com/upload/vod/20230903-1/e9e6e1666ff2f085750058bc26be1513.jpg");
        addCuratedItem(list, "tuyet-ung-linh-chu", "Tuyết Ưng Lĩnh Chủ", "Tập 78 [4K]", "https://phimimg.com/upload/vod/20230903-1/1d713c77d4681329ad4164b18cce1a8b.jpg");
        return list;
    }

    private static void addCuratedItem(List<MovieItem> list, String slug, String name, String ep, String poster) {
        MovieItem item = new MovieItem();
        item.setSlug(slug);
        item.setName(name);
        item.setOriginName("3D Hoạt Hình Đỉnh Cao");
        item.setEpisodeCurrent(ep);
        item.setPosterUrl(poster);
        item.setQuality("4K 1080p");
        item.setLang("Vietsub + Thuyết Minh");
        item.setType("hoathinh");
        item.setYear(2025);
        list.add(item);
    }

    public void searchMovies(String query, int page, final ApiCallback<List<MovieItem>> callback) {
        if (query == null || query.trim().isEmpty()) {
            postSuccess(callback, new ArrayList<MovieItem>());
            return;
        }
        try {
            String encoded = URLEncoder.encode(query.trim(), "UTF-8");
            String url = "https://phimapi.com/v1/api/tim-kiem?keyword=" + encoded + "&page=" + page;
            fetchMovieList(url, callback);
        } catch (Exception e) {
            postError(callback, "Không thể mã hóa từ khóa tìm kiếm: " + e.getMessage());
        }
    }

    public void getMovieDetail(String slug, final ApiCallback<MovieDetailResponse> callback) {
        if (slug == null || slug.trim().isEmpty()) {
            postError(callback, "Slug phim không hợp lệ");
            return;
        }

        String url = "https://phimapi.com/phim/" + slug.trim();
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                postError(callback, e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful()) {
                        postError(callback, "Mã lỗi: " + response.code());
                        return;
                    }

                    ResponseBody body = response.body();
                    if (body == null) {
                        postError(callback, "Dữ liệu phản hồi trống");
                        return;
                    }

                    String json = body.string();
                    MovieDetailResponse detailResponse = gson.fromJson(json, MovieDetailResponse.class);
                    if (detailResponse != null && detailResponse.getMovie() != null) {
                        postSuccess(callback, detailResponse);
                    } else {
                        postError(callback, "Dữ liệu phim không hợp lệ");
                    }
                } catch (Exception e) {
                    postError(callback, "Lỗi xử lý dữ liệu: " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private void fetchMovieList(String url, final ApiCallback<List<MovieItem>> callback) {
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                postError(callback, e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful()) {
                        postError(callback, "Mã lỗi: " + response.code());
                        return;
                    }

                    ResponseBody body = response.body();
                    if (body == null) {
                        postError(callback, "Danh sách phim trống");
                        return;
                    }

                    String json = body.string();
                    JsonElement root = new JsonParser().parse(json);
                    JsonArray itemsArray = null;

                    if (root != null && root.isJsonObject()) {
                        JsonObject obj = root.getAsJsonObject();
                        if (obj.has("items") && obj.get("items").isJsonArray()) {
                            itemsArray = obj.getAsJsonArray("items");
                        } else if (obj.has("data") && obj.get("data").isJsonObject()) {
                            JsonObject data = obj.getAsJsonObject("data");
                            if (data.has("items") && data.get("items").isJsonArray()) {
                                itemsArray = data.getAsJsonArray("items");
                            }
                        }
                    }

                    List<MovieItem> movieList = new ArrayList<>();
                    if (itemsArray != null) {
                        for (JsonElement el : itemsArray) {
                            MovieItem item = gson.fromJson(el, MovieItem.class);
                            if (item != null && item.getSlug() != null && !item.getSlug().isEmpty()) {
                                movieList.add(item);
                            }
                        }
                    }

                    postSuccess(callback, movieList);
                } catch (Exception e) {
                    postError(callback, "Lỗi phân tích danh sách phim: " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private <T> void postSuccess(final ApiCallback<T> callback, final T result) {
        if (callback == null) return;
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onSuccess(result);
            }
        });
    }

    private <T> void postError(final ApiCallback<T> callback, final String message) {
        if (callback == null) return;
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onError(message != null ? message : "Lỗi không xác định");
            }
        });
    }
}
