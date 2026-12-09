package com.filmkit.android44.network;

import android.os.Handler;
import android.os.Looper;

import com.filmkit.android44.model.Category;
import com.filmkit.android44.model.Country;
import com.filmkit.android44.model.Episode;
import com.filmkit.android44.model.EpisodeItem;
import com.filmkit.android44.model.MovieDetail;
import com.filmkit.android44.model.MovieDetailResponse;
import com.filmkit.android44.model.MovieItem;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * PhimMoiClient - Kết nối REST API kho phim PhimMoi HD (vsmov.com)
 * Tự động trích xuất luồng phát M3U8 trực tiếp tốc độ cao cho ExoPlayer trên Android 4.4 KitKat.
 */
public class PhimMoiClient {
    private static final String TAG = "PhimMoiClient";
    public static final String BASE_URL = "https://vsmov.com/api";
    public static final String SITE_URL = "https://vsmov.com";
    public static final String PREFIX_SLUG = "phimmoi_";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private static PhimMoiClient instance;
    private final OkHttpClient okHttpClient;
    private final Handler mainHandler;

    private PhimMoiClient() {
        this.okHttpClient = ApiClient.getInstance().getOkHttpClient();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public static synchronized PhimMoiClient getInstance() {
        if (instance == null) {
            instance = new PhimMoiClient();
        }
        return instance;
    }

    public static String sanitizeImageUrl(String url) {
        if (url == null || url.trim().isEmpty()) return "";
        url = url.trim();
        if (url.startsWith("//")) {
            url = "https:" + url;
        } else if (url.startsWith("/")) {
            url = SITE_URL + url;
        }
        return url.replace(" ", "%20");
    }

    public static String cleanTitleForSearch(String title) {
        if (title == null) return "";
        int pipeIdx = title.indexOf('|');
        if (pipeIdx != -1) title = title.substring(0, pipeIdx);
        title = title.replaceAll("\\(.*?\\)", " ");
        title = title.replaceAll("\\[.*?\\]", " ");
        title = title.replaceAll("[\"':\\-]", " ");
        return title.replaceAll("\\s+", " ").trim();
    }

    private static String normalizeStreamUrl(String url) {
        if (url == null) return "";
        String clean = url.trim().replace("\\/", "/");
        if (clean.startsWith("//")) {
            clean = "https:" + clean;
        }
        return clean;
    }

    public void getLatestMovies(int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMovieList(BASE_URL + "/danh-sach/phim-moi-cap-nhat?page=" + page, callback);
    }

    public void getSingleMovies(int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMovieList(BASE_URL + "/danh-sach/phim-le?page=" + page, callback);
    }

    public void getSeriesMovies(int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMovieList(BASE_URL + "/danh-sach/phim-bo?page=" + page, callback);
    }

    public void getAnimeMovies(int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMovieList(BASE_URL + "/the-loai/hoat-hinh?page=" + page, callback);
    }

    public void getCategoryMovies(String categorySlug, int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMovieList(BASE_URL + "/the-loai/" + categorySlug + "?page=" + page, callback);
    }

    public void searchMovies(String keyword, int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        if (keyword == null || keyword.trim().isEmpty()) {
            postError(callback, "Từ khóa tìm kiếm trống");
            return;
        }
        try {
            String encoded = URLEncoder.encode(keyword.trim(), "UTF-8");
            fetchMovieList(BASE_URL + "/tim-kiem?keyword=" + encoded + "&page=" + page, callback);
        } catch (Exception e) {
            postError(callback, "Lỗi mã hóa từ khóa: " + e.getMessage());
        }
    }

    private void fetchMovieList(String url, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", SITE_URL + "/")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                postError(callback, "Lỗi kết nối PhimMoi: " + e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful()) {
                        postError(callback, "Lỗi máy chủ PhimMoi: HTTP " + response.code());
                        return;
                    }

                    ResponseBody body = response.body();
                    if (body == null) {
                        postError(callback, "Dữ liệu PhimMoi trống");
                        return;
                    }

                    String jsonStr = body.string();
                    JSONObject json = new JSONObject(jsonStr);
                    JSONArray items = json.optJSONArray("items");
                    if (items == null && json.has("data")) {
                        JSONObject dataObj = json.optJSONObject("data");
                        if (dataObj != null) {
                            items = dataObj.optJSONArray("items");
                        }
                    }

                    List<MovieItem> list = new ArrayList<>();
                    if (items != null) {
                        for (int i = 0; i < items.length(); i++) {
                            JSONObject obj = items.optJSONObject(i);
                            if (obj == null) continue;
                            String itemSlug = obj.optString("slug", "").trim();
                            if (itemSlug.isEmpty()) continue;

                            MovieItem item = new MovieItem();
                            item.setName(obj.optString("name", ""));
                            item.setOriginName(obj.optString("origin_name", ""));
                            item.setSlug(PREFIX_SLUG + itemSlug);
                            item.setPosterUrl(sanitizeImageUrl(obj.optString("poster_url", "")));
                            item.setThumbUrl(sanitizeImageUrl(obj.optString("thumb_url", "")));
                            item.setYear(obj.optInt("year", 0));
                            item.setQuality(obj.optString("quality", "FHD"));
                            item.setLang(obj.optString("lang", "Vietsub"));
                            item.setEpisodeCurrent(obj.optString("episode_current", ""));
                            list.add(item);
                        }
                    }

                    postSuccess(callback, list);
                } catch (Exception e) {
                    postError(callback, "Lỗi xử lý dữ liệu PhimMoi: " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    public void getMovieDetail(String rawSlug, final ApiClient.ApiCallback<MovieDetailResponse> callback) {
        String cleanSlug = rawSlug != null ? rawSlug.trim() : "";
        if (cleanSlug.startsWith(PREFIX_SLUG)) {
            cleanSlug = cleanSlug.substring(PREFIX_SLUG.length());
        }
        if (cleanSlug.isEmpty()) {
            postError(callback, "Slug phim không hợp lệ");
            return;
        }

        final String finalCleanSlug = cleanSlug;
        String url = BASE_URL + "/phim/" + finalCleanSlug;
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", SITE_URL + "/")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                postError(callback, "Lỗi tải chi tiết PhimMoi: " + e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful()) {
                        postError(callback, "Lỗi máy chủ PhimMoi: HTTP " + response.code());
                        return;
                    }

                    ResponseBody body = response.body();
                    if (body == null) {
                        postError(callback, "Không nhận được dữ liệu chi tiết phim");
                        return;
                    }

                    String jsonStr = body.string();
                    JSONObject json = new JSONObject(jsonStr);
                    JSONObject movieObj = json.optJSONObject("movie");
                    if (movieObj == null) {
                        postError(callback, "Không tìm thấy thông tin phim");
                        return;
                    }

                    MovieDetail detail = new MovieDetail();
                    String apiSlug = movieObj.optString("slug", "").trim();
                    detail.setSlug(PREFIX_SLUG + (!apiSlug.isEmpty() ? apiSlug : finalCleanSlug));
                    detail.setName(movieObj.optString("name", ""));
                    detail.setOriginName(movieObj.optString("origin_name", ""));
                    detail.setContent(movieObj.optString("content", ""));
                    detail.setThumbUrl(sanitizeImageUrl(movieObj.optString("thumb_url", "")));
                    detail.setPosterUrl(sanitizeImageUrl(movieObj.optString("poster_url", "")));
                    detail.setTime(movieObj.optString("time", ""));
                    detail.setEpisodeCurrent(movieObj.optString("episode_current", "Full"));
                    detail.setEpisodeTotal(movieObj.optString("episode_total", "1"));
                    detail.setQuality(movieObj.optString("quality", "FHD"));
                    detail.setLang(movieObj.optString("lang", "Vietsub"));
                    detail.setYear(movieObj.optInt("year", 0));

                    // Diễn viên & Đạo diễn
                    JSONArray actorArr = movieObj.optJSONArray("actor");
                    if (actorArr != null) {
                        List<String> actors = new ArrayList<>();
                        for (int a = 0; a < actorArr.length(); a++) {
                            String actorName = actorArr.optString(a, "").trim();
                            if (!actorName.isEmpty()) actors.add(actorName);
                        }
                        detail.setActor(actors);
                    }

                    JSONArray directorArr = movieObj.optJSONArray("director");
                    if (directorArr != null) {
                        List<String> directors = new ArrayList<>();
                        for (int d = 0; d < directorArr.length(); d++) {
                            String dirName = directorArr.optString(d, "").trim();
                            if (!dirName.isEmpty()) directors.add(dirName);
                        }
                        detail.setDirector(directors);
                    }

                    // Thể loại
                    JSONArray catArr = movieObj.optJSONArray("category");
                    if (catArr != null) {
                        List<Category> categories = new ArrayList<>();
                        for (int c = 0; c < catArr.length(); c++) {
                            JSONObject cObj = catArr.optJSONObject(c);
                            if (cObj == null) continue;
                            Category cat = new Category();
                            cat.setId(cObj.optString("id", ""));
                            cat.setName(cObj.optString("name", ""));
                            cat.setSlug(cObj.optString("slug", ""));
                            categories.add(cat);
                        }
                        detail.setCategory(categories);
                    }

                    // Quốc gia
                    JSONArray countryArr = movieObj.optJSONArray("country");
                    if (countryArr != null) {
                        List<Country> countries = new ArrayList<>();
                        for (int c = 0; c < countryArr.length(); c++) {
                            JSONObject cObj = countryArr.optJSONObject(c);
                            if (cObj == null) continue;
                            Country country = new Country();
                            country.setId(cObj.optString("id", ""));
                            country.setName(cObj.optString("name", ""));
                            country.setSlug(cObj.optString("slug", ""));
                            countries.add(country);
                        }
                        detail.setCountry(countries);
                    }

                    // Danh sách tập
                    List<Episode> episodeList = new ArrayList<>();
                    JSONArray epArr = json.optJSONArray("episodes");
                    if (epArr != null) {
                        for (int i = 0; i < epArr.length(); i++) {
                            JSONObject epServerObj = epArr.optJSONObject(i);
                            if (epServerObj == null) continue;
                            Episode ep = new Episode();
                            String sName = epServerObj.optString("server_name", "PhimMoi Server");
                            ep.setServerName(sName.trim());

                            List<EpisodeItem> items = new ArrayList<>();
                            JSONArray dataArr = epServerObj.optJSONArray("server_data");
                            if (dataArr != null) {
                                for (int j = 0; j < dataArr.length(); j++) {
                                    JSONObject itemObj = dataArr.optJSONObject(j);
                                    if (itemObj == null) continue;
                                    EpisodeItem item = new EpisodeItem();
                                    item.setName(itemObj.optString("name", "Tập " + (j + 1)));
                                    item.setSlug(itemObj.optString("slug", "tap-" + (j + 1)));
                                    item.setFilename(itemObj.optString("filename", ""));
                                    item.setLinkEmbed(normalizeStreamUrl(itemObj.optString("link_embed", "")));
                                    item.setLinkM3u8(normalizeStreamUrl(itemObj.optString("link_m3u8", "")));
                                    items.add(item);
                                }
                            }
                            ep.setServerData(items);
                            if (!items.isEmpty()) {
                                episodeList.add(ep);
                            }
                        }
                    }

                    MovieDetailResponse result = new MovieDetailResponse();
                    result.setMovie(detail);
                    result.setEpisodes(episodeList);
                    postSuccess(callback, result);
                } catch (Exception e) {
                    postError(callback, "Lỗi phân giải chi tiết PhimMoi: " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    /**
     * Giải mã luồng phát video trực tiếp M3U8 từ trang Embed của PhimMoi.
     */
    public void resolveStreamUrl(final EpisodeItem episode, final ApiClient.ApiCallback<String> callback) {
        if (episode == null) {
            postError(callback, "Tập phim không hợp lệ");
            return;
        }

        String existingM3u8 = normalizeStreamUrl(episode.getLinkM3u8());
        if (SourceUtils.isDirectPlayableStream(existingM3u8)) {
            postSuccess(callback, existingM3u8);
            return;
        }

        final String embedUrl = normalizeStreamUrl(episode.getLinkEmbed());
        if (embedUrl.isEmpty()) {
            postError(callback, "Không tìm thấy liên kết phát cho tập này");
            return;
        }
        if (SourceUtils.isDirectPlayableStream(embedUrl)) {
            postSuccess(callback, embedUrl);
            return;
        }

        Request request = new Request.Builder()
                .url(embedUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", SITE_URL + "/")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                postError(callback, "Lỗi kết nối trang phát PhimMoi: " + e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful()) {
                        postError(callback, "Lỗi trang phát PhimMoi HTTP " + response.code());
                        return;
                    }

                    ResponseBody body = response.body();
                    if (body == null) {
                        postError(callback, "Nội dung trang phát PhimMoi rỗng");
                        return;
                    }

                    String html = body.string();
                    String streamUrl = SourceUtils.extractStreamVsMovM3u8(html);

                    if (SourceUtils.isDirectPlayableStream(streamUrl)) {
                        episode.setLinkM3u8(streamUrl);
                        postSuccess(callback, streamUrl);
                    } else {
                        postError(callback, "Không trích xuất được luồng phát trực tiếp từ PhimMoi");
                    }
                } catch (Exception e) {
                    postError(callback, "Lỗi giải mã luồng PhimMoi: " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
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

    private <T> void postError(final ApiClient.ApiCallback<T> callback, final String message) {
        if (callback == null) return;
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onError(message);
            }
        });
    }
}
