package com.filmkit.android44.network;

import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.util.Base64;
import android.util.Log;

import com.filmkit.android44.model.Category;
import com.filmkit.android44.model.Episode;
import com.filmkit.android44.model.EpisodeItem;
import com.filmkit.android44.model.MovieDetail;
import com.filmkit.android44.model.MovieDetailResponse;
import com.filmkit.android44.model.MovieItem;
import com.filmkit.android44.model.VideoQuality;

import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Client kết nối và xử lý luồng phim từ nguồn HHTM (Hoạt Hình Thuyết Minh) - hhtm.shop
 * Tối ưu giải mã luồng stream-plain / streamrpt2 M3U8 trực tiếp cho Android 4.4 KitKat ExoPlayer.
 */
public class HHTMClient {
    private static final String TAG = "HHTMClient";
    public static final String BASE_URL = "https://hhtm.shop";
    public static final String PREFIX_SLUG = "hhtm_";
    public static final String HH3DHAY_BASE_URL = "https://hh3dhay.shop";
    public static final String PREFIX_HH3DHAY = "hh3dhay_";
    public static final String YANHH3D_YOU_BASE_URL = "https://yanhh3d.you";
    public static final String PREFIX_YANHH3D_YOU = "yanhh3dyou_";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private static HHTMClient instance;
    private static HHTMClient hh3dHayInstance;
    private static HHTMClient yanHh3dYouInstance;

    private final OkHttpClient okHttpClient;
    private final Handler mainHandler;
    private final String baseUrl;
    private final String prefixSlug;
    private final String displayName;

    private HHTMClient(String baseUrl, String prefixSlug, String displayName) {
        // Origin occasionally stalls; fail reasonably fast while tolerating KitKat TLS/Wi-Fi latency
        this.okHttpClient = ApiClient.getInstance().getOkHttpClient().newBuilder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .build();
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.baseUrl = baseUrl;
        this.prefixSlug = prefixSlug;
        this.displayName = displayName;
    }

    public static synchronized HHTMClient getInstance() {
        if (instance == null) {
            instance = new HHTMClient(BASE_URL, PREFIX_SLUG, "HHTM.shop");
        }
        return instance;
    }

    public static synchronized HHTMClient getHh3dHayInstance() {
        if (hh3dHayInstance == null) {
            hh3dHayInstance = new HHTMClient(HH3DHAY_BASE_URL, PREFIX_HH3DHAY, "HH3DHay.shop");
        }
        return hh3dHayInstance;
    }

    public static synchronized HHTMClient getYanHh3dYouInstance() {
        if (yanHh3dYouInstance == null) {
            yanHh3dYouInstance = new HHTMClient(YANHH3D_YOU_BASE_URL, PREFIX_YANHH3D_YOU, "YanHH3D.you");
        }
        return yanHh3dYouInstance;
    }

    public static boolean isManagedSlug(String slug) {
        if (slug == null) return false;
        return slug.startsWith(PREFIX_SLUG)
                || slug.startsWith(PREFIX_HH3DHAY)
                || slug.startsWith(PREFIX_YANHH3D_YOU);
    }

    public static boolean isManagedWatchUrl(String url) {
        return SourceUtils.isHhtmUrl(url)
                || SourceUtils.isHh3dHayUrl(url)
                || SourceUtils.isYanHh3dYouUrl(url);
    }

    public static HHTMClient forSlugOrUrl(String slugOrUrl) {
        if (slugOrUrl != null) {
            if (slugOrUrl.startsWith(PREFIX_HH3DHAY) || SourceUtils.isHh3dHayUrl(slugOrUrl)) {
                return getHh3dHayInstance();
            }
            if (slugOrUrl.startsWith(PREFIX_YANHH3D_YOU) || SourceUtils.isYanHh3dYouUrl(slugOrUrl)) {
                return getYanHh3dYouInstance();
            }
        }
        return getInstance();
    }

