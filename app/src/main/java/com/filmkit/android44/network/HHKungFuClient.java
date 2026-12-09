package com.filmkit.android44.network;

import android.os.Handler;
import android.os.Looper;
import android.text.Html;

import com.filmkit.android44.model.Category;
import com.filmkit.android44.model.Episode;
import com.filmkit.android44.model.EpisodeItem;
import com.filmkit.android44.model.MovieDetail;
import com.filmkit.android44.model.MovieDetailResponse;
import com.filmkit.android44.model.MovieItem;
import com.filmkit.android44.model.VideoQuality;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * HHKungFuClient - Kết nối và phân tích kho phim Hoạt Hình 3D Trung Quốc & Tu Tiên.
 * Hỗ trợ song song 2 tên miền: hhkungfu.ee (chính) và hoathinh3d.ee (dự phòng).
 */
public class HHKungFuClient {
    private static final String TAG = "HHKungFuClient";
    public static final String BASE_URL = "https://hhkungfu.ee";
    public static final String MIRROR_URL = "https://hoathinh3d.ee";
    public static final String PREFIX_SLUG = "hhkungfu_";
    public static final String HOATHINH3D_PREFIX_SLUG = "hoathinh3d_";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private static HHKungFuClient instance;
    private static HHKungFuClient hoatHinh3dInstance;
    private final OkHttpClient okHttpClient;
    private final Handler mainHandler;
    private final String baseUrl;
    private final String mirrorUrl;
    private final String prefixSlug;
    private final String displayName;

    private HHKungFuClient(String baseUrl, String mirrorUrl, String prefixSlug, String displayName) {
        this.okHttpClient = ApiClient.getInstance().getOkHttpClient();
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.baseUrl = baseUrl;
        this.mirrorUrl = mirrorUrl;
        this.prefixSlug = prefixSlug;
        this.displayName = displayName;
    }

    public static synchronized HHKungFuClient getInstance() {
        if (instance == null) {
            instance = new HHKungFuClient(BASE_URL, MIRROR_URL, PREFIX_SLUG, "HHKungFu");
        }
        return instance;
    }

    public static synchronized HHKungFuClient getHoatHinh3dInstance() {
        if (hoatHinh3dInstance == null) {
            hoatHinh3dInstance = new HHKungFuClient(MIRROR_URL, null, HOATHINH3D_PREFIX_SLUG, "Hoạt Hình 3D");
        }
        return hoatHinh3dInstance;
    }

    public static boolean isManagedSlug(String slug) {
        return slug != null && (slug.startsWith(PREFIX_SLUG) || slug.startsWith(HOATHINH3D_PREFIX_SLUG));
    }

    public static HHKungFuClient forSlug(String slug) {
        if (slug != null && slug.startsWith(HOATHINH3D_PREFIX_SLUG)) {
            return getHoatHinh3dInstance();
        }
        return getInstance();
    }

