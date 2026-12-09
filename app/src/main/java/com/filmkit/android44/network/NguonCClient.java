package com.filmkit.android44.network;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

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
import java.util.Iterator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * NguonCClient - Kết nối REST API phim.nguonc.com
 * Tối ưu hóa cho Android 4.4 KitKat TV Box.
 */
public class NguonCClient {
    private static final String TAG = "NguonCClient";
    public static final String BASE_URL = "https://phim.nguonc.com";
    public static final String PREFIX_SLUG = "nguonc_";
    private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private static NguonCClient instance;
    private final OkHttpClient okHttpClient;
    private final Handler mainHandler;

    private NguonCClient() {
        this.okHttpClient = ApiClient.getInstance().getOkHttpClient();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public static synchronized NguonCClient getInstance() {
        if (instance == null) {
            instance = new NguonCClient();
        }
        return instance;
    }

    public static String sanitizeImageUrl(String url) {
        if (url == null || url.trim().isEmpty())
            return "";
        url = url.trim();
        if (url.startsWith("//"))
            url = "https:" + url;
        else if (url.startsWith("/"))
            url = BASE_URL + url;
        return url.replace(" ", "%20");
    }

    public static String cleanTitleForSearch(String title) {
        return SourceUtils.cleanTitleForSearch(title);
    }

    public static int extractEpisodeNumber(String name, String slug) {
        return SourceUtils.extractEpisodeNumber(name, slug);
    }

    public void getLatestMovies(int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMoviesList(BASE_URL + "/api/films/phim-moi-cap-nhat?page=" + page, callback);
    }

    public void getSingleMovies(int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMoviesList(BASE_URL + "/api/films/danh-sach/phim-le?page=" + page, callback);
    }

    public void getSeriesMovies(int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMoviesList(BASE_URL + "/api/films/danh-sach/phim-bo?page=" + page, callback);
    }

    public void getAnimeMovies(int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMoviesList(BASE_URL + "/api/films/danh-sach/hoat-hinh?page=" + page, callback);
    }

    public void getCategoryMovies(String categorySlug, int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        if (categorySlug == null || categorySlug.trim().isEmpty()) {
            getLatestMovies(page, callback);
            return;
        }
        fetchMoviesList(BASE_URL + "/api/films/the-loai/" + categorySlug.trim() + "?page=" + page, callback);
    }

    public void searchMovies(String keyword, int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        if (keyword == null || keyword.trim().isEmpty()) {
            postSuccess(callback, new ArrayList<MovieItem>());
            return;
        }
        try {
            String encoded = URLEncoder.encode(keyword.trim(), "UTF-8");
            fetchMoviesList(BASE_URL + "/api/films/search?keyword=" + encoded + "&page=" + page, callback);
        } catch (Exception e) {
            postError(callback, "Lỗi mã hóa từ khóa: " + e.getMessage());
        }
    }

    private void fetchMoviesList(String url, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", BASE_URL + "/")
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
                        postError(callback, "Lỗi kết nối Nguồn C: HTTP " + response.code());
                        return;
                    }

                    ResponseBody body = response.body();
                    if (body == null) {
                        postError(callback, "Dữ liệu Nguồn C trống");
                        return;
                    }

                    String jsonStr = body.string();
                    JSONObject json = new JSONObject(jsonStr);
                    JSONArray items = json.optJSONArray("items");
                    List<MovieItem> list = new ArrayList<>();

                    if (items != null) {
                        for (int i = 0; i < items.length(); i++) {
                            JSONObject obj = items.optJSONObject(i);
                            if (obj == null)
                                continue;
                            String itemSlug = obj.optString("slug", "").trim();
                            if (itemSlug.isEmpty())
                                continue;

                            MovieItem item = new MovieItem();
                            item.setName(obj.optString("name", ""));
                            item.setOriginName(obj.optString("original_name", ""));
                            item.setSlug(PREFIX_SLUG + itemSlug);
                            item.setPosterUrl(sanitizeImageUrl(obj.optString("poster_url", "")));
                            item.setThumbUrl(sanitizeImageUrl(obj.optString("thumb_url", "")));
                            item.setYear(obj.optInt("year", 0));
                            item.setTime(obj.optString("time", ""));
                            item.setEpisodeCurrent(obj.optString("current_episode", ""));
                            item.setQuality(obj.optString("quality", "HD"));
                            item.setLang(obj.optString("language", "Vietsub"));
                            list.add(item);
                        }
                    }

                    postSuccess(callback, list);
                } catch (Exception e) {
                    postError(callback, "Lỗi xử lý dữ liệu Nguồn C: " + e.getMessage());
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
            postError(callback, "Slug phim Nguồn C không hợp lệ");
            return;
        }

