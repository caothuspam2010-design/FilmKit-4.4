package com.filmkit.android44.network;

import android.os.Handler;
import android.os.Looper;

import com.filmkit.android44.model.Category;
import com.filmkit.android44.model.Episode;
import com.filmkit.android44.model.EpisodeItem;
import com.filmkit.android44.model.MovieDetail;
import com.filmkit.android44.model.MovieDetailResponse;
import com.filmkit.android44.model.MovieItem;
import com.filmkit.android44.model.VideoQuality;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * TuTienClient - Kết nối trực tiếp REST API JSON của Tu Tiên TV (tutien.com.vn).
 * Hỗ trợ tìm kiếm, lọc thể loại, chi tiết phim và phát trực tiếp playlist M3U8 đa âm thanh (x3.tutien.com.vn).
 */
public class TuTienClient {
    public static final String BASE_URL = "https://tutien.com.vn";
    public static final String API_BASE_URL = "https://api.tutien.com.vn";
    public static final String IMG_BASE_URL = "https://img.tutien.com.vn";
    public static final String PREFIX_SLUG = "tutien_";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private static TuTienClient instance;
    private final OkHttpClient okHttpClient;
    private final Handler mainHandler;

    private TuTienClient() {
        this.okHttpClient = ApiClient.getInstance().getOkHttpClient();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public static synchronized TuTienClient getInstance() {
        if (instance == null) {
            instance = new TuTienClient();
        }
        return instance;
    }

    public void getHomepageMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMovieList(API_BASE_URL + "/movies?page=1&limit=24", true, callback);
    }

