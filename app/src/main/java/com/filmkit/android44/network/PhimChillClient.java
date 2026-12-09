package com.filmkit.android44.network;

import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.util.Log;

import com.filmkit.android44.model.Episode;
import com.filmkit.android44.model.EpisodeItem;
import com.filmkit.android44.model.MovieDetail;
import com.filmkit.android44.model.MovieDetailResponse;
import com.filmkit.android44.model.MovieItem;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * PhimChillClient - Kết nối & bóc tách kho phim HD phimchill.org (dự phòng phimmoichill.org).
 * Trích xuất trực tiếp luồng phát M3U8 tốc độ cao cho ExoPlayer Android 4.4 TV Box.
 */
public class PhimChillClient {
    private static final String TAG = "PhimChillClient";
    public static final String BASE_URL = "https://phimchill.org";
    public static final String MIRROR_URL = "https://phimmoichill.org";
    public static final String PREFIX_SLUG = "phimchill_";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private static PhimChillClient instance;
    private final OkHttpClient okHttpClient;
    private final Handler mainHandler;

    private PhimChillClient() {
        this.okHttpClient = ApiClient.getInstance().getOkHttpClient();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public static synchronized PhimChillClient getInstance() {
        if (instance == null) {
            instance = new PhimChillClient();
        }
        return instance;
    }

    public static String sanitizeImageUrl(String url) {
        if (url == null || url.trim().isEmpty()) return "";
        url = url.trim();
        if (url.startsWith("//")) {
            url = "https:" + url;
        } else if (url.startsWith("/")) {
            url = BASE_URL + url;
        }
        try {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < url.length(); i++) {
                char c = url.charAt(i);
                if (c <= 127 && c != ' ') {
                    sb.append(c);
                } else if (c == ' ') {
                    sb.append("%20");
                } else {
                    byte[] bytes = String.valueOf(c).getBytes("UTF-8");
                    for (byte b : bytes) {
                        sb.append(String.format("%%%02X", b));
                    }
                }
            }
            return sb.toString();
        } catch (Exception e) {
            return url.replace(" ", "%20");
        }
    }

    public static String cleanTitleForSearch(String title) {
        return SourceUtils.cleanTitleForSearch(title);
    }

    public static int extractEpisodeNumber(String name, String slug) {
        return SourceUtils.extractEpisodeNumber(name, slug);
    }