        final String finalCleanSlug = cleanSlug;
        String url = BASE_URL + "/api/film/" + finalCleanSlug;
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", BASE_URL + "/")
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
                        postError(callback, "Lỗi tải chi tiết Nguồn C: HTTP " + response.code());
                        return;
                    }

                    ResponseBody body = response.body();
                    if (body == null) {
                        postError(callback, "Không nhận được dữ liệu chi tiết Nguồn C");
                        return;
                    }

                    String jsonStr = body.string();
                    JSONObject root = new JSONObject(jsonStr);
                    JSONObject mObj = root.optJSONObject("movie");
                    if (mObj == null) {
                        postError(callback, "Không tìm thấy thông tin phim trên Nguồn C");
                        return;
                    }

                    MovieDetail detail = new MovieDetail();
                    String apiSlug = mObj.optString("slug", "").trim();
                    detail.setSlug(PREFIX_SLUG + (!apiSlug.isEmpty() ? apiSlug : finalCleanSlug));
                    detail.setName(mObj.optString("name", ""));
                    detail.setOriginName(mObj.optString("original_name", ""));
                    detail.setContent(mObj.optString("description", ""));
                    detail.setPosterUrl(sanitizeImageUrl(mObj.optString("poster_url", "")));
                    detail.setThumbUrl(sanitizeImageUrl(mObj.optString("thumb_url", "")));
                    detail.setYear(mObj.optInt("year", 0));
                    detail.setTime(mObj.optString("time", ""));
                    detail.setEpisodeCurrent(mObj.optString("current_episode", ""));
                    detail.setEpisodeTotal(mObj.optString("total_episodes", ""));
                    detail.setQuality(mObj.optString("quality", "HD"));
                    detail.setLang(mObj.optString("language", "Vietsub"));

                    List<String> actors = new ArrayList<>();
                    String castsStr = mObj.optString("casts", "");
                    if (!castsStr.isEmpty()) {
                        for (String p : castsStr.split(",")) {
                            if (!p.trim().isEmpty())
                                actors.add(p.trim());
                        }
                    }
                    detail.setActor(actors);

                    List<String> directors = new ArrayList<>();
                    String dirStr = mObj.optString("director", "");
                    if (!dirStr.isEmpty()) {
                        directors.add(dirStr.trim());
                    }
                    detail.setDirector(directors);

                    List<Category> categories = new ArrayList<>();
                    List<Country> countries = new ArrayList<>();
                    JSONObject catObj = mObj.optJSONObject("category");
                    if (catObj != null) {
                        Iterator<String> keys = catObj.keys();
                        while (keys.hasNext()) {
                            String key = keys.next();
                            JSONObject grp = catObj.optJSONObject(key);
                            if (grp != null) {
                                JSONObject groupObj = grp.optJSONObject("group");
                                String groupName = groupObj != null ? groupObj.optString("name", "") : "";
                                JSONArray listArray = grp.optJSONArray("list");
                                if (listArray != null) {
                                    for (int idx = 0; idx < listArray.length(); idx++) {
                                        JSONObject cItem = listArray.optJSONObject(idx);
                                        if (cItem != null) {
                                            String cName = cItem.optString("name", "");
                                            String cSlug = cItem.optString("slug", "");
                                            if (!cName.isEmpty()) {
                                                if ("Quốc gia".equalsIgnoreCase(groupName)) {
                                                    Country country = new Country();
                                                    country.setName(cName);
                                                    country.setSlug(cSlug);
                                                    countries.add(country);
                                                } else {
                                                    Category cat = new Category();
                                                    cat.setId(cItem.optString("id",
                                                            String.valueOf(categories.size() + 1)));
                                                    cat.setName(cName);
                                                    cat.setSlug(cSlug);
                                                    categories.add(cat);
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        JSONArray catArray = mObj.optJSONArray("category");
                        if (catArray != null) {
                            for (int idx = 0; idx < catArray.length(); idx++) {
                                JSONObject cItem = catArray.optJSONObject(idx);
                                if (cItem != null) {
                                    Category cat = new Category();
                                    cat.setId(cItem.optString("id", String.valueOf(idx + 1)));
                                    cat.setName(cItem.optString("name", ""));
                                    cat.setSlug(cItem.optString("slug", ""));
                                    categories.add(cat);
                                }
                            }
                        }
                    }
                    detail.setCategory(categories);
                    detail.setCountry(countries);

                    final List<Episode> episodeServers = new ArrayList<>();
                    JSONArray epsArray = mObj.optJSONArray("episodes");
                    if (epsArray != null) {
                        for (int i = 0; i < epsArray.length(); i++) {
                            JSONObject srvObj = epsArray.optJSONObject(i);
                            if (srvObj == null)
                                continue;
                            Episode server = new Episode();
                            server.setServerName(srvObj.optString("server_name", "Nguồn C #" + (i + 1)));

                            JSONArray itemsArray = srvObj.optJSONArray("items");
                            List<EpisodeItem> epItems = new ArrayList<>();
                            if (itemsArray != null) {
                                for (int j = 0; j < itemsArray.length(); j++) {
                                    JSONObject epObj = itemsArray.optJSONObject(j);
                                    if (epObj == null)
                                        continue;
                                    EpisodeItem item = new EpisodeItem();
                                    int epNum = j + 1;
                                    String rawName = epObj.optString("name", String.valueOf(epNum)).trim();
                                    String lowerName = rawName.toLowerCase();
                                    item.setName((lowerName.startsWith("tập") || lowerName.contains("full"))
                                            ? rawName
                                            : ("Tập " + rawName));
                                    item.setSlug(epObj.optString("slug", "tap-" + epNum));

                                    String embed = epObj.optString("embed", "").trim();
                                    String m3u8 = epObj.optString("m3u8", "").trim();
                                    item.setLinkEmbed(embed);

                                    // Chỉ điền linkM3u8 khi thực sự là luồng .m3u8, không đẩy trang HTML embed vào
                                    // ExoPlayer
                                    if (!m3u8.isEmpty()) {
                                        item.setLinkM3u8(m3u8);
                                    } else if (embed.toLowerCase().contains(".m3u8")) {
                                        item.setLinkM3u8(embed);
                                    } else {
                                        item.setLinkM3u8("");
                                    }
                                    epItems.add(item);
                                }
                            }
                            server.setServerData(epItems);
                            episodeServers.add(server);
                        }
                    }

                    final MovieDetailResponse responseModel = new MovieDetailResponse();
                    responseModel.setMovie(detail);
                    responseModel.setEpisodes(episodeServers);
                    postSuccess(callback, responseModel);
                } catch (Exception e) {
                    postError(callback, "Lỗi phân tích chi tiết Nguồn C: " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private <T> void postSuccess(final ApiClient.ApiCallback<T> callback, final T data) {
        if (callback == null)
            return;
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onSuccess(data);
            }
        });
    }

    private <T> void postError(final ApiClient.ApiCallback<T> callback, final String message) {
        if (callback == null)
            return;
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onError(message);
            }
        });
    }
}
