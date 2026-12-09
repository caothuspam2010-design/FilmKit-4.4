package com.filmkit.android44.network;

import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.util.Base64;

import com.filmkit.android44.model.Category;
import com.filmkit.android44.model.Episode;
import com.filmkit.android44.model.EpisodeItem;
import com.filmkit.android44.model.MovieDetail;
import com.filmkit.android44.model.MovieDetailResponse;
import com.filmkit.android44.model.MovieItem;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * TVHayClient - Kết nối và phân tích kho phim Thuyết Minh & Lồng Tiếng Việt.
 * Hỗ trợ song song 2 tên miền: tvhay.buzz (chính) và tvhayd.pro (dự phòng).
 */
public class TVHayClient {
    private static final String TAG = "TVHayClient";
    public static final String BASE_URL = "https://tvhay.buzz";
    public static final String FALLBACK_URL = "https://tvhayd.pro";
    public static final String PREFIX_SLUG = "tvhay_";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private static TVHayClient instance;
    private final OkHttpClient okHttpClient;
    private final Handler mainHandler;

    private TVHayClient() {
        this.okHttpClient = ApiClient.getInstance().getOkHttpClient();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public static synchronized TVHayClient getInstance() {
        if (instance == null) {
            instance = new TVHayClient();
        }
        return instance;
    }

    public void getHomepageMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMoviesFromUrl(BASE_URL + "/phim-moi", 1, callback);
    }