    public void getHomepageMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMoviesHtml(BASE_URL + "/danh-sach/phim-moi", false, callback);
    }

    public void getSingleMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMoviesHtml(BASE_URL + "/danh-sach/phim-le", false, callback);
    }

    public void getSeriesMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMoviesHtml(BASE_URL + "/danh-sach/phim-bo", false, callback);
    }

    public void getTheaterMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMoviesHtml(BASE_URL + "/danh-sach/phim-chieu-rap", false, callback);
    }

    public void getAnimeMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMoviesHtml(BASE_URL + "/the-loai/hoat-hinh", false, callback);
    }

    public void getCategoryMovies(String categorySlug, int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        String slug = categorySlug != null ? categorySlug.trim().toLowerCase() : "";
        String url;
        if (slug.isEmpty() || "phim-moi".equals(slug)) {
            url = BASE_URL + "/danh-sach/phim-moi";
        } else if (slug.startsWith("http")) {
            url = slug;
        } else if (slug.startsWith("danh-sach/") || slug.startsWith("the-loai/")) {
            url = BASE_URL + "/" + slug;
        } else if ("phim-le".equals(slug) || "phim-bo".equals(slug) || "phim-chieu-rap".equals(slug)) {
            url = BASE_URL + "/danh-sach/" + slug;
        } else {
            url = BASE_URL + "/the-loai/" + slug;
        }
        if (page > 1) {
            url += (url.contains("?") ? "&page=" : "?page=") + page;
        }
        fetchMoviesHtml(url, false, callback);
    }

    public void searchMovies(String query, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        if (query == null || query.trim().isEmpty()) {
            postSuccess(callback, new ArrayList<MovieItem>());
            return;
        }
        try {
            String encoded = URLEncoder.encode(query.trim(), "UTF-8");
            fetchMoviesHtml(BASE_URL + "/?search=" + encoded, true, callback);
        } catch (Exception e) {
            postError(callback, "Lỗi mã hóa từ khóa tìm kiếm: " + e.getMessage());
        }
    }

    private void fetchMoviesHtml(final String url, final boolean isSearch,
                                 final ApiClient.ApiCallback<List<MovieItem>> callback) {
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
                    if (!response.isSuccessful() || response.body() == null) {
                        postError(callback, "Lỗi kết nối PhimChill: HTTP " + response.code());
                        return;
                    }

                    String html = response.body().string();
                    List<MovieItem> list = parseMoviesFromHtml(html, isSearch);
                    postSuccess(callback, list);
                } catch (Exception e) {
                    postError(callback, "Lỗi phân tích PhimChill: " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private static boolean isInvalidPosterCandidate(String cand) {
        if (cand == null || cand.trim().isEmpty()) return true;
        String lower = cand.trim().toLowerCase();
        return lower.startsWith("data:image")
                || lower.contains("rating_on")
                || lower.contains("rating_off")
                || lower.contains("/img/cnt/")
                || lower.contains("placehold")
                || lower.contains("logo");
    }

    private static String extractPosterFromHtml(String fragment) {
        Matcher dm = Pattern.compile("(?i)data-(?:src|original|lazy-src)=[\"']([^\"']+)[\"']").matcher(fragment);
        while (dm.find()) {
            String cand = dm.group(1).trim();
            if (!isInvalidPosterCandidate(cand)) {
                return sanitizeImageUrl(cand);
            }
        }
        Matcher pm = Pattern.compile("(?i)<img[^>]+src=[\"']([^\"']+)[\"']").matcher(fragment);
        while (pm.find()) {
            String cand = pm.group(1).trim();
            if (!isInvalidPosterCandidate(cand)) {
                return sanitizeImageUrl(cand);
            }
        }
        return "";
    }

    private List<MovieItem> parseMoviesFromHtml(String html, boolean isSearch) {
        List<MovieItem> list = new ArrayList<>();
        if (html == null || html.isEmpty()) return list;

        Set<String> seenSlugs = new HashSet<>();

        // 1. Ưu tiên bóc tách thẻ article lưới chính TPost B (loại trừ sidebar TPost C)
        Pattern gridArticlePattern = Pattern.compile("(?i)<article[^>]*class=\"[^\"]*TPost\\s+B[^\"]*\"[^>]*>([\\s\\S]*?)</article>");
        parseArticlesIntoList(gridArticlePattern.matcher(html), seenSlugs, list);

        if (list.isEmpty() && !isSearch) {
            Pattern articlePattern = Pattern.compile("(?i)<article[^>]*class=\"[^\"]*post[^\"]*\"[^>]*>([\\s\\S]*?)</article>");
            parseArticlesIntoList(articlePattern.matcher(html), seenSlugs, list);
        }
        // 2. Fallback: Parse theo các link /phim/ (chỉ khi không phải trang tìm kiếm)
        if (list.isEmpty() && !isSearch) {
            Pattern linkPattern = Pattern.compile("(?i)<a\\s+([^>]*href=[\"'](?:https?://[^/]+)?/phim/([^\"'#?]+?)(?:\\.html)?[\"'][^>]*)>([\\s\\S]*?)</a>");
            Matcher m = linkPattern.matcher(html);

            while (m.find()) {
                String aAttrs = m.group(1);
                String rawSlug = m.group(2).trim();
                String inner = m.group(3);

                if (seenSlugs.contains(rawSlug)) continue;

                String title = "";
                Matcher tm1 = Pattern.compile("(?i)title=[\"']([^\"']+)[\"']").matcher(aAttrs);
                if (tm1.find()) {
                    title = Html.fromHtml(tm1.group(1)).toString().trim();
                }
                if (title.isEmpty()) {
                    Matcher tm2 = Pattern.compile("(?i)title=[\"']([^\"']+)[\"']").matcher(inner);
                    if (tm2.find()) {
                        title = Html.fromHtml(tm2.group(1)).toString().trim();
                    }
                }
                if (title.isEmpty()) {
                    Matcher h3m = Pattern.compile("(?i)<h3[^>]*>([\\s\\S]*?)</h3>").matcher(inner);
                    if (h3m.find()) {
                        title = Html.fromHtml(h3m.group(1).replaceAll("<[^>]+>", "")).toString().trim();
                    }
                }
                if (title.isEmpty()) {
                    title = Html.fromHtml(inner.replaceAll("<[^>]+>", " ")).toString().trim();
                    if (title.length() > 60) {
                        title = title.substring(0, 60);
                    }
                }

                String poster = extractPosterFromHtml(inner);

                int year = 2026;
                Matcher ym = Pattern.compile("\\b(19\\d{2}|20\\d{2})\\b").matcher(title);
                if (ym.find()) {
                    try {
                        year = Integer.parseInt(ym.group(1));
                    } catch (Exception ignored) {}
                }

                if (!title.isEmpty() && !poster.isEmpty()) {
                    seenSlugs.add(rawSlug);
                    MovieItem item = new MovieItem();
                    item.setName(title);
                    item.setOriginName("");
                    item.setSlug(PREFIX_SLUG + rawSlug);
                    item.setPosterUrl(poster);
                    item.setThumbUrl(poster);
                    item.setYear(year);
                    item.setQuality("FHD");
                    item.setLang("Vietsub");
                    list.add(item);
                }
            }
        }
        return list;
    }

    private void parseArticlesIntoList(Matcher am, Set<String> seenSlugs, List<MovieItem> list) {
        while (am.find()) {
            String artHtml = am.group(1);
            String rawSlug = "";
            Matcher sm = Pattern.compile("(?i)href=[\"']https?://[^/]+/phim/([^\"'#?]+?)(?:\\.html)?[\"']").matcher(artHtml);
            if (!sm.find()) {
                sm = Pattern.compile("(?i)href=[\"']/phim/([^\"'#?]+?)(?:\\.html)?[\"']").matcher(artHtml);
            }
            if (sm.find()) {
                rawSlug = sm.group(1).trim();
            }

            if (rawSlug.isEmpty() || seenSlugs.contains(rawSlug)) continue;

            String title = "";
            String originName = "";
            Matcher tm = Pattern.compile("(?i)<h2[^>]*class=\"[^\"]*Title[^\"]*\"[^>]*data-subtitle=\"([^\"]*)\"[^>]*>([\\s\\S]*?)</h2>").matcher(artHtml);
            if (tm.find()) {
                originName = Html.fromHtml(tm.group(1)).toString().trim();
                title = Html.fromHtml(tm.group(2)).toString().trim();
            } else {
                Matcher tm2 = Pattern.compile("(?i)<h2[^>]*class=\"[^\"]*Title[^\"]*\"[^>]*>([\\s\\S]*?)</h2>").matcher(artHtml);
                if (tm2.find()) {
                    title = Html.fromHtml(tm2.group(1)).toString().trim();
                }
            }

            String poster = extractPosterFromHtml(artHtml);

            String quality = "FHD";
            Matcher qm = Pattern.compile("(?i)<span[^>]*class=\"[^\"]*Qlty[^\"]*\"[^>]*>([\\s\\S]*?)</span>").matcher(artHtml);
            if (qm.find()) {
                quality = Html.fromHtml(qm.group(1)).toString().trim();
            }

            int year = 2026;
            Matcher ym = Pattern.compile("\\b(19\\d{2}|20\\d{2})\\b").matcher(title);
            if (ym.find()) {
                try {
                    year = Integer.parseInt(ym.group(1));
                } catch (Exception ignored) {}
            }

            if (!title.isEmpty() && !poster.isEmpty()) {
                seenSlugs.add(rawSlug);
                MovieItem item = new MovieItem();
                item.setName(title);
                item.setOriginName(originName);
                item.setSlug(PREFIX_SLUG + rawSlug);
                item.setPosterUrl(poster);
                item.setThumbUrl(poster);
                item.setYear(year);
                item.setQuality(quality.isEmpty() ? "FHD" : quality);
                item.setLang("Vietsub / Thuyết minh");
                list.add(item);
            }
        }
    }

    public void getMovieDetail(String rawSlug, final ApiClient.ApiCallback<MovieDetailResponse> callback) {
        String cleanSlug = rawSlug != null ? rawSlug.trim() : "";
        if (cleanSlug.startsWith(PREFIX_SLUG)) {
            cleanSlug = cleanSlug.substring(PREFIX_SLUG.length());
        }
        if (cleanSlug.endsWith(".html")) {
            cleanSlug = cleanSlug.substring(0, cleanSlug.length() - 5);
        }
        if (cleanSlug.isEmpty()) {
            postError(callback, "Slug phim PhimChill không hợp lệ");
            return;
        }

        fetchMovieDetailFromUrl(BASE_URL + "/phim/" + cleanSlug, cleanSlug, callback);
    }

    private void fetchMovieDetailFromUrl(final String pageUrl, final String finalCleanSlug,
                                         final ApiClient.ApiCallback<MovieDetailResponse> callback) {
        final String baseOrigin = BASE_URL;
        Request request = new Request.Builder()
                .url(pageUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", baseOrigin + "/")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                postError(callback, e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        postError(callback, "HTTP " + response.code());
                        return;
                    }

                    String html = response.body().string();
                    MovieDetail detail = new MovieDetail();

                    String title = "";
                    Matcher tm = Pattern.compile("(?i)<h1[^>]*>([\\s\\S]*?)</h1>").matcher(html);
                    if (tm.find()) {
                        title = Html.fromHtml(tm.group(1)).toString().trim();
                    }
                    if (title.isEmpty()) title = finalCleanSlug;
                    detail.setName(title);
                    detail.setSlug(PREFIX_SLUG + finalCleanSlug);

                    String origName = "";
                    Matcher om = Pattern.compile("(?i)<h2[^>]*>([\\s\\S]*?)</h2>").matcher(html);
                    if (om.find()) {
                        origName = Html.fromHtml(om.group(1)).toString().trim();
                    }
                    detail.setOriginName(origName);

                    String poster = "";
                    Matcher ogm = Pattern.compile("(?i)<meta[^>]+property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']").matcher(html);
                    if (!ogm.find()) {
                        ogm = Pattern.compile("(?i)<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:image[\"']").matcher(html);
                    }
                    if (ogm.find()) {
                        poster = ogm.group(1).trim();
                    }
                    if (poster.isEmpty()) {
                        Matcher pm = Pattern.compile("(?i)<img[^>]+src=[\"']([^\"']*(?:storage/images|uploads|poster)[^\"']*)[\"']").matcher(html);
                        if (pm.find()) {
                            poster = pm.group(1).trim();
                        }
                    }
                    if (poster.isEmpty()) {
                        Matcher pm2 = Pattern.compile("(?i)<img[^>]+src=[\"']([^\"']+\\.webp[^\"]*)[\"']").matcher(html);
                        if (pm2.find()) {
                            poster = pm2.group(1).trim();
                        }
                    }
                    poster = sanitizeImageUrl(poster);
                    detail.setPosterUrl(poster);
                    detail.setThumbUrl(poster);

                    String synopsis = "";
                    Matcher sm = Pattern.compile("(?i)<div[^>]+class=[\"'][^\"']*(?:film-info|content|description)[^\"']*[\"'][^>]*>([\\s\\S]*?)</div>").matcher(html);
                    if (sm.find()) {
                        synopsis = Html.fromHtml(sm.group(1).replaceAll("<[^>]+>", " ")).toString().trim();
                    }
                    detail.setContent(synopsis);
                    detail.setQuality("FHD");
                    detail.setLang("Vietsub / Thuyết minh");
                    detail.setYear(2026);

                    Map<Integer, EpisodeItem> epMap = new HashMap<>();
                    Pattern epPattern = Pattern.compile("(?i)<a\\s+[^>]*href=[\"']([^\"']*/phim/[^\"']*/tap-[^\"']+)[\"'][^>]*>([\\s\\S]*?)</a>");
                    Matcher em = epPattern.matcher(html);

                    while (em.find()) {
                        String watchHref = em.group(1).trim();
                        if (watchHref.startsWith("/")) watchHref = baseOrigin + watchHref;
                        String epRawText = Html.fromHtml(em.group(2).replaceAll("<[^>]+>", "")).toString().trim();

                        int epNum = extractEpisodeNumber(epRawText, watchHref);
                        if (epNum <= 0) epNum = epMap.size() + 1;

                        String epLabel = (watchHref.toLowerCase().contains("full") || epRawText.equalsIgnoreCase("FULL"))
                                ? "FULL HD" : ("Tập " + epNum);

                        if (!epMap.containsKey(epNum)) {
                            EpisodeItem item = new EpisodeItem();
                            item.setName(epLabel);
                            item.setSlug(watchHref);
                            item.setFilename("PhimChill");
                            epMap.put(epNum, item);
                        }
                    }

                    if (epMap.isEmpty()) {
                        Pattern watchBtnPattern = Pattern.compile("(?i)<a\\s+[^>]*href=[\"']([^\"']*(?:xem-phim|tap-)[^\"']*)[\"'][^>]*>[\\s\\S]*?Xem Phim[\\s\\S]*?</a>");
                        Matcher wbm = watchBtnPattern.matcher(html);
                        if (wbm.find()) {
                            String wHref = wbm.group(1).trim();
                            if (wHref.startsWith("/")) wHref = baseOrigin + wHref;
                            EpisodeItem item = new EpisodeItem();
                            item.setName("FULL HD");
                            item.setSlug(wHref);
                            item.setFilename("PhimChill");
                            epMap.put(1, item);
                        }
                    }

                    List<Integer> sortedKeys = new ArrayList<>(epMap.keySet());
                    Collections.sort(sortedKeys);
                    final List<EpisodeItem> episodes = new ArrayList<>();
                    for (Integer k : sortedKeys) {
                        episodes.add(epMap.get(k));
                    }

                    final List<Episode> serverList = new ArrayList<>();
                    if (!episodes.isEmpty()) {
                        Episode server = new Episode();
                        server.setServerName("⚡ PhimChill VIP");
                        server.setServerData(episodes);
                        serverList.add(server);
                    }

                    final MovieDetailResponse resp = new MovieDetailResponse();
                    resp.setMovie(detail);
                    resp.setEpisodes(serverList);
                    postSuccess(callback, resp);
                } catch (Exception e) {
                    postError(callback, "Lỗi xử lý chi tiết PhimChill: " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    public static String unwrapStreamUrl(String url) {
        if (url == null || url.trim().isEmpty()) return "";
        String trimmed = url.trim().replace("\\/", "/");
        if (trimmed.startsWith("//")) trimmed = "https:" + trimmed;

        Matcher m = Pattern.compile("(?i)[?&]url=([^&#]+)").matcher(trimmed);
        if (m.find()) {
            try {
                String candidate = URLDecoder.decode(m.group(1), "UTF-8");
                if (candidate.startsWith("//")) candidate = "https:" + candidate;
                return candidate;
            } catch (Exception ignored) {
                return m.group(1);
            }
        }
        return trimmed;
    }

    public void resolveStreamUrl(final EpisodeItem episode, final ApiClient.ApiCallback<String> callback) {
        if (episode == null) {
            postError(callback, "Tập phim không hợp lệ");
            return;
        }
        String direct = unwrapStreamUrl(episode.getLinkM3u8());
        if (SourceUtils.isDirectPlayableStream(direct) && !direct.contains("player?url=")) {
            deliverSuccess(direct, callback);
            return;
        }
        final String fallbackEmbed = unwrapStreamUrl(episode.getLinkEmbed());
        String slugUrl = episode.getSlug() != null ? episode.getSlug().trim() : "";
        if (slugUrl.startsWith("/")) {
            slugUrl = BASE_URL + slugUrl;
        }

        if (slugUrl.startsWith("http://") || slugUrl.startsWith("https://")) {
            resolveStreamUrl(slugUrl, new ApiClient.ApiCallback<String>() {
                @Override
                public void onSuccess(String streamUrl) {
                    deliverSuccess(streamUrl, callback);
                }

                @Override
                public void onError(String errorMessage) {
                    resolveFallbackEmbedForPhimChill(fallbackEmbed, errorMessage, callback);
                }
            });
            return;
        }

        resolveFallbackEmbedForPhimChill(fallbackEmbed, "Không có liên kết xem tập này", callback);
    }

    private void resolveFallbackEmbedForPhimChill(String fallbackEmbed, String errorMessage,
                                                  final ApiClient.ApiCallback<String> callback) {
        if (fallbackEmbed != null && !fallbackEmbed.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(fallbackEmbed)) {
            if (fallbackEmbed.contains("streamvsmov") && fallbackEmbed.contains("/video/")) {
                resolveStreamVsMov(fallbackEmbed, callback);
            } else {
                deliverSuccess(fallbackEmbed, callback);
            }
        } else {
            postError(callback, errorMessage);
        }
    }

    public void resolveStreamUrl(final String watchUrl, final ApiClient.ApiCallback<String> callback) {
        if (watchUrl == null || watchUrl.trim().isEmpty()) {
            postError(callback, "Đường dẫn xem rỗng");
            return;
        }

        String normalizedWatch = watchUrl.trim();
        if (normalizedWatch.startsWith("/")) {
            normalizedWatch = BASE_URL + normalizedWatch;
        }

        String unwrapped = unwrapStreamUrl(normalizedWatch);
        if (SourceUtils.isDirectPlayableStream(unwrapped) && !unwrapped.contains("player?url=")) {
            postSuccess(callback, unwrapped);
            return;
        }

        if (!normalizedWatch.startsWith("http://") && !normalizedWatch.startsWith("https://")) {
            postError(callback, "Đường dẫn xem PhimChill không hợp lệ");
            return;
        }

        resolveStreamFromWatchUrl(normalizedWatch, callback);
    }

    private void resolveStreamFromWatchUrl(final String watchUrl,
                                           final ApiClient.ApiCallback<String> callback) {
        Request request = new Request.Builder()
                .url(watchUrl)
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
                    if (!response.isSuccessful() || response.body() == null) {
                        postError(callback, "HTTP " + response.code());
                        return;
                    }

                    String html = response.body().string();

                    List<String> dataLinks = new ArrayList<>();
                    Matcher dlm = Pattern.compile("(?i)data-link=[\"']([^\"']+)[\"']").matcher(html);
                    while (dlm.find()) {
                        String dl = SourceUtils.normalizeUrl(dlm.group(1));
                        if (dl.startsWith("http://")) {
                            dl = "https://" + dl.substring(7);
                        }
                        if (!dl.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(dl) && !dataLinks.contains(dl)) {
                            dataLinks.add(dl);
                        }
                    }

                    for (String link : dataLinks) {
                        String unwrapLink = unwrapStreamUrl(link);
                        if (unwrapLink.contains(".m3u8") && !unwrapLink.contains("player?url=")
                                && !SourceUtils.isBrokenPlaceholderUrl(unwrapLink)) {
                            deliverSuccess(unwrapLink, callback);
                            return;
                        }
                    }

                    for (String link : dataLinks) {
                        if (link.contains("player?url=") || link.contains("player.phimapi.com")) {
                            String unwrapped = unwrapStreamUrl(link);
                            if (SourceUtils.isDirectPlayableStream(unwrapped)) {
                                deliverSuccess(unwrapped, callback);
                                return;
                            }
                        }
                    }

                    for (String link : dataLinks) {
                        if (link.contains(".mp4") && !SourceUtils.isBrokenPlaceholderUrl(link)) {
                            deliverSuccess(unwrapStreamUrl(link), callback);
                            return;
                        }
                    }

                    for (String link : dataLinks) {
                        String unwrapped = unwrapStreamUrl(link);
                        if (unwrapped.contains("streamvsmov") && unwrapped.contains("/video/")) {
                            resolveStreamVsMov(unwrapped, callback);
                            return;
                        }
                    }

                    Pattern m3u8Pat = Pattern.compile("(?i)(https?://[^\",';\\s<>]+\\.m3u8(?:\\?[^\",';\\s<>]*)?)");
                    Matcher m = m3u8Pat.matcher(html);
                    while (m.find()) {
                        String candidate = unwrapStreamUrl(m.group(1).trim());
                        if (candidate.startsWith("http") && candidate.contains(".m3u8")
                                && !SourceUtils.isBrokenPlaceholderUrl(candidate)) {
                            deliverSuccess(candidate, callback);
                            return;
                        }
                    }

                    for (String link : dataLinks) {
                        if (link.startsWith("http") && !SourceUtils.isBrokenPlaceholderUrl(link)) {
                            deliverSuccess(link, callback);
                            return;
                        }
                    }

                    postError(callback, "Không bóc tách được luồng phát từ PhimChill");
                } catch (Exception e) {
                    postError(callback, "Lỗi giải mã luồng PhimChill: " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private void resolveStreamVsMov(final String videoUrl, final ApiClient.ApiCallback<String> callback) {
        Matcher hm = Pattern.compile("https?://([^/]+)/video/([a-f0-9\\-]+)").matcher(videoUrl);
        if (!hm.find()) {
            deliverSuccess(videoUrl, callback);
            return;
        }

        final String host = hm.group(1);
        final String videoHash = hm.group(2);
        final String directMasterFallback = "https://" + host + "/stream/" + videoHash + "/master.m3u8";

        Request request = new Request.Builder()
                .url(videoUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", "https://" + host + "/")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                deliverSuccess(directMasterFallback, callback);
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        deliverSuccess(directMasterFallback, callback);
                        return;
                    }

                    String vHtml = response.body().string();
                    String parsedM3u8 = SourceUtils.extractStreamVsMovM3u8(vHtml);
                    deliverSuccess(parsedM3u8 != null ? parsedM3u8 : directMasterFallback, callback);
                } catch (Exception e) {
                    deliverSuccess(directMasterFallback, callback);
                } finally {
                    response.close();
                }
            }
        });
    }

    private void deliverSuccess(final String streamUrl, final ApiClient.ApiCallback<String> callback) {
        String unwrapped = unwrapStreamUrl(streamUrl);
        if (SourceUtils.isBrokenPlaceholderUrl(unwrapped)) {
            postError(callback, "Luồng PhimChill không khả dụng");
            return;
        }
        postSuccess(callback, unwrapped);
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