    public void getPopularMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMovieList(API_BASE_URL + "/movies?page=1&limit=20&sort=views", true, callback);
    }

    public void getCategoryMovies(String genre, int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        int safePage = Math.max(1, page);
        String clean = genre != null ? genre.trim() : "";
        if (clean.isEmpty() || "Tất cả".equalsIgnoreCase(clean) || "Mới Cập Nhật".equalsIgnoreCase(clean)) {
            fetchMovieList(API_BASE_URL + "/movies?page=" + safePage + "&limit=24", true, callback);
            return;
        }
        if ("Xem Nhiều".equalsIgnoreCase(clean) || "Hot".equalsIgnoreCase(clean)) {
            fetchMovieList(API_BASE_URL + "/movies?page=" + safePage + "&limit=24&sort=views", true, callback);
            return;
        }
        if ("Đánh Giá Cao".equalsIgnoreCase(clean)) {
            fetchMovieList(API_BASE_URL + "/movies?page=" + safePage + "&limit=24&sort=rating", true, callback);
            return;
        }
        try {
            String encodedGenre = URLEncoder.encode(clean, "UTF-8");
            fetchMovieList(API_BASE_URL + "/movies?page=" + safePage + "&limit=24&genre=" + encodedGenre, true, callback);
        } catch (Exception e) {
            postError(callback, "Lỗi mã hóa thể loại Tu Tiên TV: " + e.getMessage());
        }
    }

    public void searchMovies(String query, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        if (query == null || query.trim().isEmpty()) {
            postSuccess(callback, new ArrayList<MovieItem>());
            return;
        }
        try {
            String encoded = URLEncoder.encode(query.trim(), "UTF-8");
            fetchMovieList(API_BASE_URL + "/search-movies?q=" + encoded, false, callback);
        } catch (Exception e) {
            postError(callback, "Lỗi mã hóa từ khóa Tu Tiên TV: " + e.getMessage());
        }
    }

    private void fetchMovieList(final String url, final boolean reportEmptyError,
                                final ApiClient.ApiCallback<List<MovieItem>> callback) {
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", BASE_URL + "/")
                .header("Accept", "application/json")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                postError(callback, "Không thể kết nối Tu Tiên TV (" + e.getMessage() + ")");
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        postError(callback, "Tu Tiên TV phản hồi lỗi HTTP " + response.code());
                        return;
                    }
                    String body = response.body().string();
                    List<MovieItem> movies = parseMovieListJson(body);
                    if (reportEmptyError && movies.isEmpty()) {
                        postError(callback, "Không tải được danh sách phim Tu Tiên TV");
                    } else {
                        postSuccess(callback, movies);
                    }
                } catch (Exception e) {
                    postError(callback, "Lỗi đọc dữ liệu Tu Tiên TV: " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    public void getMovieDetail(String fullSlug, final ApiClient.ApiCallback<MovieDetailResponse> callback) {
        String cleanSlug = stripPrefix(fullSlug);
        if (cleanSlug.isEmpty()) {
            postError(callback, "Thiếu mã phim Tu Tiên TV");
            return;
        }

        final String finalSlug = cleanSlug;
        try {
            String url = API_BASE_URL + "/movie/" + URLEncoder.encode(finalSlug, "UTF-8");
            Request request = new Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Referer", BASE_URL + "/")
                    .header("Accept", "application/json")
                    .build();

            okHttpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    postError(callback, "Không thể kết nối chi tiết Tu Tiên TV (" + e.getMessage() + ")");
                }

                @Override
                public void onResponse(Call call, Response response) {
                    try {
                        if (!response.isSuccessful() || response.body() == null) {
                            postError(callback, "Tu Tiên TV lỗi HTTP " + response.code());
                            return;
                        }
                        String body = response.body().string();
                        MovieDetailResponse detailResp = parseMovieDetailJson(body, finalSlug);
                        if (detailResp == null || detailResp.getMovie() == null) {
                            postError(callback, "Không phân tích được chi tiết phim Tu Tiên TV");
                            return;
                        }
                        postSuccess(callback, detailResp);
                    } catch (Exception e) {
                        postError(callback, "Lỗi phân tích phim Tu Tiên TV: " + e.getMessage());
                    } finally {
                        response.close();
                    }
                }
            });
        } catch (Exception e) {
            postError(callback, "Lỗi tạo yêu cầu Tu Tiên TV: " + e.getMessage());
        }
    }

    public void resolveStreamUrl(EpisodeItem episode, ApiClient.ApiCallback<String> callback) {
        if (episode == null) {
            postError(callback, "Tập phim không hợp lệ");
            return;
        }
        String direct = SourceUtils.unwrapDirectM3u8(episode.getLinkM3u8());
        if (!direct.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(direct)) {
            postSuccess(callback, direct);
            return;
        }
        postError(callback, "Tập phim Tu Tiên TV chưa có luồng M3U8 hợp lệ");
    }

    public void resolveStreamQualities(EpisodeItem episode, ApiClient.ApiCallback<List<VideoQuality>> callback) {
        if (episode == null) {
            postError(callback, "Tập phim không hợp lệ");
            return;
        }
        String direct = SourceUtils.unwrapDirectM3u8(episode.getLinkM3u8());
        if (direct.isEmpty() || SourceUtils.isBrokenPlaceholderUrl(direct)) {
            postError(callback, "Tập phim Tu Tiên TV chưa có luồng phát khả dụng");
            return;
        }
        List<VideoQuality> list = new ArrayList<>();
        list.add(new VideoQuality("⚡ Tu Tiên TV 1080p", direct, direct, true));
        postSuccess(callback, list);
    }

    static List<MovieItem> parseMovieListJson(String jsonBody) {
        List<MovieItem> movies = new ArrayList<>();
        if (jsonBody == null || jsonBody.trim().isEmpty()) {
            return movies;
        }
        try {
            JsonElement parsed = new JsonParser().parse(jsonBody.trim());
            JsonArray array = null;
            if (parsed.isJsonArray()) {
                array = parsed.getAsJsonArray();
            } else if (parsed.isJsonObject()) {
                array = getArray(parsed.getAsJsonObject(), "data");
            }
            if (array == null) {
                return movies;
            }
            for (int i = 0; i < array.size(); i++) {
                JsonElement el = array.get(i);
                if (el == null || !el.isJsonObject()) continue;
                JsonObject obj = el.getAsJsonObject();

                String title = getStr(obj, "title", "").trim();
                String slug = getStr(obj, "slug", "").trim();
                if (slug.isEmpty()) {
                    slug = getStr(obj, "uuid", "").trim();
                }
                if (title.isEmpty() || slug.isEmpty()) continue;

                MovieItem item = new MovieItem();
                item.setName(title);
                item.setSlug(PREFIX_SLUG + slug);

                String genre = getStr(obj, "genre", "").trim();
                item.setOriginName(!genre.isEmpty() ? genre.replace(",", " • ") : "Tu Tiên TV");

                String thumb1 = getStr(obj, "thumbnailUrl1", "");
                String thumb2 = getStr(obj, "thumbnailUrl2", "");
                String chosenThumb = !thumb1.trim().isEmpty() ? thumb1 : thumb2;
                item.setPosterUrl(normalizeImageUrl(chosenThumb));

                int epCount = getInt(obj, "episodeCount", 0);
                JsonObject latestEp = getObj(obj, "episode");
                int epNum = latestEp != null ? getInt(latestEp, "episodeNumber", epCount) : epCount;
                boolean complete = getInt(obj, "complete", 0) == 1;
                if (epNum > 0) {
                    item.setEpisodeCurrent("Tập " + epNum + (complete ? " Full" : ""));
                } else {
                    item.setEpisodeCurrent(complete ? "Hoàn Tất" : "Đang cập nhật");
                }
                item.setQuality("1080p HLS");
                item.setYear(parseYearSafe(getStr(obj, "year", "2025")));
                movies.add(item);
            }
        } catch (Exception ignored) {
        }
        return movies;
    }

    static MovieDetailResponse parseMovieDetailJson(String jsonBody, String fallbackSlug) {
        if (jsonBody == null || jsonBody.trim().isEmpty()) {
            return null;
        }
        try {
            JsonElement parsed = new JsonParser().parse(jsonBody.trim());
            if (!parsed.isJsonObject()) {
                return null;
            }
            JsonObject root = parsed.getAsJsonObject();
            JsonObject data = getObj(root, "data");
            if (data == null) {
                data = root;
            }
            String title = getStr(data, "title", fallbackSlug).trim();
            String slug = getStr(data, "slug", fallbackSlug).trim();
            if (slug.isEmpty()) slug = fallbackSlug;

            MovieDetail detail = new MovieDetail();
            detail.setName(title.isEmpty() ? slug : title);
            detail.setSlug(PREFIX_SLUG + slug);

            String genre = getStr(data, "genre", "").trim();
            detail.setOriginName(!genre.isEmpty() ? genre.replace(",", " • ") : "Tu Tiên TV 3D");
            String desc = getStr(data, "description", "").trim();
            detail.setContent(!desc.isEmpty() ? desc : "Kho phim Tu Tiên TV chất lượng cao 1080p.");

            String thumb1 = getStr(data, "thumbnailUrl1", "");
            String thumb2 = getStr(data, "thumbnailUrl2", "");
            String poster = normalizeImageUrl(!thumb1.trim().isEmpty() ? thumb1 : thumb2);
            detail.setPosterUrl(poster);
            detail.setThumbUrl(poster);
            detail.setYear(parseYearSafe(getStr(data, "year", "2025")));
            detail.setQuality("1080p");
            detail.setLang("Đa Âm Thanh (Vietsub / Thuyết Minh)");

            List<Category> cats = new ArrayList<>();
            if (!genre.isEmpty()) {
                for (String g : genre.split(",")) {
                    String cg = g.trim();
                    if (!cg.isEmpty()) {
                        cats.add(new Category(cg, cg));
                    }
                }
            }
            if (cats.isEmpty()) {
                cats.add(new Category("Hoạt Hình 3D", "Tiên Hiệp"));
            }
            detail.setCategory(cats);

            List<EpisodeItem> epItems = new ArrayList<>();
            JsonArray epsArr = getArray(data, "episodes");
            if (epsArr != null) {
                for (int i = 0; i < epsArr.size(); i++) {
                    JsonElement epEl = epsArr.get(i);
                    if (epEl == null || !epEl.isJsonObject()) continue;
                    JsonObject epObj = epEl.getAsJsonObject();

                    String streamUrl = pickPlayableStreamUrl(epObj);
                    if (streamUrl.isEmpty()) continue;

                    int num = getInt(epObj, "episodeNumber", 0);
                    String epTitle = getStr(epObj, "title", "").trim();
                    String epName;
                    if (!epTitle.isEmpty()) {
                        epName = epTitle.matches("\\d+") ? ("Tập " + epTitle) : SourceUtils.formatEpisodeName(epTitle);
                    } else if (num > 0) {
                        epName = "Tập " + num;
                    } else {
                        epName = "Tập " + (i + 1);
                    }

                    EpisodeItem ep = new EpisodeItem();
                    ep.setName(epName);
                    ep.setSlug(getStr(epObj, "episode_slug_2", "tap-" + Math.max(1, num)));
                    ep.setLinkM3u8(streamUrl);
                    ep.setFilename("TuTien");
                    epItems.add(ep);
                }
            }

            if (!epItems.isEmpty()) {
                SourceUtils.sortEpisodesAscending(epItems);
            }
            detail.setEpisodeCurrent(epItems.isEmpty() ? "Đang cập nhật" : epItems.size() + " tập");

            List<Episode> servers = new ArrayList<>();
            if (!epItems.isEmpty()) {
                Episode mainServer = new Episode();
                mainServer.setServerName("⚡ Tu Tiên TV (1080p M3U8)");
                mainServer.setServerData(epItems);
                servers.add(mainServer);
            }

            MovieDetailResponse response = new MovieDetailResponse();
            response.setMovie(detail);
            response.setEpisodes(servers);
            return response;
        } catch (Exception e) {
            return null;
        }
    }

    static String pickPlayableStreamUrl(JsonObject epObj) {
        if (epObj == null) return "";
        String m2 = sanitizeApiStr(getStr(epObj, "m3u8Url2", ""));
        if (m2.startsWith("http://") || m2.startsWith("https://")) {
            return m2;
        }
        String m1 = sanitizeApiStr(getStr(epObj, "m3u8Url", ""));
        if (m1.startsWith("http://") || m1.startsWith("https://")) {
            return m1;
        }
        return "";
    }

    private static String getStr(JsonObject obj, String key, String defaultVal) {
        if (obj == null || !obj.has(key)) return defaultVal;
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) return defaultVal;
        String s = el.getAsString();
        return (s == null || "null".equalsIgnoreCase(s.trim())) ? defaultVal : s;
    }

    private static int getInt(JsonObject obj, String key, int defaultVal) {
        if (obj == null || !obj.has(key)) return defaultVal;
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) return defaultVal;
        try {
            return el.getAsInt();
        } catch (Exception e) {
            return defaultVal;
        }
    }

    private static JsonObject getObj(JsonObject obj, String key) {
        if (obj == null || !obj.has(key)) return null;
        JsonElement el = obj.get(key);
        return (el != null && el.isJsonObject()) ? el.getAsJsonObject() : null;
    }

    private static JsonArray getArray(JsonObject obj, String key) {
        if (obj == null || !obj.has(key)) return null;
        JsonElement el = obj.get(key);
        return (el != null && el.isJsonArray()) ? el.getAsJsonArray() : null;
    }

    private static String sanitizeApiStr(String val) {
        if (val == null) return "";
        String trimmed = val.trim();
        return "null".equalsIgnoreCase(trimmed) ? "" : trimmed;
    }

    private static String normalizeImageUrl(String raw) {
        String clean = sanitizeApiStr(raw);
        if (clean.isEmpty()) return "";
        if (clean.startsWith("http://") || clean.startsWith("https://")) {
            return clean;
        }
        if (clean.startsWith("//")) {
            return "https:" + clean;
        }
        return IMG_BASE_URL + (clean.startsWith("/") ? "" : "/") + clean;
    }

    private static String stripPrefix(String fullSlug) {
        String s = fullSlug != null ? fullSlug.trim() : "";
        if (s.startsWith(PREFIX_SLUG)) {
            s = s.substring(PREFIX_SLUG.length());
        }
        while (s.startsWith("/")) {
            s = s.substring(1);
        }
        return s;
    }

    private static int parseYearSafe(String rawYear) {
        try {
            String clean = sanitizeApiStr(rawYear);
            if (!clean.isEmpty()) {
                int y = Integer.parseInt(clean);
                if (y >= 1980 && y <= 2100) return y;
            }
        } catch (Exception ignored) {
        }
        return 2025;
    }

    private <T> void postSuccess(final ApiClient.ApiCallback<T> callback, final T result) {
        if (callback == null) return;
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onSuccess(result);
            }
        });
    }

    private <T> void postError(final ApiClient.ApiCallback<T> callback, final String error) {
        if (callback == null) return;
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onError(error);
            }
        });
    }
}