    public void getSeriesMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMoviesFromUrl(BASE_URL + "/phim-bo", 1, callback);
    }

    public void getSingleMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMoviesFromUrl(BASE_URL + "/phim-le", 1, callback);
    }

    public void getThuyetMinhMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMoviesFromUrl(BASE_URL + "/the-loai/hanh-dong", 1, callback);
    }

    public void getLongTiengMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMoviesFromUrl(BASE_URL + "/the-loai/co-trang", 1, callback);
    }

    public void getAnimeMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMoviesFromUrl(BASE_URL + "/the-loai/vien-tuong", 1, callback);
    }

    public void getCategoryMovies(String categorySlug, int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        String url;
        if (categorySlug == null || categorySlug.trim().isEmpty()) {
            url = BASE_URL + "/phim-moi";
        } else if (categorySlug.startsWith("http")) {
            url = categorySlug;
        } else if (categorySlug.startsWith("phim-") || categorySlug.startsWith("danh-sach/")) {
            url = BASE_URL + "/" + categorySlug;
        } else if (categorySlug.startsWith("the-loai/")) {
            url = BASE_URL + "/" + categorySlug;
        } else {
            url = BASE_URL + "/the-loai/" + categorySlug;
        }
        fetchMoviesFromUrl(url, page, callback);
    }

    public void searchMovies(final String query, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        if (query == null || query.trim().isEmpty()) {
            postSuccess(callback, new ArrayList<MovieItem>());
            return;
        }

        try {
            String encoded = URLEncoder.encode(query.trim(), "UTF-8");
            String searchApiUrl = BASE_URL + "/index.php?view=ajax-search&keyword=" + encoded;

            Request request = new Request.Builder()
                    .url(searchApiUrl)
                    .header("User-Agent", USER_AGENT)
                    .header("X-Requested-With", "XMLHttpRequest")
                    .header("Referer", BASE_URL + "/")
                    .header("Accept", "application/json, text/javascript, */*; q=0.01")
                    .build();

            okHttpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    fallbackSearchHtml(query, callback);
                }

                @Override
                public void onResponse(Call call, Response response) {
                    try {
                        if (!response.isSuccessful() || response.body() == null) {
                            fallbackSearchHtml(query, callback);
                            return;
                        }

                        String jsonStr = response.body().string();
                        List<MovieItem> list = new ArrayList<>();
                        JSONArray array = new JSONArray(jsonStr);

                        for (int i = 0; i < array.length(); i++) {
                            JSONObject obj = array.optJSONObject(i);
                            if (obj == null) continue;
                            String name = obj.optString("name", "").trim();
                            String slug = obj.optString("slug", "").trim();
                            String thumb = normalizeImageUrl(obj.optString("thumb", ""), BASE_URL);
                            int year = obj.optInt("year", 2025);
                            String lang = obj.optString("lang", "Thuyết Minh");

                            if (!name.isEmpty() && !slug.isEmpty()) {
                                MovieItem item = new MovieItem();
                                item.setName(name);
                                item.setSlug(PREFIX_SLUG + slug);
                                item.setOriginName("TVHay " + lang);
                                item.setPosterUrl(thumb);
                                item.setEpisodeCurrent(lang);
                                item.setQuality("FHD " + lang);
                                item.setYear(year);
                                list.add(item);
                            }
                        }

                        if (list.isEmpty()) {
                            fallbackSearchHtml(query, callback);
                        } else {
                            postSuccess(callback, list);
                        }
                    } catch (Exception e) {
                        fallbackSearchHtml(query, callback);
                    } finally {
                        response.close();
                    }
                }
            });
        } catch (Exception e) {
            fallbackSearchHtml(query, callback);
        }
    }

    private void fallbackSearchHtml(final String query, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        try {
            final String encoded = URLEncoder.encode(query.trim(), "UTF-8");
            String searchUrl = BASE_URL + "/tim-kiem?keyword=" + encoded;
            fetchMoviesFromUrl(searchUrl, 1, new ApiClient.ApiCallback<List<MovieItem>>() {
                @Override
                public void onSuccess(List<MovieItem> result) {
                    if (result != null && !result.isEmpty()) {
                        postSuccess(callback, result);
                    } else {
                        fallbackSearchAltUrl(query, encoded, callback);
                    }
                }

                @Override
                public void onError(String errorMessage) {
                    fallbackSearchAltUrl(query, encoded, callback);
                }
            });
        } catch (Exception e) {
            postError(callback, "Lỗi tìm kiếm TVHay: " + e.getMessage());
        }
    }

    private void fallbackSearchAltUrl(final String query, final String encoded,
                                      final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMoviesFromUrl(BASE_URL + "/?s=" + encoded, 1, callback);
    }

    private void fetchMoviesFromUrl(final String url, final int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        String finalUrl = appendPage(url, page);

        Request request = new Request.Builder()
                .url(finalUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", BASE_URL + "/")
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "vi,en-US;q=0.9,en;q=0.8")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                tryFallbackDomain(url, page, callback, e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        tryFallbackDomain(url, page, callback, "HTTP " + response.code());
                        return;
                    }

                    String html = response.body().string();
                    List<MovieItem> movies = parseMoviesFromHtml(html, BASE_URL);
                    if (movies.isEmpty() && url.contains("tvhay.buzz")) {
                        tryFallbackDomain(url, page, callback, "0 movies parsed");
                    } else {
                        postSuccess(callback, movies);
                    }
                } catch (Exception e) {
                    tryFallbackDomain(url, page, callback, e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private void tryFallbackDomain(final String originalUrl, final int page,
                                   final ApiClient.ApiCallback<List<MovieItem>> callback,
                                   final String prevError) {
        if (originalUrl != null && originalUrl.contains("tvhay.buzz")) {
            String fbUrl = appendPage(toFallbackUrl(originalUrl), page);

            Request request = new Request.Builder()
                    .url(fbUrl)
                    .header("User-Agent", USER_AGENT)
                    .header("Referer", FALLBACK_URL + "/")
                    .build();

            okHttpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    postError(callback, "Lỗi kết nối TVHay: " + prevError);
                }

                @Override
                public void onResponse(Call call, Response response) {
                    try {
                        if (!response.isSuccessful() || response.body() == null) {
                            postError(callback, "Lỗi TVHay: HTTP " + response.code());
                            return;
                        }
                        String html = response.body().string();
                        List<MovieItem> movies = parseMoviesFromHtml(html, FALLBACK_URL);
                        postSuccess(callback, movies);
                    } catch (Exception e) {
                        postError(callback, "Lỗi phân tích TVHay: " + e.getMessage());
                    } finally {
                        response.close();
                    }
                }
            });
        } else {
            postError(callback, "Lỗi TVHay: " + prevError);
        }
    }

    private static String appendPage(String url, int page) {
        if (page <= 1) return url;
        return url + (url.contains("?") ? "&page=" : "?page=") + page;
    }

    private static String toFallbackUrl(String url) {
        if (url == null) return "";
        String converted = url.replace("https://tvhay.buzz", FALLBACK_URL)
                .replace("http://tvhay.buzz", FALLBACK_URL);
        converted = converted.replace("/tim-kiem?keyword=", "/search/?s=");
        if (converted.endsWith("/phim-moi")) {
            converted = converted.substring(0, converted.length() - "/phim-moi".length()) + "/";
        }
        if (converted.contains("/the-loai/") && !converted.contains("/the-loai/phim-")) {
            converted = converted.replaceFirst("/the-loai/([^/?#]+)", "/the-loai/phim-$1");
        }
        return converted;
    }

    private static String normalizeImageUrl(String url, String baseOrigin) {
        return SourceUtils.normalizeUrl(url, baseOrigin);
    }

    private List<MovieItem> parseMoviesFromHtml(String html, String baseOrigin) {
        List<MovieItem> movies = new ArrayList<>();
        if (html == null || html.isEmpty()) return movies;

        Pattern itemPattern = Pattern.compile("(?i)<div class=\"movie-item\">([\\s\\S]*?)(?=<div class=\"movie-item\"|\\Z)");
        Matcher matcher = itemPattern.matcher(html);

        while (matcher.find()) {
            String itemHtml = matcher.group(1);

            String slug = "";
            Matcher lm = SourceUtils.TVHAY_MOVIE_SLUG_PATTERN.matcher(itemHtml);
            if (lm.find()) {
                slug = lm.group(1).trim();
            }

            String title = "";
            Pattern titlePattern = Pattern.compile("(?i)<div class=\"movie-title\">([^<]+)</div>");
            Matcher tm = titlePattern.matcher(itemHtml);
            if (tm.find()) {
                title = Html.fromHtml(tm.group(1)).toString().trim();
            } else {
                Pattern t2 = Pattern.compile("(?i)title=\"([^\"]+)\"");
                Matcher tm2 = t2.matcher(itemHtml);
                if (tm2.find()) title = Html.fromHtml(tm2.group(1)).toString().trim();
            }

            String posterUrl = "";
            Matcher dsm = Pattern.compile("(?i)data-(?:src|original|thumb)=[\"']([^\"']+)[\"']").matcher(itemHtml);
            if (dsm.find()) {
                posterUrl = dsm.group(1).trim();
            }
            if (posterUrl.isEmpty()) {
                Pattern imgPattern = Pattern.compile("(?i)<img[^>]+src=\"([^\"]+)\"");
                Matcher im = imgPattern.matcher(itemHtml);
                while (im.find()) {
                    String cand = im.group(1).trim();
                    if (!cand.contains("placehold.co") && !cand.contains("data:image") && !cand.contains("banner")) {
                        posterUrl = cand;
                        break;
                    }
                }
            }
            posterUrl = normalizeImageUrl(posterUrl, baseOrigin);

            String label = "Thuyết Minh";
            Pattern labelPattern = Pattern.compile("(?i)<span class=\"movie-label\">([^<]+)</span>");
            Matcher lbm = labelPattern.matcher(itemHtml);
            if (lbm.find()) {
                label = Html.fromHtml(lbm.group(1)).toString().trim();
            }

            String epStatus = "";
            Pattern epPattern = Pattern.compile("(?i)<span class=\"movie-ep-status\">([^<]+)</span>");
            Matcher em = epPattern.matcher(itemHtml);
            if (em.find()) {
                epStatus = Html.fromHtml(em.group(1)).toString().trim();
            }

            int year = 2025;
            Pattern yearPattern = Pattern.compile("(?i)>(\\d{4})</span>");
            Matcher ym = yearPattern.matcher(itemHtml);
            if (ym.find()) {
                try {
                    year = Integer.parseInt(ym.group(1));
                } catch (Exception ignored) {}
            }

            if (!slug.isEmpty() && !title.isEmpty() && !slug.contains("{") && !title.contains("${")) {
                MovieItem item = new MovieItem();
                item.setName(title);
                item.setSlug(PREFIX_SLUG + slug);
                item.setOriginName("TVHay " + label);
                item.setPosterUrl(posterUrl);
                item.setEpisodeCurrent(epStatus.isEmpty() ? label : epStatus + " (" + label + ")");
                item.setQuality("FHD " + label);
                item.setYear(year);
                movies.add(item);
            }
        }

        if (movies.isEmpty()) {
            parseFallbackTemplateMovies(html, baseOrigin, movies);
        }
        return movies;
    }

    private void parseFallbackTemplateMovies(String html, String baseOrigin, List<MovieItem> movies) {
        Set<String> seenSlugs = new HashSet<>();
        Pattern innerPat = Pattern.compile("(?i)<div[^>]*class=\"[^\"]*inner[^\"]*\"[^>]*>([\\s\\S]*?)</li>");
        Matcher im = innerPat.matcher(html);
        while (im.find()) {
            String block = im.group(1);
            Matcher lm = SourceUtils.TVHAY_MOVIE_SLUG_PATTERN.matcher(block);
            if (!lm.find()) continue;
            String slug = lm.group(1).trim();
            if (slug.isEmpty() || slug.contains("{") || seenSlugs.contains(slug)) continue;

            String title = "";
            Matcher nm = Pattern.compile("(?i)<div[^>]*class=\"[^\"]*name[^\"]*\"[^>]*>[\\s\\S]*?<a[^>]*>([\\s\\S]*?)</a>").matcher(block);
            if (nm.find()) {
                String cleanInner = nm.group(1).replaceAll("(?i)<span[^>]*class=\"[^\"]*hide[^\"]*\"[^>]*>[\\s\\S]*?</span>", "");
                title = Html.fromHtml(cleanInner.replaceAll("<[^>]+>", " ")).toString().trim();
            }
            if (title.isEmpty()) {
                Matcher tm = Pattern.compile("(?i)title=[\"']([^\"']+)[\"']").matcher(block);
                if (tm.find()) {
                    title = Html.fromHtml(tm.group(1)).toString().replaceFirst("(?i)^TVHAY\\s+", "").trim();
                }
            }

            String originName = "";
            Matcher n2m = Pattern.compile("(?i)<div[^>]*class=\"[^\"]*name2[^\"]*\"[^>]*>([\\s\\S]*?)</div>").matcher(block);
            if (n2m.find()) {
                originName = Html.fromHtml(n2m.group(1)).toString().trim();
            }

            String posterUrl = "";
            Matcher pm = Pattern.compile("(?i)data-(?:original|src|lazy-src)=[\"']([^\"']+)[\"']").matcher(block);
            if (pm.find()) {
                posterUrl = pm.group(1).trim();
            }
            if (posterUrl.isEmpty()) {
                Matcher imgM = Pattern.compile("(?i)<img[^>]+src=[\"']([^\"']+)[\"']").matcher(block);
                while (imgM.find()) {
                    String cand = imgM.group(1).trim();
                    if (!cand.startsWith("data:image") && !cand.contains("placehold") && !cand.contains("blank")) {
                        posterUrl = cand;
                        break;
                    }
                }
            }
            posterUrl = normalizeImageUrl(posterUrl, baseOrigin);

            String status = "Thuyết Minh";
            Matcher sm = Pattern.compile("(?i)<div[^>]*class=\"[^\"]*status[^\"]*\"[^>]*>([\\s\\S]*?)</div>").matcher(block);
            if (sm.find()) {
                String s = Html.fromHtml(sm.group(1)).toString().trim();
                if (!s.isEmpty()) status = s;
            }

            if (!title.isEmpty()) {
                seenSlugs.add(slug);
                MovieItem item = new MovieItem();
                item.setName(title);
                item.setSlug(PREFIX_SLUG + slug);
                item.setOriginName(originName.isEmpty() ? "TVHay" : originName);
                item.setPosterUrl(posterUrl);
                item.setEpisodeCurrent(status);
                item.setQuality("FHD");
                item.setYear(2025);
                movies.add(item);
            }
        }
    }

    public void getMovieDetail(String fullSlug, final ApiClient.ApiCallback<MovieDetailResponse> callback) {
        String cleanSlug = fullSlug != null ? fullSlug.trim() : "";
        if (cleanSlug.startsWith(PREFIX_SLUG)) {
            cleanSlug = cleanSlug.substring(PREFIX_SLUG.length());
        }
        if (cleanSlug.isEmpty()) {
            postError(callback, "Slug phim TVHay không hợp lệ");
            return;
        }

        fetchMovieDetailFromOrigin(BASE_URL, cleanSlug, true, callback);
    }

    private void fetchMovieDetailFromOrigin(final String origin, final String movieSlug,
                                            final boolean allowFallbackDomain,
                                            final ApiClient.ApiCallback<MovieDetailResponse> callback) {
        final String movieDetailUrl = origin + "/phim/" + movieSlug;
        Request request = new Request.Builder()
                .url(movieDetailUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", origin + "/")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                if (allowFallbackDomain && BASE_URL.equals(origin)) {
                    fetchMovieDetailFromOrigin(FALLBACK_URL, movieSlug, false, callback);
                } else {
                    postError(callback, "Không thể kết nối máy chủ TVHay (" + e.getMessage() + ")");
                }
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        int code = response.code();
                        if (allowFallbackDomain && BASE_URL.equals(origin)) {
                            fetchMovieDetailFromOrigin(FALLBACK_URL, movieSlug, false, callback);
                        } else {
                            postError(callback, "Máy chủ TVHay lỗi HTTP " + code);
                        }
                        return;
                    }

                    String html = response.body().string();

                    String title = "";
                    Pattern titlePattern = Pattern.compile("(?i)<h1[^>]*class=\"[^\"]*movie-title[^\"]*\"[^>]*>([^<]+)</h1>");
                    Matcher tm = titlePattern.matcher(html);
                    if (tm.find()) {
                        title = Html.fromHtml(tm.group(1)).toString().trim();
                    } else {
                        Matcher h1m = Pattern.compile("(?i)<h1[^>]*>([\\s\\S]*?)</h1>").matcher(html);
                        if (h1m.find()) {
                            title = Html.fromHtml(h1m.group(1).replaceAll("<[^>]+>", " "))
                                    .toString().replaceFirst("(?i)^TVHAY\\s+", "").trim();
                        }
                    }
                    if (title.isEmpty()) {
                        Pattern t2 = Pattern.compile("(?i)<title>([^|<]+)");
                        Matcher tm2 = t2.matcher(html);
                        if (tm2.find()) title = tm2.group(1).trim();
                    }

                    String content = "";
                    Pattern descPattern = Pattern.compile("(?i)<div class=\"movie-description[^>]*>([\\s\\S]*?)</div>");
                    Matcher dm = descPattern.matcher(html);
                    if (dm.find()) {
                        content = Html.fromHtml(dm.group(1)).toString().trim();
                    }

                    String posterUrl = extractOgPosterUrl(html);

                    if (posterUrl.isEmpty()) {
                        Pattern dpm = Pattern.compile("(?i)<div class=\"[^\"]*(?:detail-poster|poster-img-box)[^\"]*\"[\\s\\S]*?<img[^>]+src=[\"']([^\"']+)[\"']");
                        Matcher dpMatcher = dpm.matcher(html);
                        if (dpMatcher.find()) {
                            posterUrl = dpMatcher.group(1).trim();
                        }
                    }

                    if (posterUrl.isEmpty()) {
                        Pattern imgPattern = Pattern.compile("(?i)<div class=\"movie-thumbnail[^\"]*\"[\\s\\S]*?<img[^>]+src=\"([^\"]+)\"");
                        Matcher im = imgPattern.matcher(html);
                        while (im.find()) {
                            String cand = im.group(1).trim();
                            if (!cand.contains("placehold.co") && !cand.contains("banner") && !cand.contains("data:image")) {
                                posterUrl = cand;
                                break;
                            }
                        }
                    }
                    posterUrl = normalizeImageUrl(posterUrl, origin);

                    String watchUrl = SourceUtils.extractTvHayWatchUrl(html, origin, movieSlug);

                    fetchEpisodesFromWatchPage(origin, watchUrl, title, content, posterUrl, movieSlug, callback);
                } catch (Exception e) {
                    if (allowFallbackDomain && BASE_URL.equals(origin)) {
                        fetchMovieDetailFromOrigin(FALLBACK_URL, movieSlug, false, callback);
                    } else {
                        postError(callback, "Lỗi đọc chi tiết TVHay: " + e.getMessage());
                    }
                } finally {
                    response.close();
                }
            }
        });
    }

    private void fetchEpisodesFromWatchPage(final String origin, final String watchUrl, final String title,
                                            final String content, final String posterUrl,
                                            final String movieSlug,
                                            final ApiClient.ApiCallback<MovieDetailResponse> callback) {
        Request request = new Request.Builder()
                .url(watchUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", origin + "/phim/" + movieSlug)
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                buildAndReturnDetail(title, content, posterUrl, movieSlug, watchUrl,
                        Collections.<EpisodeItem>emptyList(), callback);
            }

            @Override
            public void onResponse(Call call, Response response) {
                List<EpisodeItem> episodes = new ArrayList<>();
                try {
                    if (response.isSuccessful() && response.body() != null) {
                        String html = response.body().string();
                        Matcher em = SourceUtils.TVHAY_EPISODE_LINK_PATTERN.matcher(html);
                        Set<String> addedUrls = new HashSet<>();

                        while (em.find()) {
                            String epPath = em.group(1).trim();
                            String epText = Html.fromHtml(em.group(2).replaceAll("<[^>]+>", " ")).toString().trim();

                            if (epText.equalsIgnoreCase("Tiếp") || epText.equalsIgnoreCase("Trước")
                                    || epText.contains("Xem Phim") || epText.isEmpty()) {
                                continue;
                            }

                            if (!addedUrls.contains(epPath)) {
                                addedUrls.add(epPath);
                                EpisodeItem item = new EpisodeItem();
                                item.setName(SourceUtils.formatEpisodeName(epText));
                                item.setSlug(origin + epPath);
                                item.setFilename("TVHay");
                                episodes.add(item);
                            }
                        }
                    }
                } catch (Exception ignored) {
                } finally {
                    response.close();
                }

                SourceUtils.sortEpisodesAscending(episodes);
                buildAndReturnDetail(title, content, posterUrl, movieSlug, watchUrl, episodes, callback);
            }
        });
    }

    private void buildAndReturnDetail(final String title, final String content, final String posterUrl,
                                      final String movieSlug, final String watchUrl,
                                      List<EpisodeItem> episodes,
                                      final ApiClient.ApiCallback<MovieDetailResponse> callback) {
        MovieDetail detail = new MovieDetail();
        detail.setName(title.isEmpty() ? movieSlug : title);
        detail.setSlug(PREFIX_SLUG + movieSlug);
        detail.setOriginName("TVHay Thuyết Minh / Lồng Tiếng");
        detail.setContent(content.isEmpty() ? "Kho phim Thuyết Minh & Lồng Tiếng Việt chất lượng cao TVHay" : content);
        detail.setPosterUrl(posterUrl);
        detail.setThumbUrl(posterUrl);
        detail.setYear(2025);
        detail.setQuality("FHD 1080p");
        detail.setEpisodeCurrent(episodes.isEmpty() ? "Bản Đẹp" : episodes.size() + " tập");

        List<Category> catList = new ArrayList<>();
        catList.add(new Category("Thuyết Minh", "thuyet-minh"));
        catList.add(new Category("TVHay", "tvhay"));
        detail.setCategory(catList);

        List<Episode> serverList = new ArrayList<>();
        if (!episodes.isEmpty()) {
            Episode tvhayServer = new Episode();
            tvhayServer.setServerName("🎙️ TVHay (Thuyết Minh / Lồng Tiếng)");
            tvhayServer.setServerData(episodes);
            serverList.add(tvhayServer);
        } else {
            Episode singleSrv = new Episode();
            singleSrv.setServerName("🎙️ TVHay Server");
            EpisodeItem singleEp = new EpisodeItem();
            singleEp.setName("Xem Phim (Bản Đẹp)");
            singleEp.setSlug(watchUrl);
            singleEp.setFilename("TVHay");
            singleSrv.getServerData().add(singleEp);
            serverList.add(singleSrv);
        }

        final MovieDetailResponse response = new MovieDetailResponse();
        response.setMovie(detail);
        response.setEpisodes(serverList);
        postSuccess(callback, response);
    }

    public static String unwrapDirectM3u8(String url) {
        return SourceUtils.unwrapDirectM3u8(url);
    }

    public void resolveStreamUrl(final EpisodeItem episode, final ApiClient.ApiCallback<String> callback) {
        if (episode == null) {
            postError(callback, "Tập phim không hợp lệ");
            return;
        }

        String directM3u8 = unwrapDirectM3u8(episode.getLinkM3u8());
        if (isDirectPlayableStream(directM3u8)) {
            postSuccess(callback, directM3u8);
            return;
        }

        String epSlug = episode.getSlug() != null ? episode.getSlug().trim() : "";
        if (!epSlug.startsWith("http") && !epSlug.startsWith("/")) {
            postError(callback, "Không có liên kết xem tập này");
            return;
        }

        String watchUrl = epSlug.startsWith("http") ? epSlug : (BASE_URL + epSlug);
        resolveFromWatchUrl(watchUrl, episode, true, callback);
    }

    private void resolveFromWatchUrl(final String watchUrl, final EpisodeItem episode,
                                     final boolean allowFallbackDomain,
                                     final ApiClient.ApiCallback<String> callback) {
        String referer = watchUrl.startsWith(FALLBACK_URL) ? (FALLBACK_URL + "/") : (BASE_URL + "/");
        Request request = new Request.Builder()
                .url(watchUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", referer)
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                if (allowFallbackDomain && watchUrl.contains("tvhay.buzz")) {
                    resolveFromWatchUrl(toFallbackUrl(watchUrl), episode, false, callback);
                } else {
                    deliverEmbedOrError(episode, callback, e.getMessage());
                }
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        int code = response.code();
                        if (allowFallbackDomain && watchUrl.contains("tvhay.buzz")) {
                            resolveFromWatchUrl(toFallbackUrl(watchUrl), episode, false, callback);
                        } else {
                            deliverEmbedOrError(episode, callback, "HTTP " + code);
                        }
                        return;
                    }

                    final String watchOrigin = extractOrigin(watchUrl);
                    String html = response.body().string();

                    Pattern iframePattern = Pattern.compile("(?i)<iframe[^>]+src=[\"']([^\"']+)[\"']");
                    Matcher ifm = iframePattern.matcher(html);
                    String embedUrl = ifm.find() ? SourceUtils.normalizeUrl(ifm.group(1).trim(), watchOrigin) : "";

                    if (!embedUrl.isEmpty()) {
                        String directUnwrapped = unwrapDirectM3u8(embedUrl);
                        if (isDirectPlayableStream(directUnwrapped)) {
                            episode.setLinkM3u8(directUnwrapped);
                            postSuccess(callback, directUnwrapped);
                            return;
                        }
                    }

                    Pattern m3u8Pattern = Pattern.compile("(?i)https?://[^\"'\\s<>]+\\.m3u8[^\"'\\s<>]*");
                    Matcher mm = m3u8Pattern.matcher(html);
                    while (mm.find()) {
                        String unwrapped = unwrapDirectM3u8(mm.group(0));
                        if (isDirectPlayableStream(unwrapped)) {
                            episode.setLinkM3u8(unwrapped);
                            postSuccess(callback, unwrapped);
                            return;
                        }
                    }

                    // Kiểm tra danh sách link-item (tvhayd.pro chứa Base64 /tvc?id=... hoặc direct stream)
                    List<String> tvcOrEmbedCandidates = new ArrayList<>();
                    if (!embedUrl.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(embedUrl)) {
                        tvcOrEmbedCandidates.add(embedUrl);
                    }
                    Matcher linkItemM = Pattern.compile("(?i)class=[\"'][^\"']*link-item[^\"']*[\"'][^>]*data-link=[\"']([^\"']+)[\"']").matcher(html);
                    while (linkItemM.find()) {
                        String decoded = decodeDataLink(linkItemM.group(1), watchOrigin);
                        if (decoded == null || decoded.isEmpty() || SourceUtils.isBrokenPlaceholderUrl(decoded)) {
                            continue;
                        }
                        String unwrapped = unwrapDirectM3u8(decoded);
                        if (isDirectPlayableStream(unwrapped)) {
                            episode.setLinkM3u8(unwrapped);
                            postSuccess(callback, unwrapped);
                            return;
                        }
                        if (!tvcOrEmbedCandidates.contains(decoded)) {
                            tvcOrEmbedCandidates.add(decoded);
                        }
                    }

                    if (!tvcOrEmbedCandidates.isEmpty()) {
                        resolveCandidateChain(tvcOrEmbedCandidates, 0, watchOrigin, watchUrl, episode, callback);
                        return;
                    }

                    deliverEmbedOrError(episode, callback, "Không tìm thấy player TVHay");
                } catch (Exception e) {
                    deliverEmbedOrError(episode, callback, e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private void resolveCandidateChain(final List<String> candidates, final int index,
                                       final String origin, final String referer,
                                       final EpisodeItem episode,
                                       final ApiClient.ApiCallback<String> callback) {
        if (candidates == null || index >= candidates.size()) {
            deliverEmbedOrError(episode, callback, "Không tìm thấy luồng phát TVHay khả dụng");
            return;
        }
        final String candidate = SourceUtils.normalizeUrl(candidates.get(index), origin);
        if (candidate.contains("/tvc?id=")) {
            resolveTvcToPlay(candidate, origin, referer, episode, new ApiClient.ApiCallback<String>() {
                @Override
                public void onSuccess(String streamUrl) {
                    postSuccess(callback, streamUrl);
                }

                @Override
                public void onError(String err) {
                    resolveCandidateChain(candidates, index + 1, origin, referer, episode, callback);
                }
            });
            return;
        }
        if (candidate.contains("/play?id=")) {
            resolvePlayPage(candidate, origin, referer, episode, new ApiClient.ApiCallback<String>() {
                @Override
                public void onSuccess(String streamUrl) {
                    postSuccess(callback, streamUrl);
                }

                @Override
                public void onError(String err) {
                    resolveCandidateChain(candidates, index + 1, origin, referer, episode, callback);
                }
            });
            return;
        }
        resolveEmbedPlayer(candidate, referer, episode, false, new ApiClient.ApiCallback<String>() {
            @Override
            public void onSuccess(String streamUrl) {
                postSuccess(callback, streamUrl);
            }

            @Override
            public void onError(String err) {
                resolveCandidateChain(candidates, index + 1, origin, referer, episode, callback);
            }
        });
    }

    private void resolveTvcToPlay(final String tvcUrl, final String origin, final String referer,
                                  final EpisodeItem episode, final ApiClient.ApiCallback<String> callback) {
        Request request = new Request.Builder()
                .url(tvcUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", referer)
                .build();
        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                String directPlayFallback = tvcUrl.replace("/tvc?id=", "/play?id=");
                resolvePlayPage(directPlayFallback, origin, tvcUrl, episode, callback);
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    String playUrl = "";
                    if (response.isSuccessful() && response.body() != null) {
                        String html = response.body().string();
                        Matcher m = Pattern.compile("(?i)(https?://[^\"'\\s<>]+)?(/play\\?id=[^\"'\\s<>]+)").matcher(html);
                        if (m.find()) {
                            String raw = m.group(0).trim();
                            playUrl = SourceUtils.normalizeUrl(raw, origin);
                        }
                    }
                    if (playUrl.isEmpty()) {
                        playUrl = tvcUrl.replace("/tvc?id=", "/play?id=");
                    }
                    resolvePlayPage(playUrl, origin, tvcUrl, episode, callback);
                } catch (Exception e) {
                    callback.onError(e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private void resolvePlayPage(final String playUrl, final String origin, final String referer,
                                 final EpisodeItem episode, final ApiClient.ApiCallback<String> callback) {
        Request request = new Request.Builder()
                .url(playUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", referer)
                .build();
        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                callback.onError(e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        callback.onError("Play HTTP " + response.code());
                        return;
                    }
                    String html = response.body().string();
                    Matcher m3 = Pattern.compile("(?i)https?://[^\"'\\s<>]+\\.m3u8[^\"'\\s<>]*").matcher(html);
                    while (m3.find()) {
                        String direct = unwrapDirectM3u8(m3.group(0));
                        if (isDirectPlayableStream(direct)) {
                            episode.setLinkM3u8(direct);
                            callback.onSuccess(direct);
                            return;
                        }
                    }
                    Matcher ifr = Pattern.compile("(?i)<iframe[^>]+src=[\"']([^\"']+)[\"']").matcher(html);
                    if (ifr.find()) {
                        String innerEmbed = SourceUtils.normalizeUrl(ifr.group(1).trim(), origin);
                        if (!innerEmbed.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(innerEmbed)) {
                            if (episode.getLinkEmbed() == null || episode.getLinkEmbed().isEmpty()) {
                                episode.setLinkEmbed(innerEmbed);
                            }
                            resolveEmbedPlayer(innerEmbed, playUrl, episode, false, callback);
                            return;
                        }
                    }
                    callback.onError("Không tìm thấy luồng phát trong trang play TVHay");
                } catch (Exception e) {
                    callback.onError(e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private static String extractOrigin(String url) {
        if (url != null && url.contains("tvhayd.pro")) return FALLBACK_URL;
        return BASE_URL;
    }

    static String extractOgPosterUrl(String html) {
        if (html == null || html.isEmpty()) return "";
        String[] patterns = {
                "(?i)<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']",
                "(?i)<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:image[\"']",
                "(?i)<meta[^>]+name=[\"']twitter:image[\"'][^>]+content=[\"']([^\"']+)[\"']"
        };
        for (String p : patterns) {
            Matcher m = Pattern.compile(p).matcher(html);
            if (m.find()) {
                String cand = m.group(1).trim();
                if (!cand.isEmpty()) return cand;
            }
        }
        return "";
    }

    static String extractDirectStreamFromEmbedHtml(String html, String embedUrl) {
        if (html != null && !html.isEmpty()) {
            String unescaped = html
                    .replace("&quot;", "\"")
                    .replace("&#34;", "\"")
                    .replace("\\u0026", "&")
                    .replace("&amp;", "&")
                    .replace("\\/", "/");

            Matcher okHls = Pattern.compile("(?i)\"ondemandHls\"\\s*:\\s*\"(https?://[^\"]+\\.m3u8[^\"]*)\"").matcher(unescaped);
            if (okHls.find()) {
                String cand = unwrapDirectM3u8(okHls.group(1));
                if (isDirectPlayableStream(cand)) {
                    return cand;
                }
            }

            String streamUrl = SourceUtils.extractStreamVsMovM3u8(unescaped);
            if (streamUrl != null && !streamUrl.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(streamUrl)) {
                return streamUrl;
            }

            Matcher mM3u8 = Pattern.compile("(?i)https?://[^\"'\\s<>\\\\]+\\.m3u8[^\"'\\s<>\\\\]*").matcher(unescaped);
            while (mM3u8.find()) {
                String unwrapped = unwrapDirectM3u8(mM3u8.group(0));
                if (isDirectPlayableStream(unwrapped)) {
                    return unwrapped;
                }
            }
        }

        if (embedUrl != null && !embedUrl.isEmpty()) {
            String unwrapped = unwrapDirectM3u8(embedUrl);
            if (isDirectPlayableStream(unwrapped)) {
                return unwrapped;
            }
        }
        return null;
    }

    private void resolveEmbedPlayer(final String embedUrl, final String referer,
                                    final EpisodeItem episode,
                                    final boolean fallbackToEmbedOnFail,
                                    final ApiClient.ApiCallback<String> callback) {
        Request request = new Request.Builder()
                .url(embedUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", referer)
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                if (episode.getLinkEmbed() == null || episode.getLinkEmbed().isEmpty()) {
                    episode.setLinkEmbed(embedUrl);
                }
                if (fallbackToEmbedOnFail) {
                    deliverEmbedOrError(episode, callback, e.getMessage());
                } else {
                    postError(callback, e.getMessage());
                }
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        if (episode.getLinkEmbed() == null || episode.getLinkEmbed().isEmpty()) {
                            episode.setLinkEmbed(embedUrl);
                        }
                        if (fallbackToEmbedOnFail) {
                            deliverEmbedOrError(episode, callback, "Embed HTTP " + response.code());
                        } else {
                            postError(callback, "Embed HTTP " + response.code());
                        }
                        return;
                    }

                    String html = response.body().string();
                    String streamUrl = extractDirectStreamFromEmbedHtml(html, embedUrl);

                    if (streamUrl != null && !streamUrl.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(streamUrl)) {
                        episode.setLinkM3u8(streamUrl);
                        postSuccess(callback, streamUrl);
                    } else {
                        if (episode.getLinkEmbed() == null || episode.getLinkEmbed().isEmpty()) {
                            episode.setLinkEmbed(embedUrl);
                        }
                        if (fallbackToEmbedOnFail) {
                            deliverEmbedOrError(episode, callback, "Không tìm thấy luồng m3u8 trong embed");
                        } else {
                            postError(callback, "Không tìm thấy luồng m3u8 trong embed");
                        }
                    }
                } catch (Exception e) {
                    if (episode.getLinkEmbed() == null || episode.getLinkEmbed().isEmpty()) {
                        episode.setLinkEmbed(embedUrl);
                    }
                    if (fallbackToEmbedOnFail) {
                        deliverEmbedOrError(episode, callback, e.getMessage());
                    } else {
                        postError(callback, e.getMessage());
                    }
                } finally {
                    response.close();
                }
            }
        });
    }

    private static String decodeDataLink(String raw, String baseOrigin) {
        if (raw == null || raw.trim().isEmpty()) return "";
        String trimmed = raw.trim();
        if (trimmed.startsWith("http") || trimmed.startsWith("//") || trimmed.startsWith("/")) {
            return SourceUtils.normalizeUrl(trimmed, baseOrigin);
        }
        try {
            byte[] decoded = Base64.decode(trimmed, Base64.DEFAULT);
            String s = new String(decoded, "UTF-8").trim();
            return SourceUtils.normalizeUrl(s, baseOrigin);
        } catch (Exception ignored) {
            return trimmed;
        }
    }

    private static boolean isDirectPlayableStream(String url) {
        return SourceUtils.isDirectPlayableStream(url);
    }

    private void deliverEmbedOrError(EpisodeItem episode, ApiClient.ApiCallback<String> callback, String errorMsg) {
        String embed = episode.getLinkEmbed();
        if (embed != null && !embed.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(embed)) {
            postSuccess(callback, embed);
            return;
        }
        postError(callback, "Không thể giải mã luồng phát TVHay: " + errorMsg);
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