    public void getHomepageMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchAndParseMovies(baseUrl + "/moi-cap-nhat", true, callback);
    }

    public void getCategoryMovies(String categorySlug, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        String url;
        if (categorySlug == null || categorySlug.trim().isEmpty() || "moi-cap-nhat".equalsIgnoreCase(categorySlug)) {
            url = baseUrl + "/moi-cap-nhat";
        } else if ("3d".equalsIgnoreCase(categorySlug) || "hoat-hinh-3d".equalsIgnoreCase(categorySlug)) {
            url = baseUrl + "/hoat-hinh-3d";
        } else if ("2d".equalsIgnoreCase(categorySlug) || "hoat-hinh-2d".equalsIgnoreCase(categorySlug)) {
            url = baseUrl + "/hoat-hinh-2d";
        } else if ("4k".equalsIgnoreCase(categorySlug) || "hoat-hinh-4k".equalsIgnoreCase(categorySlug)) {
            url = baseUrl + "/hoat-hinh-4k";
        } else if ("hoan-thanh".equalsIgnoreCase(categorySlug) || "dang-chieu".equalsIgnoreCase(categorySlug)
                || "phim-le".equalsIgnoreCase(categorySlug)) {
            url = baseUrl + "/" + categorySlug;
        } else if (categorySlug.startsWith("the-loai/")) {
            url = baseUrl + "/" + categorySlug;
        } else {
            url = baseUrl + "/the-loai/" + categorySlug;
        }
        fetchAndParseMovies(url, true, callback);
    }

    /**
     * Tìm kiếm trực tiếp theo ?keysearch=query.
     * Tắt allowFallback để không trả nhầm danh sách tuyển chọn khi không có kết quả.
     */
    public void searchMovies(String query, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        if (query == null || query.trim().isEmpty()) {
            postSuccess(callback, new ArrayList<MovieItem>());
            return;
        }
        try {
            String encoded = URLEncoder.encode(query.trim(), "UTF-8");
            String url = baseUrl + "/search?keysearch=" + encoded;
            fetchAndParseMovies(url, false, callback);
        } catch (Exception e) {
            postError(callback, "Lỗi mã hóa từ khóa tìm kiếm: " + e.getMessage());
        }
    }

    private void fetchAndParseMovies(final String url, final boolean allowFallback,
                                     final ApiClient.ApiCallback<List<MovieItem>> callback) {
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", baseUrl + "/")
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "vi,en-US;q=0.9,en;q=0.8")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, final IOException e) {
                Log.w(TAG, "Lỗi kết nối " + displayName + ": " + e.getMessage());
                postError(callback, "Không thể kết nối máy chủ " + displayName + " (" + e.getMessage() + ")");
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        postError(callback, "Máy chủ " + displayName + " phản hồi lỗi HTTP " + response.code());
                        return;
                    }

                    String html = response.body().string();
                    List<MovieItem> list = parseMoviesFromHtml(html);
                    postSuccess(callback, list);
                } catch (Exception e) {
                    postError(callback, "Lỗi đọc dữ liệu " + displayName + ": " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private List<MovieItem> parseMoviesFromHtml(String html) {
        List<MovieItem> movies = new ArrayList<>();
        if (html == null || html.isEmpty()) return movies;

        Pattern itemPattern = Pattern.compile("(?i)<div class=\"[^\"]*flw-item[^\"]*\">([\\s\\S]*?)(?=<div class=\"[^\"]*flw-item|\\Z)");
        Matcher matcher = itemPattern.matcher(html);

        while (matcher.find()) {
            String itemHtml = matcher.group(1);

            String title = "";
            Pattern titlePattern = Pattern.compile("(?i)<h3 class=\"[^\"]*film-name[^\"]*\">\\s*<a[^>]*title=\"([^\"]+)\"|<h3 class=\"[^\"]*film-name[^\"]*\">\\s*<a[^>]*>([^<]+)</a>");
            Matcher tm = titlePattern.matcher(itemHtml);
            if (tm.find()) {
                title = tm.group(1) != null ? tm.group(1) : tm.group(2);
                title = Html.fromHtml(title).toString().trim();
            }

            String link = "";
            Pattern linkPattern = Pattern.compile("(?i)<a[^>]+href=\"(?:https?://[^/\"]+)?/([^\"#?]+)\"[^>]*class=\"[^\"]*film-poster-ahref[^\"]*\"");
            Matcher lm = linkPattern.matcher(itemHtml);
            if (lm.find()) {
                link = lm.group(1).trim();
            } else {
                Pattern anyLinkPattern = Pattern.compile("(?i)href=\"(?:https?://[^/\"]+)?/([^\"#/]+)\"");
                Matcher alm = anyLinkPattern.matcher(itemHtml);
                if (alm.find()) {
                    link = alm.group(1).trim();
                }
            }

            String img = "";
            Pattern imgPattern = Pattern.compile("(?i)<img[^>]+data-src=\"([^\"]+)\"|<img[^>]+src=\"([^\"]+)\"");
            Matcher im = imgPattern.matcher(itemHtml);
            if (im.find()) {
                img = im.group(1) != null ? im.group(1).trim() : im.group(2).trim();
            }

            String badge = "4K TM";
            Pattern badgePattern = Pattern.compile("(?i)<div class=\"tick tick-rate\">\\s*([^<]+)\\s*</div>");
            Matcher bm = badgePattern.matcher(itemHtml);
            if (bm.find()) {
                badge = Html.fromHtml(bm.group(1)).toString().trim();
            }
            Pattern dubPattern = Pattern.compile("(?i)<div class=\"tick-item tick-dub\">\\s*([^<]+)\\s*</div>");
            Matcher dm = dubPattern.matcher(itemHtml);
            if (dm.find()) {
                badge += " [" + Html.fromHtml(dm.group(1)).toString().trim() + "]";
            }

            if (!title.isEmpty() && !link.isEmpty()) {
                MovieItem item = new MovieItem();
                item.setName(title);
                item.setSlug(prefixSlug + link);
                item.setOriginName(displayName + " Hoạt Hình 3D");
                item.setPosterUrl(SourceUtils.normalizeUrl(img, baseUrl));
                item.setEpisodeCurrent(badge);
                item.setQuality("4K Thuyết Minh");
                item.setYear(2025);
                movies.add(item);
            }
        }
        return movies;
    }

    public void getMovieDetail(String fullSlug, final ApiClient.ApiCallback<MovieDetailResponse> callback) {
        getMovieDetail(fullSlug, true, callback);
    }

    public void getMovieDetail(String fullSlug, final boolean includeCrossServers,
                               final ApiClient.ApiCallback<MovieDetailResponse> callback) {
        String movieSlug = fullSlug != null ? fullSlug.trim() : "";
        if (movieSlug.startsWith(prefixSlug)) {
            movieSlug = movieSlug.substring(prefixSlug.length());
        } else if (movieSlug.startsWith(PREFIX_SLUG)) {
            movieSlug = movieSlug.substring(PREFIX_SLUG.length());
        } else if (movieSlug.startsWith(PREFIX_HH3DHAY)) {
            movieSlug = movieSlug.substring(PREFIX_HH3DHAY.length());
        } else if (movieSlug.startsWith(PREFIX_YANHH3D_YOU)) {
            movieSlug = movieSlug.substring(PREFIX_YANHH3D_YOU.length());
        }
        if (movieSlug.startsWith("http")) {
            movieSlug = movieSlug.replaceAll("(?i)^https?://[^/]+/?", "");
        }
        while (movieSlug.startsWith("/")) {
            movieSlug = movieSlug.substring(1);
        }

        final String finalMovieSlug = movieSlug;
        final String movieUrl = baseUrl + "/" + finalMovieSlug;

        Request request = new Request.Builder()
                .url(movieUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", baseUrl + "/")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, final IOException e) {
                postError(callback, "Không thể kết nối máy chủ " + displayName + " (" + e.getMessage() + ")");
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        postError(callback, "Máy chủ " + displayName + " lỗi HTTP " + response.code());
                        return;
                    }

                    String html = response.body().string();

                    String title = "";
                    Pattern titlePattern = Pattern.compile("(?i)<h2 class=\"[^\"]*film-name[^\"]*\"[^>]*>([^<]+)</h2>");
                    Matcher tm = titlePattern.matcher(html);
                    if (tm.find()) {
                        title = Html.fromHtml(tm.group(1)).toString().trim();
                    } else {
                        Pattern t2 = Pattern.compile("(?i)<title>([^|<]+)");
                        Matcher tm2 = t2.matcher(html);
                        if (tm2.find()) title = tm2.group(1).trim();
                    }

                    String content = "";
                    Pattern descPattern = Pattern.compile("(?i)<div class=\"film-description[^\"]*\">([\\s\\S]*?)</div>");
                    Matcher dm = descPattern.matcher(html);
                    if (dm.find()) {
                        content = Html.fromHtml(dm.group(1)).toString().trim();
                    }

                    String posterUrl = "";
                    Pattern posterPattern = Pattern.compile("(?i)<img[^>]+class=\"[^\"]*film-poster-img[^\"]*\"[^>]*data-src=\"([^\"]+)\"|<img[^>]+class=\"[^\"]*film-poster-img[^\"]*\"[^>]*src=\"([^\"]+)\"");
                    Matcher pm = posterPattern.matcher(html);
                    if (pm.find()) {
                        posterUrl = SourceUtils.normalizeUrl(
                                pm.group(1) != null ? pm.group(1) : pm.group(2), baseUrl);
                    }

                    String watchUrl = "";
                    Pattern watchPattern = Pattern.compile("(?i)<a[^>]+href=\"([^\"]+)\"[^>]*class=\"[^\"]*btn-play[^\"]*\"");
                    Matcher wm = watchPattern.matcher(html);
                    if (wm.find()) {
                        watchUrl = SourceUtils.rewriteHhtmUrlToBase(wm.group(1).trim(), baseUrl);
                    } else {
                        watchUrl = baseUrl + "/" + finalMovieSlug + "/tap-1";
                    }

                    fetchEpisodesFromWatchPage(watchUrl, title, content, posterUrl, finalMovieSlug, includeCrossServers, callback);
                } catch (Exception e) {
                    postError(callback, e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private void fetchEpisodesFromWatchPage(final String watchUrl, final String title,
                                            final String content, final String posterUrl,
                                            final String finalMovieSlug,
                                            final boolean includeCrossServers,
                                            final ApiClient.ApiCallback<MovieDetailResponse> callback) {
        Request request = new Request.Builder()
                .url(watchUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", baseUrl + "/" + finalMovieSlug)
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                postError(callback, "Không thể kết nối trang xem " + displayName + " (" + e.getMessage() + ")");
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        postError(callback, "Trang xem " + displayName + " lỗi HTTP " + response.code());
                        return;
                    }

                    String html = response.body().string();
                    List<EpisodeItem> tmEpisodes = new ArrayList<>();
                    List<EpisodeItem> vsEpisodes = new ArrayList<>();
                    List<EpisodeItem> tmTrailers = new ArrayList<>();
                    List<EpisodeItem> vsTrailers = new ArrayList<>();
                    int newCommentIdx = html.indexOf("id=\"new-comment\"");

                    Pattern epPattern = Pattern.compile("(?i)<a[^>]*class=\"[^\"]*ssl-item[^\"]*ep-item[^\"]*\"[^>]*href=\"([^\"]+)\"[^>]*title=\"([^\"]*)\"|<a[^>]*href=\"([^\"]+)\"[^>]*class=\"[^\"]*ssl-item[^\"]*ep-item[^\"]*\"[^>]*title=\"([^\"]*)\"");
                    Matcher em = epPattern.matcher(html);

                    while (em.find()) {
                        String rawHref = em.group(1) != null ? em.group(1) : em.group(3);
                        String rawTitle = em.group(2) != null ? em.group(2) : em.group(4);
                        String epHref = SourceUtils.rewriteHhtmUrlToBase(rawHref.trim(), baseUrl);
                        String epTitle = Html.fromHtml(rawTitle != null ? rawTitle : "").toString().trim();

                        EpisodeItem item = new EpisodeItem();
                        item.setName(formatEpisodeName(epTitle));
                        item.setSlug(epHref);
                        item.setFilename(displayName);

                        boolean isVs = epHref.contains("/sever2/") || (newCommentIdx >= 0 && em.start() > newCommentIdx);
                        boolean isTrailer = SourceUtils.isTrailerEpisodeLabel(epTitle);
                        if (isVs) {
                            if (isTrailer) vsTrailers.add(item);
                            else vsEpisodes.add(item);
                        } else {
                            if (isTrailer) tmTrailers.add(item);
                            else tmEpisodes.add(item);
                        }
                    }

                    if (tmEpisodes.isEmpty() && !tmTrailers.isEmpty()) {
                        tmEpisodes.addAll(tmTrailers);
                    }
                    if (vsEpisodes.isEmpty() && !vsTrailers.isEmpty()) {
                        vsEpisodes.addAll(vsTrailers);
                    }

                    if (!tmEpisodes.isEmpty()) {
                        Collections.reverse(tmEpisodes);
                        SourceUtils.sortEpisodesAscending(tmEpisodes);
                    }
                    if (!vsEpisodes.isEmpty()) {
                        Collections.reverse(vsEpisodes);
                        SourceUtils.sortEpisodesAscending(vsEpisodes);
                    }

                    MovieDetail detail = new MovieDetail();
                    detail.setName(title.isEmpty() ? finalMovieSlug : title);
                    detail.setSlug(prefixSlug + finalMovieSlug);
                    detail.setOriginName(displayName + " 4K");
                    detail.setContent(content.isEmpty() ? ("Phim hoạt hình 3D thuyết minh & vietsub từ " + displayName) : content);
                    detail.setPosterUrl(posterUrl);
                    detail.setThumbUrl(posterUrl);
                    detail.setYear(2025);
                    detail.setQuality("4K UHD");
                    detail.setEpisodeCurrent(tmEpisodes.isEmpty()
                            ? (vsEpisodes.isEmpty() ? "Hoàn Tất" : vsEpisodes.size() + " tập")
                            : tmEpisodes.size() + " tập");

                    List<Category> catList = new ArrayList<>();
                    catList.add(new Category("Hoạt Hình 3D", "hoat-hinh-3d"));
                    catList.add(new Category(displayName, prefixSlug.replace("_", "")));
                    detail.setCategory(catList);

                    List<Episode> servers = new ArrayList<>();
                    if (!tmEpisodes.isEmpty()) {
                        Episode srvTM = new Episode();
                        srvTM.setServerName("🎙️ " + displayName + " Thuyết Minh (4K)");
                        srvTM.setServerData(tmEpisodes);
                        servers.add(srvTM);
                    }
                    if (!vsEpisodes.isEmpty()) {
                        Episode srvVS = new Episode();
                        srvVS.setServerName("🌸 " + displayName + " Vietsub (4K)");
                        srvVS.setServerData(vsEpisodes);
                        servers.add(srvVS);
                    }

                    if (servers.isEmpty()) {
                        Episode fallbackSrv = new Episode();
                        fallbackSrv.setServerName("🎙️ " + displayName + " Thuyết Minh (4K)");
                        EpisodeItem fallbackEp = new EpisodeItem();
                        fallbackEp.setName("Tập 01 (Full 4K)");
                        fallbackEp.setSlug(watchUrl);
                        fallbackEp.setFilename(displayName);
                        fallbackSrv.getServerData().add(fallbackEp);
                        servers.add(fallbackSrv);
                    }

                    final MovieDetailResponse resultResponse = new MovieDetailResponse();
                    resultResponse.setMovie(detail);
                    resultResponse.setEpisodes(servers);
                    postSuccess(callback, resultResponse);
                } catch (Exception e) {
                    postError(callback, e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private static String formatEpisodeName(String epTitle) {
        return SourceUtils.formatEpisodeName(epTitle);
    }

    public void resolveStreamQualities(final String watchUrl, final ApiClient.ApiCallback<List<VideoQuality>> callback) {
        if (watchUrl == null || watchUrl.trim().isEmpty()) {
            postError(callback, "Đường dẫn xem rỗng");
            return;
        }

        String targetUrl = SourceUtils.rewriteHhtmUrlToBase(watchUrl.trim(), baseUrl);
        if (!targetUrl.startsWith("http")) {
            targetUrl = baseUrl + (targetUrl.startsWith("/") ? "" : "/") + targetUrl;
        }

        Request request = new Request.Builder()
                .url(targetUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", baseUrl + "/")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                postError(callback, "Lỗi lấy trang phát " + displayName + ": " + e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        postError(callback, "HTTP " + response.code());
                        return;
                    }

                    String html = response.body().string();
                    final List<VideoQuality> qualities = parseWatchQualitiesFromHtml(html, baseUrl);

                    if (qualities.isEmpty()) {
                        postError(callback, "Không tìm thấy luồng phát trên " + displayName);
                        return;
                    }

                    Collections.sort(qualities, new Comparator<VideoQuality>() {
                        @Override
                        public int compare(VideoQuality o1, VideoQuality o2) {
                            return getQualityRank(o2.getName(), o2.getCheckUrl()) - getQualityRank(o1.getName(), o1.getCheckUrl());
                        }
                    });

                    resolveFirstWorkingQuality(qualities, 0, callback);
                } catch (Exception e) {
                    postError(callback, "Lỗi phân tích chất lượng video " + displayName + ": " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    static List<VideoQuality> parseWatchQualitiesFromHtml(String html, String baseOrigin) {
        List<VideoQuality> qualities = new ArrayList<>();
        if (html == null || html.isEmpty()) {
            return qualities;
        }

        Map<String, String> buttonLabels = new LinkedHashMap<>();
        Map<String, String> inlineButtonUrls = new LinkedHashMap<>();
        Pattern svTagPattern = Pattern.compile("(?is)<a([^>]*id=[\"']sv_([A-Za-z0-9_]+)[\"'][^>]*)>(.*?)</a>");
        Matcher svm = svTagPattern.matcher(html);
        Pattern dataSrcPattern = Pattern.compile("(?i)data-src=[\"']([^\"']+)[\"']");
        while (svm.find()) {
            String attrs = svm.group(1);
            String linkKey = svm.group(2).trim().toUpperCase();
            String label = stripHtmlTags(svm.group(3)).trim();
            if (!label.isEmpty()) {
                buttonLabels.put(linkKey, label);
            } else {
                buttonLabels.put(linkKey, linkKey);
            }
            Matcher dsm = dataSrcPattern.matcher(attrs);
            if (dsm.find()) {
                String dataSrc = SourceUtils.normalizeUrl(dsm.group(1).trim(), baseOrigin);
                if (!dataSrc.isEmpty()) {
                    inlineButtonUrls.put(linkKey, dataSrc);
                }
            }
        }

        Map<String, String> checkLinks = new LinkedHashMap<>(inlineButtonUrls);
        Pattern linkPattern = Pattern.compile("(?i)var\\s+\\$checkLink(\\d+)\\s*=\\s*\"([^\"]+)\"");
        Matcher lm = linkPattern.matcher(html);
        while (lm.find()) {
            String key = "LINK" + lm.group(1).trim();
            String url = SourceUtils.normalizeUrl(lm.group(2).trim(), baseOrigin);
            if (!url.isEmpty() && !checkLinks.containsKey(key)) {
                checkLinks.put(key, url);
            }
        }

        Pattern casePattern = Pattern.compile("(?is)case\\s+['\"](LINK\\d+)['\"]\\s*:[^;{}]*?src=[\"']([^\"']+)[\"']");
        Matcher cm = casePattern.matcher(html);
        while (cm.find()) {
            String key = cm.group(1).trim().toUpperCase();
            String url = SourceUtils.normalizeUrl(cm.group(2).trim(), baseOrigin);
            if (!url.isEmpty() && !checkLinks.containsKey(key)) {
                checkLinks.put(key, url);
            }
        }

        for (Map.Entry<String, String> entry : buttonLabels.entrySet()) {
            String streamUrl = checkLinks.get(entry.getKey());
            if (streamUrl != null && !streamUrl.isEmpty()) {
                qualities.add(new VideoQuality(entry.getValue(), "", streamUrl, false));
            }
        }

        for (Map.Entry<String, String> entry : checkLinks.entrySet()) {
            String streamUrl = entry.getValue();
            boolean alreadyAdded = false;
            for (VideoQuality q : qualities) {
                if (streamUrl.equals(q.getCheckUrl())) {
                    alreadyAdded = true;
                    break;
                }
            }
            if (!alreadyAdded) {
                qualities.add(new VideoQuality(entry.getKey(), "", streamUrl, false));
            }
        }

        if (qualities.isEmpty()) {
            Pattern iframePattern = Pattern.compile("(?i)src=\"(https?://[^\"]*stream[^\"]*\\.m3u8[^\"]*)\"");
            Matcher im = iframePattern.matcher(html);
            while (im.find()) {
                qualities.add(new VideoQuality("1080", "", im.group(1).trim(), false));
            }
        }
        return qualities;
    }

    private static String stripHtmlTags(String input) {
        if (input == null) return "";
        return input.replaceAll("<[^>]+>", " ").replace("&nbsp;", " ").replaceAll("\\s+", " ").trim();
    }

    private void resolveFirstWorkingQuality(final List<VideoQuality> qualities, final int index,
                                            final ApiClient.ApiCallback<List<VideoQuality>> callback) {
        if (index >= qualities.size()) {
            postError(callback, "Không tìm thấy luồng phát tương thích trên " + displayName);
            return;
        }

        final VideoQuality current = qualities.get(index);
        fetchAndDecodePlainM3U8(current.getCheckUrl(), new ApiClient.ApiCallback<String>() {
            @Override
            public void onSuccess(String directStreamUrl) {
                if (!SourceUtils.isDirectPlayableStream(directStreamUrl)) {
                    resolveFirstWorkingQuality(qualities, index + 1, callback);
                    return;
                }
                current.setUrl(directStreamUrl);
                current.setResolved(true);
                if (index > 0) {
                    qualities.remove(index);
                    qualities.add(0, current);
                }
                postSuccess(callback, qualities);
            }

            @Override
            public void onError(String errorMessage) {
                resolveFirstWorkingQuality(qualities, index + 1, callback);
            }
        });
    }

    static boolean isUnsupportedEmbedHost(String url) {
        if (url == null || url.isEmpty()) return false;
        String lower = url.toLowerCase();
        return lower.contains("dailymotion")
                || lower.contains("abysscdn")
                || lower.contains("abyssplayer")
                || lower.contains("hydrax")
                || lower.contains("youtube")
                || lower.contains("drive.google");
    }

    static int getQualityRank(String name, String url) {
        if (name == null) return 0;
        String lowerUrl = url != null ? url.toLowerCase() : "";

        if (isUnsupportedEmbedHost(lowerUrl)) {
            return -100;
        }
        // play-fb trả về MP4 720p trực tiếp từ fbcdn.net: xếp dưới 1080/1080-/1080+ HLS nhưng trên 4K/2K
        // để KitKat TV Box tự động rơi về 720p MP4 mượt khi bộ giải mã phần cứng không chạy nổi 2534x1080/4K L5.0
        if (lowerUrl.contains("play-fb")) {
            return 260;
        }

        int base = 0;
        if (lowerUrl.contains(".m3u8") || lowerUrl.contains("streamrpt")) {
            base = 200;
        }

        String n = name.toUpperCase().trim();
        if (n.equals("1080")) return base + 102;
        if (n.equals("1080-")) return base + 98;
        if (n.contains("1080") && !n.contains("+")) return base + 100;
        if (n.contains("1080+")) return base + 90;
        if (n.contains("HD") || n.contains("720")) return base + 70;
        if (n.contains("2K")) return base + 55;
        if (n.equals("4K")) return base + 50;
        if (n.contains("4K")) return base + 48;
        if (n.contains("480")) return base + 40;
        if (n.contains("360")) return base + 30;
        if (n.contains("TRAILER")) return base - 10;
        return base + 10;
    }

    public void resolveStreamUrl(final String watchUrl, final ApiClient.ApiCallback<String> callback) {
        resolveStreamQualities(watchUrl, new ApiClient.ApiCallback<List<VideoQuality>>() {
            @Override
            public void onSuccess(List<VideoQuality> qualities) {
                if (qualities != null && !qualities.isEmpty()) {
                    for (VideoQuality q : qualities) {
                        if (q.isResolved() && !q.getUrl().isEmpty()) {
                            postSuccess(callback, q.getUrl());
                            return;
                        }
                    }
                    fetchAndDecodePlainM3U8(qualities.get(0).getCheckUrl(), callback);
                } else {
                    postError(callback, "Không tìm thấy đường dẫn video");
                }
            }

            @Override
            public void onError(String errorMessage) {
                postError(callback, errorMessage);
            }
        });
    }

    public void fetchAndDecodePlainM3U8(final String streamPageUrl, final ApiClient.ApiCallback<String> callback) {
        if (streamPageUrl == null || streamPageUrl.trim().isEmpty()) {
            postError(callback, "Đường dẫn luồng rỗng");
            return;
        }

        final String trimmedUrl = SourceUtils.rewriteHhtmUrlToBase(streamPageUrl.trim(), baseUrl);
        String lower = trimmedUrl.toLowerCase();

        // Nếu nhận URL trang xem (từ checkUrl của nguồn hoặc link nội bộ), phân giải qua resolveStreamUrl
        if (isManagedWatchUrl(lower) && !lower.endsWith(".mp4") && !lower.contains(".mp4?")
                && !lower.contains(".m3u8") && !lower.contains("stream-plain")) {
            resolveStreamUrl(trimmedUrl, callback);
            return;
        }

        if (isUnsupportedEmbedHost(lower)) {
            postError(callback, "Bỏ qua nguồn nhúng không hỗ trợ ExoPlayer");
            return;
        }

        // Tránh tải toàn bộ file video MP4 nhị phân hoặc playlist M3U8 trực tiếp vào bộ nhớ;
        // còn các trang HTML wrapper streamrpt2 (/o1/, /o2/, /embed/, /play-fb/) cần tải để bóc luồng thật
        if (SourceUtils.isDirectPlayableStream(trimmedUrl)) {
            postSuccess(callback, trimmedUrl);
            return;
        }

        Request request = new Request.Builder()
                .url(trimmedUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", baseUrl + "/")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                postError(callback, "Lỗi kết nối trang luồng: " + e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful()) {
                        postError(callback, "HTTP " + response.code());
                        return;
                    }

                    String contentType = response.header("Content-Type", "");
                    String lowerCt = contentType != null ? contentType.toLowerCase() : "";
                    if (lowerCt.contains("mpegurl") || lowerCt.startsWith("video/") || lowerCt.contains("octet-stream")) {
                        postSuccess(callback, trimmedUrl);
                        return;
                    }

                    ResponseBody body = response.body();
                    if (body == null) {
                        postError(callback, "Nội dung trang luồng rỗng");
                        return;
                    }

                    String html = body.string();
                    String extracted = extractDirectStreamFromStreamPageHtml(html, trimmedUrl, baseUrl);
                    if (extracted != null && !extracted.isEmpty()) {
                        postSuccess(callback, extracted);
                        return;
                    }

                    postError(callback, "Không thể giải mã luồng video trực tiếp");
                } catch (Exception e) {
                    postError(callback, "Lỗi phân tích luồng: " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    static String extractDirectStreamFromStreamPageHtml(String html, String streamPageUrl, String fallbackOrigin) {
        if (html == null || html.isEmpty()) {
            return null;
        }
        if (html.trim().startsWith("#EXTM3U")) {
            return streamPageUrl;
        }

        String streamOrigin = extractOrigin(streamPageUrl, fallbackOrigin);
        String storageParam = extractQueryParam(streamPageUrl, "storage");
        if (storageParam == null || storageParam.isEmpty()) {
            storageParam = "drive";
        }

        // 1. Giải mã data-obf="eyJ..." -> pU (stream-plain)
        Pattern obfPattern = Pattern.compile("(?i)data-obf=[\"']([^\"']+)[\"']");
        Matcher om = obfPattern.matcher(html);
        if (om.find()) {
            try {
                String base64Str = om.group(1).trim();
                byte[] decodedBytes = Base64.decode(base64Str, Base64.DEFAULT);
                String jsonStr = new String(decodedBytes, "UTF-8");
                JSONObject json = new JSONObject(jsonStr);

                String plainUrl = json.optString("pU");
                if (plainUrl.isEmpty()) {
                    plainUrl = json.optString("sU");
                }
                if (!plainUrl.isEmpty()) {
                    plainUrl = SourceUtils.normalizeUrl(plainUrl.replace("\\/", "/"), streamOrigin);
                    if (!plainUrl.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(plainUrl)) {
                        return plainUrl;
                    }
                }
            } catch (Exception ignored) {
            }
        }

        // 2. Thuộc tính data-stream="..." (streamrpt2.site trả về playlist #EXTM3U tại URL này)
        Pattern streamAttrPattern = Pattern.compile("(?i)data-stream=[\"']([^\"']+)[\"']");
        Matcher sam = streamAttrPattern.matcher(html);
        if (sam.find()) {
            String rawStreamUrl = sam.group(1).trim().replace("\\/", "/").replace("&amp;", "&");
            String dataStreamUrl = SourceUtils.normalizeUrl(rawStreamUrl, streamOrigin);
            if (!dataStreamUrl.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(dataStreamUrl)) {
                return dataStreamUrl;
            }
        }

        // 3. Link M3U8 trực tiếp trong script/HTML (ưu tiên đường dẫn phát thẳng như /stream/m3u8/... hoặc /file/.../master.m3u8)
        Pattern m3u8Pattern = Pattern.compile("(?i)[`\"']((?:https?://|/)[^`\"'\\s<>]+\\.m3u8(?:\\?[^`\"'\\s<>]*)?)[`\"']");
        Matcher mm = m3u8Pattern.matcher(html);
        String fallbackM3u8 = null;
        while (mm.find()) {
            String candidate = mm.group(1)
                    .replace("\\/", "/")
                    .replace("&amp;", "&")
                    .replace("${storage}", storageParam);
            candidate = SourceUtils.normalizeUrl(candidate, streamOrigin);
            if (candidate.isEmpty() || candidate.equalsIgnoreCase(streamPageUrl)
                    || SourceUtils.isBrokenPlaceholderUrl(candidate)) {
                continue;
            }
            if (SourceUtils.isDirectPlayableStream(candidate)) {
                return candidate;
            }
            if (fallbackM3u8 == null) {
                fallbackM3u8 = candidate;
            }
        }
        if (fallbackM3u8 != null) {
            return fallbackM3u8;
        }

        // 4. Link MP4 trực tiếp (VD: play-fb-v2/v4/v6/v7/v8 -> fbcdn.net MP4)
        Pattern mp4Pattern = Pattern.compile("(?i)[`\"'](https?://[^`\"'\\s<>]+\\.mp4(?:\\?[^`\"'\\s<>]*)?)[`\"']");
        Matcher mp4m = mp4Pattern.matcher(html);
        while (mp4m.find()) {
            String candidate = SourceUtils.normalizeUrl(
                    mp4m.group(1).replace("\\/", "/").replace("&amp;", "&"), streamOrigin);
            if (!candidate.isEmpty()
                    && !candidate.equalsIgnoreCase(streamPageUrl)
                    && !SourceUtils.isBrokenPlaceholderUrl(candidate)
                    && SourceUtils.isDirectPlayableStream(candidate)) {
                return candidate;
            }
        }

        return null;
    }

    private static String extractOrigin(String url, String fallbackOrigin) {
        if (url != null) {
            Matcher m = Pattern.compile("(?i)^(https?://[^/?#]+)").matcher(url.trim());
            if (m.find()) {
                return m.group(1);
            }
        }
        return fallbackOrigin != null ? fallbackOrigin : "";
    }

    private static String extractQueryParam(String url, String key) {
        if (url == null || key == null) return "";
        Matcher m = Pattern.compile("(?i)[?&]" + Pattern.quote(key) + "=([^&#]+)").matcher(url);
        return m.find() ? m.group(1).trim() : "";
    }

    private <T> void postSuccess(final ApiClient.ApiCallback<T> callback, final T data) {
        if (callback == null) return;
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onSuccess(data);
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