    public void getHomepageMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMovies(baseUrl, 1, true, callback);
    }

    public void getCategoryMovies(String categorySlug, int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        String cleanCat = categorySlug != null ? categorySlug.trim() : "";
        if (cleanCat.startsWith("category/")) {
            cleanCat = cleanCat.substring("category/".length());
        } else if (cleanCat.startsWith("the-loai/")) {
            cleanCat = cleanCat.substring("the-loai/".length());
        }
        String url;
        if (cleanCat.isEmpty() || "moi-cap-nhat".equalsIgnoreCase(cleanCat)) {
            url = baseUrl + "/moi-cap-nhat";
        } else if ("3d".equalsIgnoreCase(cleanCat) || "hoat-hinh-3d".equalsIgnoreCase(cleanCat)) {
            url = baseUrl;
        } else if (mirrorUrl != null && ("huyen-huyen".equalsIgnoreCase(cleanCat)
                || "tien-hiep".equalsIgnoreCase(cleanCat)
                || "co-trang".equalsIgnoreCase(cleanCat)
                || "do-thi".equalsIgnoreCase(cleanCat))) {
            // Các danh mục này 404 trên hhkungfu.ee nhưng hoạt động trực tiếp trên hoathinh3d.ee
            url = mirrorUrl + "/category/" + cleanCat;
        } else {
            url = baseUrl + "/category/" + cleanCat;
        }
        fetchMovies(url, page, true, callback);
    }

    public void searchMovies(final String query, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        if (query == null || query.trim().isEmpty()) {
            postSuccess(callback, new ArrayList<MovieItem>());
            return;
        }

        try {
            final String encoded = URLEncoder.encode(query.trim(), "UTF-8");
            String searchUrl = baseUrl + "/?s=" + encoded;
            fetchMovies(searchUrl, 1, false, callback);
        } catch (Exception e) {
            postError(callback, "Lỗi tìm kiếm " + displayName + ": " + e.getMessage());
        }
    }

    private void fetchMovies(final String url, final int page, final boolean allowFallback,
                             final ApiClient.ApiCallback<List<MovieItem>> callback) {
        String finalUrl = appendPage(url, page);

        Request request = new Request.Builder()
                .url(finalUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", baseUrl + "/")
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                tryMirrorUrl(url, page, allowFallback, callback);
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        tryMirrorUrl(url, page, allowFallback, callback);
                        return;
                    }

                    String html = response.body().string();
                    List<MovieItem> movies = parseMoviesFromHtml(html);
                    if (movies.isEmpty()) {
                        tryMirrorUrl(url, page, allowFallback, callback);
                    } else {
                        postSuccess(callback, movies);
                    }
                } catch (Exception e) {
                    tryMirrorUrl(url, page, allowFallback, callback);
                } finally {
                    response.close();
                }
            }
        });
    }

    private void tryMirrorUrl(String originalUrl, int page, final boolean allowFallback,
                              final ApiClient.ApiCallback<List<MovieItem>> callback) {
        if (mirrorUrl != null && originalUrl != null && originalUrl.contains("hhkungfu.ee")) {
            String mirrorBase = originalUrl.replace("https://hhkungfu.ee", mirrorUrl)
                    .replace("http://hhkungfu.ee", mirrorUrl);
            String mirrorUrlPaged = appendPage(mirrorBase, page);

            Request request = new Request.Builder()
                    .url(mirrorUrlPaged)
                    .header("User-Agent", USER_AGENT)
                    .header("Referer", mirrorUrl + "/")
                    .build();

            okHttpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    deliverFallbackList(allowFallback, callback);
                }

                @Override
                public void onResponse(Call call, Response response) {
                    try {
                        if (!response.isSuccessful() || response.body() == null) {
                            deliverFallbackList(allowFallback, callback);
                            return;
                        }
                        String html = response.body().string();
                        List<MovieItem> movies = parseMoviesFromHtml(html);
                        if (movies.isEmpty()) {
                            deliverFallbackList(allowFallback, callback);
                        } else {
                            postSuccess(callback, movies);
                        }
                    } catch (Exception e) {
                        deliverFallbackList(allowFallback, callback);
                    } finally {
                        response.close();
                    }
                }
            });
        } else {
            deliverFallbackList(allowFallback, callback);
        }
    }

    private static String appendPage(String url, int page) {
        if (page <= 1) return url;
        if (url.contains("?s=")) {
            return url + "&paged=" + page;
        }
        return url.endsWith("/") ? (url + "page/" + page + "/") : (url + "/page/" + page + "/");
    }

    private void deliverFallbackList(boolean allowFallback, ApiClient.ApiCallback<List<MovieItem>> callback) {
        if (allowFallback) {
            postError(callback, "Không thể tải danh sách phim từ " + displayName);
        } else {
            postSuccess(callback, new ArrayList<MovieItem>());
        }
    }

    private List<MovieItem> parseMoviesFromHtml(String html) {
        List<MovieItem> movies = new ArrayList<>();
        if (html == null || html.isEmpty()) return movies;

        Pattern articlePattern = Pattern.compile("(?i)<article[^>]*class=\"[^\"]*grid-item\\s+post-(\\d+)[^\"]*\"[^>]*>([\\s\\S]*?)</article>");
        Matcher matcher = articlePattern.matcher(html);

        while (matcher.find()) {
            String itemHtml = matcher.group(2);

            String slug = "";
            Pattern linkPattern = Pattern.compile("(?i)<a[^>]+href=\"(?:https?://[^/\"]+)?/([^\"#?]+)\"");
            Matcher lm = linkPattern.matcher(itemHtml);
            if (lm.find()) {
                slug = lm.group(1).trim();
            }

            String title = "";
            Pattern titlePattern = Pattern.compile("(?i)title=\"([^\"]+)\"|<h2[^>]*class=\"[^\"]*entry-title[^\"]*\"[^>]*>([^<]+)</h2>");
            Matcher tm = titlePattern.matcher(itemHtml);
            if (tm.find()) {
                title = tm.group(1) != null ? tm.group(1) : tm.group(2);
                title = Html.fromHtml(title).toString().trim();
            }

            String posterUrl = "";
            Pattern imgPattern = Pattern.compile("(?i)<img[^>]+data-src=\"([^\"]+)\"|<img[^>]+src=\"([^\"]+)\"");
            Matcher im = imgPattern.matcher(itemHtml);
            if (im.find()) {
                posterUrl = im.group(1) != null ? im.group(1).trim() : im.group(2).trim();
            }

            String status = "4K 3D";
            Pattern statusPattern = Pattern.compile("(?i)<span class=\"[^\"]*status[^\"]*\">([^<]+)</span>|<span class=\"[^\"]*episode[^\"]*\">([^<]+)</span>");
            Matcher sm = statusPattern.matcher(itemHtml);
            if (sm.find()) {
                status = Html.fromHtml(sm.group(1) != null ? sm.group(1) : sm.group(2)).toString().trim();
            }

            if (!slug.isEmpty() && !title.isEmpty()) {
                MovieItem item = new MovieItem();
                item.setName(title);
                item.setSlug(prefixSlug + slug);
                item.setOriginName(displayName + " 4K Vietsub");
                item.setPosterUrl(SourceUtils.normalizeUrl(posterUrl, baseUrl));
                item.setEpisodeCurrent(status);
                item.setQuality("4K Vietsub");
                item.setYear(2025);
                movies.add(item);
            }
        }
        return movies;
    }

    public void getMovieDetail(String fullSlug, final ApiClient.ApiCallback<MovieDetailResponse> callback) {
        String cleanSlug = fullSlug != null ? fullSlug.trim() : "";
        if (cleanSlug.startsWith(prefixSlug)) {
            cleanSlug = cleanSlug.substring(prefixSlug.length());
        } else if (cleanSlug.startsWith(PREFIX_SLUG)) {
            cleanSlug = cleanSlug.substring(PREFIX_SLUG.length());
        } else if (cleanSlug.startsWith(HOATHINH3D_PREFIX_SLUG)) {
            cleanSlug = cleanSlug.substring(HOATHINH3D_PREFIX_SLUG.length());
        }
        if (cleanSlug.startsWith("http")) {
            cleanSlug = cleanSlug.replaceAll("(?i)^https?://[^/]+/?", "");
        }
        while (cleanSlug.startsWith("/")) {
            cleanSlug = cleanSlug.substring(1);
        }

        final String movieSlug = cleanSlug;
        final String movieDetailUrl = baseUrl + "/" + movieSlug;

        Request request = new Request.Builder()
                .url(movieDetailUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", baseUrl + "/")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                fallbackMirrorDetail(movieSlug, callback, e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        fallbackMirrorDetail(movieSlug, callback, "HTTP " + response.code());
                        return;
                    }
                    String html = response.body().string();
                    parseDetailAndEpisodes(html, movieSlug, callback);
                } catch (Exception e) {
                    fallbackMirrorDetail(movieSlug, callback, e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private void fallbackMirrorDetail(final String movieSlug, final ApiClient.ApiCallback<MovieDetailResponse> callback,
                                      final String prevError) {
        if (mirrorUrl == null || mirrorUrl.equalsIgnoreCase(baseUrl)) {
            postError(callback, "Không thể tải phim từ " + displayName + " (" + prevError + ")");
            return;
        }
        String mirrorDetailUrl = mirrorUrl + "/" + movieSlug;
        Request request = new Request.Builder()
                .url(mirrorDetailUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", mirrorUrl + "/")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                postError(callback, "Không thể tải phim từ " + displayName + " (" + prevError + ")");
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        postError(callback, "Không thể tải phim từ " + displayName + " (Mirror HTTP " + response.code() + ")");
                        return;
                    }
                    String html = response.body().string();
                    parseDetailAndEpisodes(html, movieSlug, callback);
                } catch (Exception e) {
                    postError(callback, "Không thể tải phim từ " + displayName + " (" + e.getMessage() + ")");
                } finally {
                    response.close();
                }
            }
        });
    }

    private void parseDetailAndEpisodes(String html, final String movieSlug,
                                        final ApiClient.ApiCallback<MovieDetailResponse> callback) {
        String title = "";
        Pattern titlePattern = Pattern.compile("(?i)<h1[^>]*class=\"[^\"]*entry-title[^\"]*\"[^>]*>([^<]+)</h1>");
        Matcher tm = titlePattern.matcher(html);
        if (tm.find()) {
            title = Html.fromHtml(tm.group(1)).toString().trim();
        } else {
            Pattern t2 = Pattern.compile("(?i)<title>([^|<]+)");
            Matcher tm2 = t2.matcher(html);
            if (tm2.find()) title = tm2.group(1).trim();
        }

        String content = "";
        Pattern descPattern = Pattern.compile("(?i)<div class=\"entry-content[^\"]*\">([\\s\\S]*?)</div>|<div class=\"film-content[^\"]*\">([\\s\\S]*?)</div>");
        Matcher dm = descPattern.matcher(html);
        if (dm.find()) {
            content = Html.fromHtml(dm.group(1) != null ? dm.group(1) : dm.group(2)).toString().trim();
        }

        String posterUrl = "";
        Pattern imgPattern = Pattern.compile("(?i)<div class=\"movie-poster[^\"]*\"[\\s\\S]*?<img[^>]+src=\"([^\"]+)\"|<img[^>]+class=\"[^\"]*film-poster-img[^\"]*\"[^>]+src=\"([^\"]+)\"");
        Matcher im = imgPattern.matcher(html);
        if (im.find()) {
            posterUrl = SourceUtils.normalizeUrl(im.group(1) != null ? im.group(1) : im.group(2), baseUrl);
        }

        Pattern epAnchorPattern = Pattern.compile("(?is)<a([^>]*(?:data-post-id=|href=\"[^\"]*(?:watch-|xem-phim-)[^\"]*\")[^>]*)>([\\s\\S]*?)</a>");
        Pattern postIdAttr = Pattern.compile("(?i)data-post-id=\"(\\d+)\"");
        Pattern epAttr = Pattern.compile("(?i)data-ep=\"([^\"]+)\"");
        Pattern svAttr = Pattern.compile("(?i)data-sv=\"(\\d+)\"");
        Pattern hrefAttr = Pattern.compile("(?i)href=\"([^\"]+)\"");
        Pattern titleAttr = Pattern.compile("(?i)title=\"([^\"]*)\"");
        Matcher em = epAnchorPattern.matcher(html);

        List<EpisodeItem> server1Episodes = new ArrayList<>();
        List<EpisodeItem> server2Episodes = new ArrayList<>();
        Set<String> addedUrls = new HashSet<>();

        while (em.find()) {
            String attrs = em.group(1);
            String innerText = em.group(2);
            Matcher hm = hrefAttr.matcher(attrs);
            if (!hm.find()) continue;
            String rawHref = hm.group(1).trim();
            if (rawHref.isEmpty() || rawHref.startsWith("#") || rawHref.startsWith("javascript:")) continue;
            if (attrs.contains("Xem Ngay") || innerText.contains("Xem Phim")) continue;

            String href = SourceUtils.normalizeUrl(rawHref, baseUrl);
            if (addedUrls.contains(href)) continue;

            Matcher pm = postIdAttr.matcher(attrs);
            Matcher epM = epAttr.matcher(attrs);
            Matcher svM = svAttr.matcher(attrs);
            if (!pm.find() && !href.contains("/watch-") && !href.contains("/xem-phim-")) continue;

            addedUrls.add(href);
            String postId = (pm.find(0) ? pm.group(1) : "0");
            String dataEp = epM.find() ? epM.group(1).trim() : extractEpisodeKeyFromUrl(href);
            String dataSv = svM.find() ? svM.group(1).trim() : (href.toLowerCase().contains("sv2") ? "2" : "1");

            Matcher tAttrM = titleAttr.matcher(attrs);
            String epTitle = tAttrM.find() ? Html.fromHtml(tAttrM.group(1)).toString().trim() : "";
            if (epTitle.isEmpty()) {
                epTitle = Html.fromHtml(innerText).toString().trim();
            }
            if (epTitle.isEmpty()) {
                epTitle = "Tập " + dataEp;
            }

            EpisodeItem item = new EpisodeItem();
            item.setName(SourceUtils.formatEpisodeName(epTitle));
            item.setSlug(href);
            item.setFilename(postId + ":" + normalizeChapterSt(dataEp, href) + ":" + dataSv);

            if ("2".equals(dataSv)) {
                server2Episodes.add(item);
            } else {
                server1Episodes.add(item);
            }
        }

        if (!server1Episodes.isEmpty()) {
            Collections.reverse(server1Episodes);
            SourceUtils.sortEpisodesAscending(server1Episodes);
        }
        if (!server2Episodes.isEmpty()) {
            Collections.reverse(server2Episodes);
            SourceUtils.sortEpisodesAscending(server2Episodes);
        }

        MovieDetail detail = new MovieDetail();
        detail.setName(title.isEmpty() ? movieSlug : title);
        detail.setSlug(prefixSlug + movieSlug);
        detail.setOriginName(displayName + " Hoạt Hình 3D 4K");
        detail.setContent(content.isEmpty() ? "Kho phim hoạt hình 3D Trung Quốc & Tu Tiên chất lượng cao 4K" : content);
        detail.setPosterUrl(posterUrl);
        detail.setThumbUrl(posterUrl);
        detail.setYear(2025);
        detail.setQuality("4K Vietsub");
        detail.setEpisodeCurrent(server1Episodes.isEmpty()
                ? (server2Episodes.isEmpty() ? "Hoàn Tất" : server2Episodes.size() + " tập")
                : server1Episodes.size() + " tập");

        List<Category> catList = new ArrayList<>();
        catList.add(new Category("Hoạt Hình 3D", "hoat-hinh-3d"));
        catList.add(new Category(displayName, prefixSlug.replace("_", "")));
        detail.setCategory(catList);

        List<Episode> episodeServers = new ArrayList<>();
        if (!server1Episodes.isEmpty()) {
            Episode srv1 = new Episode();
            srv1.setServerName("🐉 " + displayName + " (Vietsub 4K)");
            srv1.setServerData(server1Episodes);
            episodeServers.add(srv1);
        }
        if (!server2Episodes.isEmpty()) {
            Episode srv2 = new Episode();
            srv2.setServerName("🎙️ " + displayName + " (Thuyết Minh 4K)");
            srv2.setServerData(server2Episodes);
            episodeServers.add(srv2);
        }

        if (episodeServers.isEmpty()) {
            Episode fallbackSrv = new Episode();
            fallbackSrv.setServerName("🐉 " + displayName + " (Vietsub 4K)");
            EpisodeItem fallbackEp = new EpisodeItem();
            fallbackEp.setName("Xem Phim (Tập 1 Full)");
            fallbackEp.setSlug(baseUrl + "/watch-" + movieSlug + "/tap-1-sv1.html");
            fallbackEp.setFilename("0:tap-1:1");
            fallbackSrv.getServerData().add(fallbackEp);
            episodeServers.add(fallbackSrv);
        }

        final MovieDetailResponse resultResponse = new MovieDetailResponse();
        resultResponse.setMovie(detail);
        resultResponse.setEpisodes(episodeServers);
        postSuccess(callback, resultResponse);
    }

    private static String extractEpisodeKeyFromUrl(String url) {
        if (url == null) return "tap-1";
        Matcher m = Pattern.compile("(?i)(tap-\\d+)").matcher(url);
        if (m.find()) {
            return m.group(1).toLowerCase();
        }
        return "tap-1";
    }

    private static String normalizeChapterSt(String dataEp, String watchUrl) {
        String clean = dataEp != null ? dataEp.trim() : "";
        if (clean.matches("\\d+")) {
            return "tap-" + clean;
        }
        if (clean.matches("(?i)tap-\\d+")) {
            return clean.toLowerCase();
        }
        return extractEpisodeKeyFromUrl(watchUrl);
    }

    public void resolveStreamUrl(final EpisodeItem episode, final ApiClient.ApiCallback<String> callback) {
        if (episode == null) {
            postError(callback, "Tập phim không hợp lệ");
            return;
        }

        String directM3u8 = SourceUtils.unwrapDirectM3u8(episode.getLinkM3u8());
        if (SourceUtils.isDirectPlayableStream(directM3u8)) {
            postSuccess(callback, directM3u8);
            return;
        }

        String epSlug = episode.getSlug() != null ? episode.getSlug().trim() : "";
        String postId = "0";
        String dataEp = "";
        String dataSv = "";

        String filename = episode.getFilename();
        if (filename != null && filename.contains(":")) {
            String[] parts = filename.split(":");
            if (parts.length >= 1 && !parts[0].trim().isEmpty()) postId = parts[0].trim();
            if (parts.length >= 2 && !parts[1].trim().isEmpty()) dataEp = parts[1].trim();
            if (parts.length >= 3 && !parts[2].trim().isEmpty()) dataSv = parts[2].trim();
        }
        dataEp = normalizeChapterSt(dataEp, epSlug);
        if (dataSv.isEmpty()) {
            dataSv = epSlug.toLowerCase().contains("sv2") ? "2" : "1";
        }

        // Nếu chưa có postId hợp lệ, đi thẳng vào trang xem để tránh gọi AJAX post_id=0 chắc chắn lỗi
        if ("0".equals(postId)) {
            fallbackFromWatchPage(episode, dataEp, dataSv, callback);
            return;
        }

        boolean isTm = "2".equals(dataSv);
        String[] types = isTm
                ? new String[]{"tiktm", "vip4ktm", "pro_tm", "tiktik"}
                : new String[]{"tiktik", "vip4k", "pro", "vip4kv2"};
        requestAjaxPlayerTypes(postId, dataEp, dataSv, types, 0, episode, true, callback);
    }

    private void requestAjaxPlayerTypes(final String postId, final String dataEp, final String dataSv,
                                        final String[] types, final int typeIndex,
                                        final EpisodeItem episode, final boolean allowWatchFallback,
                                        final ApiClient.ApiCallback<String> callback) {
        if (types == null || typeIndex >= types.length) {
            if (allowWatchFallback) {
                fallbackFromWatchPage(episode, dataEp, dataSv, callback);
            } else {
                postError(callback, "Không tìm thấy luồng phát " + displayName);
            }
            return;
        }

        final String serverType = types[typeIndex];
        String refererUrl = (episode.getSlug() != null && episode.getSlug().startsWith("http"))
                ? episode.getSlug() : (baseUrl + "/");
        String targetOrigin = refererUrl.contains("hoathinh3d.ee") ? MIRROR_URL : baseUrl;
        String ajaxUrl = targetOrigin + "/player/player.php?action=dox_ajax_player&post_id=" + postId
                + "&chapter_st=" + dataEp + "&sv=" + dataSv + "&type=" + serverType;

        Request request = new Request.Builder()
                .url(ajaxUrl)
                .header("User-Agent", USER_AGENT)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Referer", refererUrl)
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                requestAjaxPlayerTypes(postId, dataEp, dataSv, types, typeIndex + 1, episode, allowWatchFallback, callback);
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        requestAjaxPlayerTypes(postId, dataEp, dataSv, types, typeIndex + 1, episode, allowWatchFallback, callback);
                        return;
                    }

                    String html = response.body().string();
                    Pattern p = Pattern.compile("(?i)src=[\"']([^\"']+)[\"']");
                    Matcher m = p.matcher(html);
                    String embedOrM3u8 = m.find() ? normalizeUrl(m.group(1)) : "";

                    if (!embedOrM3u8.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(embedOrM3u8)) {
                        postSuccess(callback, embedOrM3u8);
                    } else {
                        requestAjaxPlayerTypes(postId, dataEp, dataSv, types, typeIndex + 1, episode, allowWatchFallback, callback);
                    }
                } catch (Exception e) {
                    requestAjaxPlayerTypes(postId, dataEp, dataSv, types, typeIndex + 1, episode, allowWatchFallback, callback);
                } finally {
                    response.close();
                }
            }
        });
    }

    private void fallbackFromWatchPage(final EpisodeItem episode, final String dataEp, final String dataSv,
                                       final ApiClient.ApiCallback<String> callback) {
        fallbackFromWatchPage(episode.getSlug(), episode, dataEp, dataSv, true, callback);
    }

    private void fallbackFromWatchPage(final String watchUrl, final EpisodeItem episode, final String dataEp,
                                       final String dataSv, final boolean allowMirrorRetry,
                                       final ApiClient.ApiCallback<String> callback) {
        if (watchUrl == null || !watchUrl.startsWith("http")) {
            postError(callback, "Không tìm thấy liên kết xem tập");
            return;
        }

        final String refererOrigin = watchUrl.contains("hoathinh3d.ee") ? MIRROR_URL : baseUrl;
        Request request = new Request.Builder()
                .url(watchUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", refererOrigin + "/")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                if (allowMirrorRetry && mirrorUrl != null && watchUrl.contains("hhkungfu.ee")) {
                    String mirrorWatch = watchUrl.replace("https://hhkungfu.ee", mirrorUrl).replace("http://hhkungfu.ee", mirrorUrl);
                    fallbackFromWatchPage(mirrorWatch, episode, dataEp, dataSv, false, callback);
                } else {
                    postError(callback, "Lỗi kết nối trang xem " + displayName + ": " + e.getMessage());
                }
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        int code = response.code();
                        if (allowMirrorRetry && mirrorUrl != null && watchUrl.contains("hhkungfu.ee")) {
                            String mirrorWatch = watchUrl.replace("https://hhkungfu.ee", mirrorUrl).replace("http://hhkungfu.ee", mirrorUrl);
                            fallbackFromWatchPage(mirrorWatch, episode, dataEp, dataSv, false, callback);
                        } else {
                            postError(callback, "Lỗi HTTP " + code);
                        }
                        return;
                    }

                    String html = response.body().string();
                    Pattern m3u8Pat = Pattern.compile("(?i)https?://[^\"'\\s<>]+\\.m3u8[^\"'\\s<>]*");
                    Matcher mm = m3u8Pat.matcher(html);
                    if (mm.find()) {
                        postSuccess(callback, normalizeUrl(mm.group(0)));
                        return;
                    }

                    Pattern iframePat = Pattern.compile("(?i)<iframe[^>]+src=[\"']([^\"']+)[\"']");
                    Matcher ifm = iframePat.matcher(html);
                    if (ifm.find()) {
                        String ifrUrl = normalizeUrl(ifm.group(1));
                        if (!SourceUtils.isBrokenPlaceholderUrl(ifrUrl)) {
                            postSuccess(callback, ifrUrl);
                            return;
                        }
                    }

                    // Nếu trang xem có post_id nhúng sẵn, gọi ngược lại AJAX player với đầy đủ nút #list_sv
                    Matcher pm = Pattern.compile("(?i)(?:postid-|data-post-id=[\"']|post_id\\s*[:=]\\s*[\"']?)(\\d+)").matcher(html);
                    if (pm.find()) {
                        String detectedPostId = pm.group(1);
                        if (!"0".equals(detectedPostId)) {
                            boolean preferTm = "2".equals(dataSv);
                            List<SourceUtils.YanServerOption> svButtons = SourceUtils.parseYanListSvButtons(html);
                            List<String> candidateTypes = new ArrayList<>();
                            for (SourceUtils.YanServerOption opt : svButtons) {
                                if (opt.thuyetMinh == preferTm && opt.type != null && !opt.type.isEmpty()) {
                                    candidateTypes.add(opt.type);
                                }
                            }
                            if (candidateTypes.isEmpty()) {
                                Collections.addAll(candidateTypes,
                                        preferTm ? new String[]{"tiktm", "vip4ktm", "pro_tm", "tiktik"}
                                                 : new String[]{"tiktik", "vip4k", "pro", "vip4kv2"});
                            }
                            requestAjaxPlayerTypes(detectedPostId, dataEp, dataSv,
                                    candidateTypes.toArray(new String[0]), 0, episode, false, callback);
                            return;
                        }
                    }

                    postError(callback, "Không tìm thấy luồng phát " + displayName);
                } catch (Exception e) {
                    postError(callback, e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    public void resolveStreamQualities(final String movieTitle, final String episodeSlug, final String episodeName,
                                       final ApiClient.ApiCallback<List<VideoQuality>> callback) {
        EpisodeItem dummy = new EpisodeItem();
        dummy.setSlug(episodeSlug);
        dummy.setName(episodeName);
        resolveStreamQualities(movieTitle, dummy, callback);
    }

    public void resolveStreamQualities(final String movieTitle, final EpisodeItem episode,
                                       final ApiClient.ApiCallback<List<VideoQuality>> callback) {
        if (episode == null) {
            postError(callback, "Tập phim không hợp lệ");
            return;
        }

        resolveStreamUrl(episode, new ApiClient.ApiCallback<String>() {
            @Override
            public void onSuccess(String streamUrl) {
                if (streamUrl == null || streamUrl.trim().isEmpty()
                        || SourceUtils.isBrokenPlaceholderUrl(streamUrl)) {
                    postError(callback, "Không tìm thấy luồng phát " + displayName + " tương thích");
                    return;
                }
                List<VideoQuality> list = new ArrayList<>();
                if (SourceUtils.isDirectPlayableStream(streamUrl)) {
                    list.add(new VideoQuality("🐉 " + displayName + " 4K", streamUrl, streamUrl, true));
                } else {
                    list.add(new VideoQuality("🌐 " + displayName + " WebView", streamUrl, streamUrl, true));
                }
                postSuccess(callback, list);
            }

            @Override
            public void onError(String errorMessage) {
                postError(callback, "Không tìm thấy luồng phát " + displayName + " tương thích: " + errorMessage);
            }
        });
    }

    private static int extractLastNumber(String text) {
        return SourceUtils.extractLastNumber(text);
    }

    private static String normalizeUrl(String url) {
        return SourceUtils.normalizeUrl(url);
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
