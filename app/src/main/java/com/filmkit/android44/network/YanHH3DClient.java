package com.filmkit.android44.network;

import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.util.Log;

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
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class YanHH3DClient {
    private static final String TAG = "YanHH3DClient";
    public static final String BASE_URL = "https://yanhh3d.ee";
    public static final String PREFIX_SLUG = "yanhh3d_";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private static YanHH3DClient instance;
    private final OkHttpClient okHttpClient;
    private final Handler mainHandler;

    private YanHH3DClient() {
        this.okHttpClient = ApiClient.getInstance().getOkHttpClient();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public static synchronized YanHH3DClient getInstance() {
        if (instance == null) {
            instance = new YanHH3DClient();
        }
        return instance;
    }

    public void getHomepageMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchAndParseMovies(BASE_URL + "/", true, callback);
    }

    public void getCategoryMovies(String categorySlug, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        String url = BASE_URL + "/" + categorySlug;
        fetchAndParseMovies(url, true, callback);
    }

    public void searchMovies(String query, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        if (query == null || query.trim().isEmpty()) {
            postSuccess(callback, new ArrayList<MovieItem>());
            return;
        }
        try {
            String encoded = URLEncoder.encode(query.trim(), "UTF-8");
            String url = BASE_URL + "/?s=" + encoded;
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
                .header("Referer", BASE_URL + "/")
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "vi,en-US;q=0.9,en;q=0.8")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, final IOException e) {
                Log.w(TAG, "Lỗi kết nối YanHH3D: " + e.getMessage());
                postError(callback, "Không thể kết nối máy chủ YanHH3D (" + e.getMessage() + ")");
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        postError(callback, "Máy chủ YanHH3D phản hồi lỗi HTTP " + response.code());
                        return;
                    }

                    String html = response.body().string();
                    List<MovieItem> list = parseMoviesFromHtml(html);
                    postSuccess(callback, list);
                } catch (Exception e) {
                    postError(callback, "Lỗi đọc dữ liệu YanHH3D: " + e.getMessage());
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
            Pattern titlePattern = Pattern.compile("(?i)(?:<h4>|<h3[^>]*><a[^>]*>|title=\")([^\"<]+)(?:</h4>|</a>|\")");
            Matcher tm = titlePattern.matcher(itemHtml);
            if (tm.find()) {
                title = Html.fromHtml(tm.group(1)).toString().trim();
            }

            String link = "";
            Pattern linkPattern = Pattern.compile("(?i)href=\"([^\"]+)\"");
            Matcher lm = linkPattern.matcher(itemHtml);
            if (lm.find()) {
                link = lm.group(1).trim();
            }

            String img = "";
            Pattern imgPattern = Pattern.compile("(?i)<img[^>]+data-src=\"([^\"]+)\"|<img[^>]+src=\"([^\"]+)\"");
            Matcher im = imgPattern.matcher(itemHtml);
            if (im.find()) {
                img = im.group(1) != null ? im.group(1).trim() : im.group(2).trim();
            }

            String badge = "4K";
            Pattern badgePattern = Pattern.compile("(?i)<div class=\"tick tick-rate\">\\s*([^<]+)\\s*</div>");
            Matcher bm = badgePattern.matcher(itemHtml);
            if (bm.find()) {
                badge = Html.fromHtml(bm.group(1)).toString().trim();
            }

            boolean hasTmBadge = false;
            Pattern subBadgePattern = Pattern.compile("(?i)<div class=\"tick-item tick-sub\">\\s*([^<]+)\\s*</div>");
            Matcher sbm = subBadgePattern.matcher(itemHtml);
            if (sbm.find()) {
                String subText = Html.fromHtml(sbm.group(1)).toString().trim().toUpperCase();
                if (subText.contains("TM")) {
                    hasTmBadge = true;
                    if (!badge.toUpperCase().contains("TM")) {
                        badge = badge + " [TM]";
                    }
                }
            }

            if (!title.isEmpty() && !link.isEmpty()) {
                MovieItem item = new MovieItem();
                item.setName(title);
                item.setSlug(PREFIX_SLUG + link);
                item.setOriginName(hasTmBadge ? "YanHH3D (Vietsub + Thuyết Minh)" : "YanHH3D Hoạt Hình 3D");
                item.setPosterUrl(SourceUtils.normalizeUrl(img, BASE_URL));
                item.setEpisodeCurrent(badge);
                item.setQuality("1080p 4K");
                item.setLang(hasTmBadge ? "Vietsub + Thuyết Minh" : "Vietsub");
                item.setYear(2025);
                movies.add(item);
            }
        }
        return movies;
    }

    public void getMovieDetail(String fullSlug, final ApiClient.ApiCallback<MovieDetailResponse> callback) {
        String targetUrl = fullSlug != null ? fullSlug.trim() : "";
        if (targetUrl.startsWith(PREFIX_SLUG)) {
            targetUrl = targetUrl.substring(PREFIX_SLUG.length());
        }
        if (!targetUrl.startsWith("http")) {
            targetUrl = BASE_URL + (targetUrl.startsWith("/") ? "" : "/") + targetUrl;
        }

        final String finalTargetUrl = targetUrl;
        Request request = new Request.Builder()
                .url(finalTargetUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", BASE_URL + "/")
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "vi,en-US;q=0.9,en;q=0.8")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, final IOException e) {
                postError(callback, "Không thể kết nối máy chủ YanHH3D (" + e.getMessage() + ")");
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        postError(callback, "Máy chủ YanHH3D lỗi HTTP " + response.code());
                        return;
                    }

                    final String html = response.body().string();

                    String title = "";
                    Pattern titlePattern = Pattern.compile("(?i)<h1[^>]*class=\"[^\"]*film-name[^\"]*\"[^>]*>([\\s\\S]*?)</h1>");
                    Matcher tm = titlePattern.matcher(html);
                    if (tm.find()) {
                        title = Html.fromHtml(tm.group(1)).toString().trim();
                    }

                    String originTitle = "YanHH3D 3D Animation";
                    Pattern otPattern = Pattern.compile("(?i)<h2[^>]*class=\"[^\"]*film-name-real[^\"]*\"[^>]*>([\\s\\S]*?)</h2>");
                    Matcher otm = otPattern.matcher(html);
                    if (otm.find()) {
                        originTitle = Html.fromHtml(otm.group(1)).toString().trim();
                    }

                    String posterUrl = "";
                    Pattern posterPattern = Pattern.compile("(?i)<div class=\"film-poster\">\\s*<img[^>]+src=\"([^\"]+)\"");
                    Matcher pm = posterPattern.matcher(html);
                    if (pm.find()) {
                        posterUrl = pm.group(1).trim();
                    }

                    String content = "";
                    Pattern descPattern = Pattern.compile("(?i)<div class=\"film-description[^\"]*\">([\\s\\S]*?)</div>");
                    Matcher dm = descPattern.matcher(html);
                    if (dm.find()) {
                        content = Html.fromHtml(dm.group(1)).toString().trim();
                    }

                    final List<EpisodeItem> episodes = new ArrayList<>();
                    Pattern epPattern = Pattern.compile("(?i)<a[^>]+class=\"[^\"]*(?:ssl-item|ep-item)[^\"]*\"[^>]*>([\\s\\S]*?)</a>");
                    Matcher em = epPattern.matcher(html);

                    String detectedPostId = "0";
                    while (em.find()) {
                        String fullTag = em.group(0);
                        String innerText = em.group(1);

                        String postId = "";
                        Matcher pim = Pattern.compile("(?i)data-post-id=\"([^\"]+)\"").matcher(fullTag);
                        if (pim.find()) postId = pim.group(1).trim();

                        String epKey = "";
                        Matcher ekm = Pattern.compile("(?i)data-ep=\"([^\"]+)\"").matcher(fullTag);
                        if (ekm.find()) epKey = ekm.group(1).trim();

                        String dataSv = "";
                        Matcher svm = Pattern.compile("(?i)data-sv=\"([^\"]+)\"").matcher(fullTag);
                        if (svm.find()) dataSv = svm.group(1).trim();

                        String href = "";
                        Matcher hfm = Pattern.compile("(?i)href=\"([^\"]+)\"").matcher(fullTag);
                        if (hfm.find()) href = hfm.group(1).trim();

                        String epTitle = "";
                        Matcher epTitleMatcher = Pattern.compile("(?i)title=\"([^\"]+)\"").matcher(fullTag);
                        if (epTitleMatcher.find()) epTitle = Html.fromHtml(epTitleMatcher.group(1)).toString().trim();
                        if (epTitle.isEmpty()) {
                            epTitle = Html.fromHtml(innerText).toString().trim();
                        }

                        if (!postId.isEmpty()) detectedPostId = postId;
                        if (epKey.isEmpty() && !href.isEmpty()) {
                            epKey = extractSlugFromUrl(href);
                        }

                        if (!epTitle.isEmpty()) {
                            EpisodeItem ep = new EpisodeItem();
                            ep.setName(epTitle);
                            ep.setSlug(!href.isEmpty() ? normalizeWatchUrl(href) : epKey);
                            String effectivePostId = postId.isEmpty() ? detectedPostId : postId;
                            ep.setFilename(effectivePostId + ":" + epKey + (!dataSv.isEmpty() ? ":" + dataSv : ""));
                            ep.setLinkM3u8("");
                            episodes.add(ep);
                        }
                    }

                    if ("0".equals(detectedPostId)) {
                        Pattern bodyPostPattern = Pattern.compile("(?i)(?:postid-|data-post-id=\"|wc_post_id\"\\s*:\\s*\")(\\d+)");
                        Matcher bpm = bodyPostPattern.matcher(html);
                        if (bpm.find()) {
                            detectedPostId = bpm.group(1);
                        }
                    }

                    if (!episodes.isEmpty()) {
                        Collections.reverse(episodes);
                    } else {
                        Pattern playBtn = Pattern.compile("(?i)<a[^>]+href=[\"']([^\"']+)[\"'][^>]*class=[\"'][^\"']*btn-play[^\"']*[\"']|<a[^>]+class=[\"'][^\"']*btn-play[^\"']*[\"'][^>]*href=[\"']([^\"']+)[\"']");
                        Matcher pbm = playBtn.matcher(html);
                        if (pbm.find()) {
                            String watchHref = pbm.group(1) != null ? pbm.group(1) : pbm.group(2);
                            String normWatch = normalizeWatchUrl(watchHref);
                            if (!normWatch.isEmpty()) {
                                EpisodeItem singleEp = new EpisodeItem();
                                singleEp.setName("Tập 01 (Full)");
                                singleEp.setSlug(normWatch);
                                String key = extractSlugFromUrl(normWatch);
                                singleEp.setFilename(detectedPostId + ":" + (key.isEmpty() ? "tap-1" : key) + ":1");
                                episodes.add(singleEp);
                            }
                        }
                    }

                    final MovieDetail detail = new MovieDetail();
                    detail.setName(title.isEmpty() ? "Hoạt Hình 3D" : title);
                    detail.setSlug(PREFIX_SLUG + finalTargetUrl);
                    detail.setOriginName(originTitle);
                    detail.setContent(content);
                    String normalizedPoster = SourceUtils.normalizeUrl(posterUrl, BASE_URL);
                    detail.setPosterUrl(normalizedPoster);
                    detail.setThumbUrl(normalizedPoster);
                    detail.setYear(2025);

                    List<Category> catList = new ArrayList<>();
                    catList.add(new Category("Hoạt Hình 3D", "hoat-hinh-3d"));
                    catList.add(new Category("Tu Tiên", "tu-tien"));
                    catList.add(new Category("Kiếm Hiệp", "kiem-hiep"));
                    detail.setCategory(catList);

                    final String fallbackPostId = detectedPostId;
                    probeWatchPageHasTm(finalTargetUrl, html, episodes, new ApiClient.ApiCallback<Boolean>() {
                        @Override
                        public void onSuccess(Boolean hasThuyetMinh) {
                            deliverPureYanDetail(detail, episodes, fallbackPostId, finalTargetUrl,
                                    Boolean.TRUE.equals(hasThuyetMinh), callback);
                        }

                        @Override
                        public void onError(String errorMessage) {
                            deliverPureYanDetail(detail, episodes, fallbackPostId, finalTargetUrl,
                                    SourceUtils.hasYanThuyetMinhIndicator(html), callback);
                        }
                    });
                } catch (Exception e) {
                    postError(callback, "Lỗi đọc chi tiết YanHH3D (" + e.getMessage() + ")");
                } finally {
                    response.close();
                }
            }
        });
    }

    private void deliverPureYanDetail(MovieDetail detail, List<EpisodeItem> episodes,
                                      String detectedPostId, String finalTargetUrl,
                                      boolean hasThuyetMinh,
                                      ApiClient.ApiCallback<MovieDetailResponse> callback) {
        detail.setEpisodeCurrent(episodes.isEmpty()
                ? "Đang cập nhật"
                : episodes.size() + (hasThuyetMinh ? " tập (VS + TM) [4K]" : " tập [4K]"));

        List<Episode> yanServers = new ArrayList<>();
        if (hasThuyetMinh && !episodes.isEmpty()) {
            Episode yanTmServer = new Episode();
            yanTmServer.setServerName("🎙️ YanHH3D Thuyết Minh");
            for (EpisodeItem ep : episodes) {
                EpisodeItem tmEp = new EpisodeItem();
                tmEp.setName(ep.getName());
                String epSlug = ep.getSlug() != null ? ep.getSlug() : "";
                tmEp.setSlug(epSlug.contains("#") ? epSlug : epSlug + "#tm");
                tmEp.setFilename((ep.getFilename() != null ? ep.getFilename() : "") + ":tm");
                tmEp.setLinkM3u8(ep.getLinkM3u8());
                yanTmServer.getServerData().add(tmEp);
            }
            yanServers.add(yanTmServer);
        }

        Episode vsServer = new Episode();
        vsServer.setServerName("🐉 YanHH3D Vietsub");
        if (episodes.isEmpty()) {
            EpisodeItem fallbackEp = new EpisodeItem();
            fallbackEp.setName("Tập 01 (Full)");
            fallbackEp.setSlug(finalTargetUrl);
            fallbackEp.setFilename(detectedPostId + ":tap-1");
            vsServer.getServerData().add(fallbackEp);
        } else {
            vsServer.getServerData().addAll(episodes);
        }
        yanServers.add(vsServer);

        MovieDetailResponse resultResponse = new MovieDetailResponse();
        resultResponse.setMovie(detail);
        resultResponse.setEpisodes(yanServers);
        postSuccess(callback, resultResponse);
    }

    private void probeWatchPageHasTm(final String detailUrl, final String detailHtml,
                                     final List<EpisodeItem> episodes,
                                     final ApiClient.ApiCallback<Boolean> callback) {
        if (episodes == null || episodes.isEmpty()) {
            callback.onSuccess(false);
            return;
        }
        final String firstWatchUrl = normalizeWatchUrl(episodes.get(0).getSlug());
        final String latestWatchUrl = episodes.size() > 1
                ? normalizeWatchUrl(episodes.get(episodes.size() - 1).getSlug())
                : "";
        if (!firstWatchUrl.startsWith("http")) {
            callback.onSuccess(SourceUtils.hasYanThuyetMinhIndicator(detailHtml));
            return;
        }

        fetchWatchHtml(firstWatchUrl, detailUrl, new ApiClient.ApiCallback<String>() {
            @Override
            public void onSuccess(String watchHtml) {
                List<SourceUtils.YanServerOption> buttons = SourceUtils.parseYanListSvButtons(watchHtml);
                if (!buttons.isEmpty()) {
                    if (SourceUtils.hasYanListSvThuyetMinh(watchHtml)) {
                        callback.onSuccess(true);
                        return;
                    }
                    // Chỉ kiểm tra thêm tập mới nhất nếu trang chi tiết có dấu hiệu Thuyết Minh
                    if (SourceUtils.hasYanThuyetMinhIndicator(detailHtml)
                            && !latestWatchUrl.isEmpty() && !latestWatchUrl.equals(firstWatchUrl)) {
                        fetchWatchHtml(latestWatchUrl, detailUrl, new ApiClient.ApiCallback<String>() {
                            @Override
                            public void onSuccess(String latestHtml) {
                                callback.onSuccess(SourceUtils.hasYanListSvThuyetMinh(latestHtml));
                            }

                            @Override
                            public void onError(String err) {
                                callback.onSuccess(false);
                            }
                        });
                        return;
                    }
                    callback.onSuccess(false);
                    return;
                }
                callback.onSuccess(SourceUtils.hasYanThuyetMinhIndicator(detailHtml));
            }

            @Override
            public void onError(String err) {
                if (!latestWatchUrl.isEmpty() && !latestWatchUrl.equals(firstWatchUrl)) {
                    fetchWatchHtml(latestWatchUrl, detailUrl, new ApiClient.ApiCallback<String>() {
                        @Override
                        public void onSuccess(String latestHtml) {
                            List<SourceUtils.YanServerOption> buttons = SourceUtils.parseYanListSvButtons(latestHtml);
                            callback.onSuccess(!buttons.isEmpty()
                                    ? SourceUtils.hasYanListSvThuyetMinh(latestHtml)
                                    : SourceUtils.hasYanThuyetMinhIndicator(detailHtml));
                        }

                        @Override
                        public void onError(String err2) {
                            callback.onSuccess(SourceUtils.hasYanThuyetMinhIndicator(detailHtml));
                        }
                    });
                    return;
                }
                callback.onSuccess(SourceUtils.hasYanThuyetMinhIndicator(detailHtml));
            }
        });
    }

    private void fetchWatchHtml(String watchUrl, String referer, final ApiClient.ApiCallback<String> callback) {
        Request request = new Request.Builder()
                .url(watchUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", (referer != null && !referer.isEmpty()) ? referer : (BASE_URL + "/"))
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "vi,en-US;q=0.9,en;q=0.8")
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
                        callback.onError("HTTP " + response.code());
                        return;
                    }
                    callback.onSuccess(response.body().string());
                } catch (Exception e) {
                    callback.onError(e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private static String normalizeWatchUrl(String raw) {
        if (raw == null) return "";
        String clean = SourceUtils.stripUrlFragment(raw).trim();
        if (clean.isEmpty()) return "";
        if (clean.startsWith(PREFIX_SLUG)) {
            clean = clean.substring(PREFIX_SLUG.length());
        }
        if (clean.startsWith("http://") || clean.startsWith("https://")) {
            return clean;
        }
        return BASE_URL + (clean.startsWith("/") ? "" : "/") + clean;
    }

    public static String extractSlugFromUrl(String url) {
        if (url == null || url.isEmpty()) return "";
        String clean = SourceUtils.stripUrlFragment(url).trim();
        int q = clean.indexOf('?');
        if (q >= 0) {
            clean = clean.substring(0, q);
        }
        if (clean.endsWith("/")) clean = clean.substring(0, clean.length() - 1);
        int slash = clean.lastIndexOf('/');
        if (slash >= 0 && slash < clean.length() - 1) {
            clean = clean.substring(slash + 1);
        }
        if (clean.endsWith(".html")) {
            clean = clean.substring(0, clean.length() - 5);
        }
        return clean;
    }

    public static String stripAccents(String s) {
        return SourceUtils.stripAccents(s);
    }

    public static String cleanAnimationTitle(String title) {
        return SourceUtils.cleanAnimationTitle(title);
    }

    public void resolveStreamUrl(int postId, String episodeKey, String serverType,
                                 final ApiClient.ApiCallback<String> callback) {
        resolveStreamUrl(postId, episodeKey, serverType, "1", BASE_URL + "/", callback);
    }

    public void resolveStreamUrl(int postId, String episodeKey, String serverType, String sv,
                                 String refererWatchUrl, final ApiClient.ApiCallback<String> callback) {
        String type = (serverType != null && !serverType.isEmpty()) ? serverType : "tiktik";
        String cleanSv = (sv != null && !sv.trim().isEmpty()) ? sv.trim() : "1";
        String cleanKey = SourceUtils.stripUrlFragment(episodeKey);
        if (cleanKey.contains("/") || cleanKey.endsWith(".html")) {
            cleanKey = extractSlugFromUrl(cleanKey);
        }
        if (cleanKey.isEmpty()) {
            cleanKey = "tap-1";
        }
        String url = BASE_URL + "/player/player.php?action=dox_ajax_player&post_id=" + postId
                + "&chapter_st=" + cleanKey + "&type=" + type + "&sv=" + cleanSv;
        String referer = (refererWatchUrl != null && !refererWatchUrl.isEmpty()) ? refererWatchUrl : (BASE_URL + "/");

        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", referer)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "*/*")
                .header("Accept-Language", "vi,en-US;q=0.9,en;q=0.8")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, final IOException e) {
                postError(callback, e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        postError(callback, "Lỗi máy chủ phát: " + response.code());
                        return;
                    }

                    String html = response.body().string();
                    Pattern p = Pattern.compile("(?i)src=[\"']([^\"']+)[\"']");
                    Matcher m = p.matcher(html);
                    String streamUrl = m.find() ? SourceUtils.normalizeUrl(m.group(1).trim(), BASE_URL) : "";

                    if (!streamUrl.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(streamUrl)) {
                        postSuccess(callback, streamUrl);
                    } else {
                        postError(callback, "Không tìm thấy luồng phát cho tập này");
                    }
                } catch (Exception e) {
                    postError(callback, "Lỗi giải mã nguồn phát: " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    public void resolveStreamQualities(final String movieTitle, final int postId, final String episodeSlug,
                                       final String episodeName, final String watchUrl,
                                       final ApiClient.ApiCallback<List<VideoQuality>> callback) {
        final boolean preferThuyetMinh = containsTmMarker(watchUrl) || containsTmMarker(episodeSlug);
        final String cleanEpisodeSlug = SourceUtils.stripUrlFragment(episodeSlug);
        int ep = SourceUtils.extractEpisodeNumber(episodeName, cleanEpisodeSlug);
        if (ep <= 0) ep = 1;

        String rawKey = extractSlugFromUrl(cleanEpisodeSlug);
        final String fallbackEpKey = !rawKey.isEmpty() ? rawKey : ("tap-" + ep);
        String rawWatch = (watchUrl != null && !watchUrl.trim().isEmpty()) ? watchUrl : episodeSlug;
        final String normalizedWatchUrl = normalizeWatchUrl(rawWatch);

        if (normalizedWatchUrl.startsWith("http")) {
            fetchWatchHtml(normalizedWatchUrl, BASE_URL + "/", new ApiClient.ApiCallback<String>() {
                @Override
                public void onSuccess(String watchHtml) {
                    resolveQualitiesFromWatchHtml(watchHtml, normalizedWatchUrl, postId, fallbackEpKey,
                            preferThuyetMinh, callback);
                }

                @Override
                public void onError(String errorMessage) {
                    if (postId > 0) {
                        resolveServerOptions(postId, fallbackEpKey, "1", BASE_URL + "/",
                                buildDefaultOptions(preferThuyetMinh), preferThuyetMinh, callback);
                    } else {
                        postError(callback, "Không thể tải trang xem YanHH3D: " + errorMessage);
                    }
                }
            });
            return;
        }

        if (postId > 0) {
            resolveServerOptions(postId, fallbackEpKey, "1", BASE_URL + "/",
                    buildDefaultOptions(preferThuyetMinh), preferThuyetMinh, callback);
        } else {
            postError(callback, "Thiếu thông tin tập phim YanHH3D");
        }
    }

    private void resolveQualitiesFromWatchHtml(String watchHtml, String watchUrl,
                                               int fallbackPostId, String fallbackEpKey,
                                               boolean preferThuyetMinh,
                                               ApiClient.ApiCallback<List<VideoQuality>> callback) {
        String[] params = SourceUtils.parseYanActiveWatchParams(watchHtml);
        int resolvedPostId = fallbackPostId;
        if (!params[0].isEmpty()) {
            try {
                int parsed = Integer.parseInt(params[0]);
                if (parsed > 0) resolvedPostId = parsed;
            } catch (NumberFormatException ignored) {}
        }
        String resolvedEpKey = !params[1].isEmpty() ? params[1] : fallbackEpKey;
        String resolvedSv = !params[2].isEmpty() ? params[2] : "1";

        List<SourceUtils.YanServerOption> allButtons = SourceUtils.parseYanListSvButtons(watchHtml);
        if (allButtons.isEmpty()) {
            String inlineIframe = extractInlineIframeUrl(watchHtml);
            if (!inlineIframe.isEmpty()) {
                List<VideoQuality> list = new ArrayList<>();
                list.add(new VideoQuality("YanHH3D (Mặc định)", inlineIframe, inlineIframe, true));
                postSuccess(callback, list);
                return;
            }
            if (resolvedPostId > 0) {
                resolveServerOptions(resolvedPostId, resolvedEpKey, resolvedSv, watchUrl,
                        buildDefaultOptions(preferThuyetMinh), preferThuyetMinh, callback);
            } else {
                postError(callback, "Không tìm thấy máy chủ phát trên trang YanHH3D");
            }
            return;
        }

        List<SourceUtils.YanServerOption> matching = new ArrayList<>();
        for (SourceUtils.YanServerOption opt : allButtons) {
            if (opt.thuyetMinh == preferThuyetMinh) {
                matching.add(opt);
            }
        }
        if (matching.isEmpty()) {
            postError(callback, preferThuyetMinh
                    ? "Tập này trên YanHH3D chưa có bản Thuyết Minh"
                    : "Không tìm thấy nguồn phát YanHH3D cho tập này");
            return;
        }
        if (resolvedPostId <= 0) {
            postError(callback, "Không xác định được mã phim YanHH3D");
            return;
        }
        resolveServerOptions(resolvedPostId, resolvedEpKey, resolvedSv, watchUrl, matching, preferThuyetMinh, callback);
    }

    private void resolveServerOptions(final int postId, final String epKey, final String sv,
                                      final String refererWatchUrl,
                                      final List<SourceUtils.YanServerOption> options,
                                      final boolean preferThuyetMinh,
                                      final ApiClient.ApiCallback<List<VideoQuality>> callback) {
        if (options == null || options.isEmpty()) {
            postError(callback, "Không có máy chủ phát YanHH3D khả dụng");
            return;
        }
        final List<VideoQuality> resolved = Collections.synchronizedList(new ArrayList<VideoQuality>());
        final AtomicInteger remaining = new AtomicInteger(options.size());

        for (final SourceUtils.YanServerOption opt : options) {
            resolveStreamUrl(postId, epKey, opt.type, sv, refererWatchUrl, new ApiClient.ApiCallback<String>() {
                @Override
                public void onSuccess(String streamUrl) {
                    if (streamUrl != null && !streamUrl.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(streamUrl)) {
                        resolved.add(new VideoQuality(opt.label, streamUrl, streamUrl, true));
                    }
                    if (remaining.decrementAndGet() == 0) {
                        finalizeQualities(new ArrayList<>(resolved), preferThuyetMinh, callback);
                    }
                }

                @Override
                public void onError(String errorMessage) {
                    if (remaining.decrementAndGet() == 0) {
                        finalizeQualities(new ArrayList<>(resolved), preferThuyetMinh, callback);
                    }
                }
            });
        }
    }

    private void finalizeQualities(final List<VideoQuality> qualities, final boolean preferThuyetMinh,
                                   final ApiClient.ApiCallback<List<VideoQuality>> callback) {
        if (qualities == null || qualities.isEmpty()) {
            postError(callback, "Không tìm thấy luồng phát YanHH3D tương thích cho tập này");
            return;
        }
        Collections.sort(qualities, new Comparator<VideoQuality>() {
            @Override
            public int compare(VideoQuality o1, VideoQuality o2) {
                return getYanQualityRank(o2, preferThuyetMinh) - getYanQualityRank(o1, preferThuyetMinh);
            }
        });

        List<VideoQuality> uniqueList = new ArrayList<>();
        for (VideoQuality q : qualities) {
            boolean exists = false;
            for (VideoQuality u : uniqueList) {
                if (u.getName().equalsIgnoreCase(q.getName())
                        || (!u.getUrl().isEmpty() && u.getUrl().equals(q.getUrl()))) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                uniqueList.add(q);
            }
        }
        postSuccess(callback, uniqueList);
    }

    private static List<SourceUtils.YanServerOption> buildDefaultOptions(boolean preferThuyetMinh) {
        List<SourceUtils.YanServerOption> list = new ArrayList<>();
        if (preferThuyetMinh) {
            list.add(new SourceUtils.YanServerOption("tiktm", "Thuyết minh 1080 V1", true));
            list.add(new SourceUtils.YanServerOption("vip4ktm", "Thuyết minh 4K V1", true));
            list.add(new SourceUtils.YanServerOption("pro_tm", "Thuyết minh 1080 V2", true));
            list.add(new SourceUtils.YanServerOption("vip4ktm_v2", "Thuyết minh 4K V2", true));
        } else {
            list.add(new SourceUtils.YanServerOption("tiktik", "VIETSUB 1080 V1", false));
            list.add(new SourceUtils.YanServerOption("vip4k", "VIETSUB 4K V1", false));
            list.add(new SourceUtils.YanServerOption("pro", "VIETSUB 1080 V2", false));
            list.add(new SourceUtils.YanServerOption("vip4k_v2", "VIETSUB 4K V2", false));
        }
        return list;
    }

    private static String extractInlineIframeUrl(String html) {
        if (html == null || html.isEmpty()) return "";
        Matcher m = Pattern.compile("(?i)<iframe[^>]+src=[\"']([^\"']+)[\"']").matcher(html);
        while (m.find()) {
            String src = SourceUtils.normalizeUrl(m.group(1).trim(), BASE_URL);
            String lower = src.toLowerCase(Locale.US);
            if (src.isEmpty() || SourceUtils.isBrokenPlaceholderUrl(src)
                    || lower.contains("google") || lower.contains("facebook")) {
                continue;
            }
            return src;
        }
        return "";
    }

    private static boolean containsTmMarker(String url) {
        return url != null && url.toLowerCase(Locale.US).contains("#tm");
    }

    private static int getYanQualityRank(VideoQuality q, boolean preferThuyetMinh) {
        if (q == null) return -1000;
        int score = SourceUtils.isDirectPlayableStream(q.getUrl()) ? 1000 : 0;
        String name = q.getName();
        if (name == null) return score;
        String n = name.toUpperCase(Locale.US).trim();
        boolean isTm = n.contains("THUYẾT MINH") || n.contains("THUYET MINH");
        boolean isVs = n.contains("VIETSUB");
        int audioBonus = 0;
        if (preferThuyetMinh) {
            if (isTm) audioBonus = 200;
            else if (isVs) audioBonus = -100;
        } else {
            if (isVs) audioBonus = 200;
            else if (isTm) audioBonus = -100;
        }
        int versionBonus = n.contains("V2") ? 0 : 3;
        if (n.contains("1080") && !n.contains("+")) {
            return score + audioBonus + 95 + versionBonus;
        }
        if (n.contains("4K")) return score + audioBonus + 90 + versionBonus;
        if (n.contains("1080+")) return score + audioBonus + 85 + versionBonus;
        if (n.contains("2K")) return score + audioBonus + 80 + versionBonus;
        if (n.contains("VIP")) return score + audioBonus + 75 + versionBonus;
        if (n.contains("HD") || n.contains("720")) return score + audioBonus + 70 + versionBonus;
        return score + audioBonus + 50 + versionBonus;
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
