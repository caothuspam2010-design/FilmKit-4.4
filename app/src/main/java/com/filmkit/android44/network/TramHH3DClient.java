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

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * TramHH3DClient - Kết nối và giải mã luồng phát trực tiếp từ Trạm HH3D (tramhh3d.biz).
 * Sử dụng nonce trang xem gọi cine/player.php -> giải mã player hlsurl.site (PNG-TS tự tách qua PngTsDataSource).
 */
public class TramHH3DClient {
    public static final String BASE_URL = "https://tramhh3d.biz";
    public static final String PREFIX_SLUG = "tramhh3d_";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private static TramHH3DClient instance;
    private final OkHttpClient okHttpClient;
    private final Handler mainHandler;

    private TramHH3DClient() {
        this.okHttpClient = ApiClient.getInstance().getOkHttpClient();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public static synchronized TramHH3DClient getInstance() {
        if (instance == null) {
            instance = new TramHH3DClient();
        }
        return instance;
    }

    public void getHomepageMovies(final ApiClient.ApiCallback<List<MovieItem>> callback) {
        fetchMovieList(BASE_URL + "/", true, callback);
    }

    public void getCategoryMovies(String categorySlug, int page, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        String clean = categorySlug != null ? categorySlug.trim() : "";
        while (clean.startsWith("/")) {
            clean = clean.substring(1);
        }
        String url;
        if (clean.isEmpty() || "moi-cap-nhat".equalsIgnoreCase(clean) || "all".equalsIgnoreCase(clean)) {
            url = BASE_URL + "/";
        } else {
            url = BASE_URL + "/" + clean;
        }
        if (page > 1) {
            url = url.endsWith("/") ? (url + "page/" + page) : (url + "/page/" + page);
        }
        fetchMovieList(url, true, callback);
    }

    public void searchMovies(String query, final ApiClient.ApiCallback<List<MovieItem>> callback) {
        if (query == null || query.trim().isEmpty()) {
            postSuccess(callback, new ArrayList<MovieItem>());
            return;
        }
        try {
            String encoded = URLEncoder.encode(query.trim(), "UTF-8");
            fetchMovieList(BASE_URL + "/?s=" + encoded, false, callback);
        } catch (Exception e) {
            postError(callback, "Lỗi tìm kiếm Trạm HH3D: " + e.getMessage());
        }
    }

    private void fetchMovieList(final String url, final boolean reportEmptyError,
                                final ApiClient.ApiCallback<List<MovieItem>> callback) {
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", BASE_URL + "/")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                postError(callback, "Không thể kết nối Trạm HH3D (" + e.getMessage() + ")");
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        postError(callback, "Trạm HH3D lỗi HTTP " + response.code());
                        return;
                    }
                    String html = response.body().string();
                    List<MovieItem> movies = parseMoviesFromHtml(html, BASE_URL);
                    if (reportEmptyError && movies.isEmpty()) {
                        postError(callback, "Không tải được danh sách phim Trạm HH3D");
                    } else {
                        postSuccess(callback, movies);
                    }
                } catch (Exception e) {
                    postError(callback, "Lỗi đọc dữ liệu Trạm HH3D: " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    public void getMovieDetail(String fullSlug, final ApiClient.ApiCallback<MovieDetailResponse> callback) {
        String cleanSlug = fullSlug != null ? fullSlug.trim() : "";
        if (cleanSlug.startsWith(PREFIX_SLUG)) {
            cleanSlug = cleanSlug.substring(PREFIX_SLUG.length());
        }
        if (cleanSlug.startsWith("http://") || cleanSlug.startsWith("https://")) {
            cleanSlug = cleanSlug.replaceAll("(?i)^https?://[^/]+/?", "");
        }
        while (cleanSlug.startsWith("/")) {
            cleanSlug = cleanSlug.substring(1);
        }
        if (cleanSlug.isEmpty()) {
            postError(callback, "Thiếu đường dẫn phim Trạm HH3D");
            return;
        }

        final String finalSlug = cleanSlug;
        final String url = BASE_URL + "/" + finalSlug;
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", BASE_URL + "/")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                postError(callback, "Không thể kết nối chi tiết Trạm HH3D (" + e.getMessage() + ")");
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        postError(callback, "Trạm HH3D lỗi HTTP " + response.code());
                        return;
                    }
                    String html = response.body().string();
                    MovieDetailResponse detail = parseDetailFromHtml(html, finalSlug, BASE_URL);
                    if (detail == null || detail.getMovie() == null) {
                        postError(callback, "Không phân tích được chi tiết phim Trạm HH3D");
                        return;
                    }
                    postSuccess(callback, detail);
                } catch (Exception e) {
                    postError(callback, "Lỗi đọc chi tiết Trạm HH3D: " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    public void resolveStreamUrl(final EpisodeItem episode, final ApiClient.ApiCallback<String> callback) {
        if (episode == null) {
            postError(callback, "Tập phim không hợp lệ");
            return;
        }
        String direct = SourceUtils.unwrapDirectM3u8(episode.getLinkM3u8());
        if (SourceUtils.isDirectPlayableStream(direct)) {
            postSuccess(callback, direct);
            return;
        }

        final String watchUrl = SourceUtils.normalizeUrl(episode.getSlug(), BASE_URL);
        if (!watchUrl.startsWith("http")) {
            postError(callback, "Thiếu đường dẫn tập phim Trạm HH3D");
            return;
        }

        // Luôn nạp trang xem để lấy body data-nonce mới nhất hợp lệ với session
        Request request = new Request.Builder()
                .url(watchUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", BASE_URL + "/")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                postError(callback, "Lỗi kết nối trang xem Trạm HH3D (" + e.getMessage() + ")");
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        postError(callback, "Trang xem Trạm HH3D lỗi HTTP " + response.code());
                        return;
                    }
                    String html = response.body().string();
                    String inlineStream = extractStreamFromPlayerHtml(html, BASE_URL);
                    if (SourceUtils.isDirectPlayableStream(inlineStream)) {
                        postSuccess(callback, inlineStream);
                        return;
                    }

                    String[] params = parseWatchPlayerParams(html, episode.getFilename(), watchUrl);
                    String postId = params[0];
                    String serverId = params[1];
                    String epSlug = params[2];
                    String nonce = params[3];

                    if (postId.isEmpty() || "0".equals(postId) || nonce.isEmpty()) {
                        postError(callback, "Không tìm thấy thông số trình phát Trạm HH3D");
                        return;
                    }

                    callHalimPlayerApi(watchUrl, postId, serverId, epSlug, nonce, callback);
                } catch (Exception e) {
                    postError(callback, "Lỗi đọc trang xem Trạm HH3D: " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private void callHalimPlayerApi(final String watchUrl, String postId, String serverId,
                                    String epSlug, String nonce, final ApiClient.ApiCallback<String> callback) {
        try {
            String playerUrl = BASE_URL + "/wp-content/themes/cine/player.php"
                    + "?episode_slug=" + URLEncoder.encode(epSlug, "UTF-8")
                    + "&server_id=" + URLEncoder.encode(serverId, "UTF-8")
                    + "&subsv_id="
                    + "&post_id=" + URLEncoder.encode(postId, "UTF-8")
                    + "&nonce=" + URLEncoder.encode(nonce, "UTF-8")
                    + "&custom_var=";

            Request request = new Request.Builder()
                    .url(playerUrl)
                    .header("User-Agent", USER_AGENT)
                    .header("Referer", watchUrl)
                    .header("X-Requested-With", "XMLHttpRequest")
                    .build();

            okHttpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    postError(callback, "Lỗi gọi player Trạm HH3D (" + e.getMessage() + ")");
                }

                @Override
                public void onResponse(Call call, Response response) {
                    try {
                        if (!response.isSuccessful() || response.body() == null) {
                            postError(callback, "Player Trạm HH3D lỗi HTTP " + response.code());
                            return;
                        }
                        String body = response.body().string();
                        String iframeOrStream = extractIframeOrStreamFromAjaxJson(body, BASE_URL);
                        if (iframeOrStream.isEmpty()) {
                            postError(callback, "Không tìm thấy nguồn phát trên Trạm HH3D");
                            return;
                        }
                        if (SourceUtils.isDirectPlayableStream(iframeOrStream)) {
                            postSuccess(callback, iframeOrStream);
                            return;
                        }
                        resolvePlayerIframePage(iframeOrStream, callback);
                    } catch (Exception e) {
                        postError(callback, "Lỗi giải mã player Trạm HH3D: " + e.getMessage());
                    } finally {
                        response.close();
                    }
                }
            });
        } catch (Exception e) {
            postError(callback, "Lỗi tạo yêu cầu player Trạm HH3D: " + e.getMessage());
        }
    }

    private void resolvePlayerIframePage(final String iframeUrl, final ApiClient.ApiCallback<String> callback) {
        Request request = new Request.Builder()
                .url(iframeUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", BASE_URL + "/")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                postSuccess(callback, iframeUrl);
            }

            @Override
            public void onResponse(Call call, Response response) {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        postSuccess(callback, iframeUrl);
                        return;
                    }
                    String html = response.body().string();
                    String streamUrl = extractStreamFromPlayerHtml(html, BASE_URL);
                    if (!streamUrl.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(streamUrl)) {
                        postSuccess(callback, streamUrl);
                    } else {
                        postSuccess(callback, iframeUrl);
                    }
                } catch (Exception e) {
                    postSuccess(callback, iframeUrl);
                } finally {
                    response.close();
                }
            }
        });
    }

    public void resolveStreamQualities(EpisodeItem episode, final ApiClient.ApiCallback<List<VideoQuality>> callback) {
        resolveStreamUrl(episode, new ApiClient.ApiCallback<String>() {
            @Override
            public void onSuccess(String streamUrl) {
                if (streamUrl == null || streamUrl.trim().isEmpty()
                        || SourceUtils.isBrokenPlaceholderUrl(streamUrl)) {
                    postError(callback, "Không tìm thấy luồng phát Trạm HH3D");
                    return;
                }
                List<VideoQuality> list = new ArrayList<>();
                String label = SourceUtils.isDirectPlayableStream(streamUrl)
                        ? "🏮 Trạm HH3D HLS"
                        : "🌐 Trạm HH3D WebView";
                list.add(new VideoQuality(label, streamUrl, streamUrl, true));
                postSuccess(callback, list);
            }

            @Override
            public void onError(String errorMessage) {
                postError(callback, errorMessage);
            }
        });
    }

    static List<MovieItem> parseMoviesFromHtml(String html, String baseOrigin) {
        List<MovieItem> movies = new ArrayList<>();
        if (html == null || html.isEmpty()) return movies;

        Set<String> seenSlugs = new HashSet<>();
        Pattern articlePattern = Pattern.compile("(?is)<article[^>]*class=[\"'][^\"']*(?:thumb|grid-item|halim-item)[^\"']*[\"'][^>]*>([\\s\\S]*?)</article>");
        Matcher am = articlePattern.matcher(html);

        Pattern linkPat = Pattern.compile("(?i)<a[^>]+class=[\"'][^\"']*halim-thumb[^\"']*[\"'][^>]*href=[\"']([^\"']+)[\"']|<a[^>]+href=[\"']([^\"']+)[\"'][^>]*class=[\"'][^\"']*halim-thumb[^\"']*[\"']");
        Pattern titleAttrPat = Pattern.compile("(?i)title=[\"']([^\"']+)[\"']");
        Pattern titleTagPat = Pattern.compile("(?is)<h2[^>]*class=[\"'][^\"']*entry-title[^\"']*[\"'][^>]*>([\\s\\S]*?)</h2>");
        Pattern originPat = Pattern.compile("(?is)<p[^>]*class=[\"'][^\"']*original_title[^\"']*[\"'][^>]*>([\\s\\S]*?)</p>");
        Pattern imgPat = Pattern.compile("(?i)<img[^>]+(?:data-src|src)=[\"']([^\"']+)[\"']");
        Pattern statusPat = Pattern.compile("(?is)<span[^>]*class=[\"'][^\"']*status[^\"']*[\"'][^>]*>([\\s\\S]*?)</span>");
        Pattern epPat = Pattern.compile("(?is)<span[^>]*class=[\"'][^\"']*episode[^\"']*[\"'][^>]*>([\\s\\S]*?)</span>");

        while (am.find()) {
            String block = am.group(1);
            Matcher lm = linkPat.matcher(block);
            if (!lm.find()) continue;
            String rawHref = lm.group(1) != null ? lm.group(1) : lm.group(2);
            String cleanSlug = stripDomainPath(rawHref);
            if (cleanSlug.isEmpty() || seenSlugs.contains(cleanSlug)) continue;

            String title = "";
            Matcher ttm = titleTagPat.matcher(block);
            if (ttm.find()) {
                title = stripTags(ttm.group(1));
            }
            if (title.isEmpty()) {
                Matcher tam = titleAttrPat.matcher(block);
                if (tam.find()) title = stripTags(tam.group(1));
            }
            if (title.isEmpty()) continue;

            seenSlugs.add(cleanSlug);

            String origin = "";
            Matcher om = originPat.matcher(block);
            if (om.find()) origin = stripTags(om.group(1));

            String status = "";
            Matcher sm = statusPat.matcher(block);
            if (sm.find()) status = stripTags(sm.group(1));

            String ep = "";
            Matcher em = epPat.matcher(block);
            if (em.find()) ep = stripTags(em.group(1));

            String poster = "";
            Matcher im = imgPat.matcher(block);
            if (im.find()) {
                poster = SourceUtils.normalizeUrl(im.group(1).trim(), baseOrigin);
            }

            String badge = !ep.isEmpty() ? ep : (!status.isEmpty() ? status : "HD");
            if (!status.isEmpty() && !ep.isEmpty()) {
                badge = ep + " [" + status + "]";
            }

            MovieItem item = new MovieItem();
            item.setName(title);
            item.setSlug(PREFIX_SLUG + cleanSlug);
            item.setOriginName(!origin.isEmpty() ? origin : (!status.isEmpty() ? status : "Trạm HH3D"));
            item.setPosterUrl(poster);
            item.setEpisodeCurrent(badge);
            item.setQuality("1080p");
            item.setLang(!status.isEmpty() ? status : "Thuyết Minh / Vietsub");
            item.setYear(2026);
            movies.add(item);
        }
        return movies;
    }

    static MovieDetailResponse parseDetailFromHtml(String html, String cleanSlug, String baseOrigin) {
        if (html == null || html.isEmpty()) return null;

        String title = cleanSlug;
        Matcher h1m = Pattern.compile("(?is)<h1[^>]*class=[\"'][^\"']*entry-title[^\"']*[\"'][^>]*>([\\s\\S]*?)</h1>").matcher(html);
        if (h1m.find()) {
            String t = stripTags(h1m.group(1));
            if (!t.isEmpty()) title = t;
        }

        String content = "";
        Matcher dm = Pattern.compile("(?is)<article[^>]*class=[\"'][^\"']*item-content[^\"']*[\"'][^>]*>([\\s\\S]*?)</article>").matcher(html);
        if (dm.find()) {
            content = stripTags(dm.group(1));
        }

        String posterUrl = "";
        Matcher pm = Pattern.compile("(?is)<div[^>]*class=[\"'][^\"']*movie-poster[^\"']*[\"'][^>]*>[\\s\\S]{0,600}?<img[^>]+(?:data-src|src)=[\"']([^\"']+)[\"']").matcher(html);
        if (pm.find()) {
            posterUrl = SourceUtils.normalizeUrl(pm.group(1).trim(), baseOrigin);
        }

        MovieDetail detail = new MovieDetail();
        detail.setName(title);
        detail.setSlug(PREFIX_SLUG + cleanSlug);
        detail.setOriginName("Trạm HH3D");
        detail.setContent(!content.isEmpty() ? content : "Hoạt hình 3D tại Trạm HH3D");
        detail.setPosterUrl(posterUrl);
        detail.setThumbUrl(posterUrl);
        detail.setYear(2026);
        detail.setQuality("1080p");

        List<Category> cats = new ArrayList<>();
        cats.add(new Category("Hoạt Hình 3D", "hh3d"));
        detail.setCategory(cats);

        List<Episode> servers = new ArrayList<>();
        Pattern srvPattern = Pattern.compile("(?is)<div[^>]*class=[\"'][^\"']*halim-server[^\"']*[\"'][^>]*>([\\s\\S]*?)(?=<div[^>]*class=[\"'][^\"']*halim-server|</div>\\s*</div>|<script|$)");
        Matcher svm = srvPattern.matcher(html);

        Pattern srvNamePat = Pattern.compile("(?is)<span[^>]*class=[\"'][^\"']*halim-server-name[^\"']*[\"'][^>]*>([\\s\\S]*?)</span>");
        Pattern epAnchorPat = Pattern.compile("(?is)<a[^>]+href=[\"']([^\"']+)[\"'][^>]*>([\\s\\S]*?)</a>");
        Pattern postIdAttr = Pattern.compile("(?i)data-post-id=[\"'](\\d+)[\"']");
        Pattern serverAttr = Pattern.compile("(?i)data-server=[\"']([^\"']+)[\"']");
        Pattern epSlugAttr = Pattern.compile("(?i)data-episode-slug=[\"']([^\"']+)[\"']");

        while (svm.find()) {
            String srvBlock = svm.group(1);
            String srvName = "Server #1";
            Matcher snm = srvNamePat.matcher(srvBlock);
            if (snm.find()) {
                String cleanedName = stripTags(snm.group(1));
                if (!cleanedName.isEmpty()) srvName = cleanedName;
            }

            List<EpisodeItem> epItems = new ArrayList<>();
            Set<String> seenEpUrls = new HashSet<>();
            Matcher eam = epAnchorPat.matcher(srvBlock);
            while (eam.find()) {
                String href = SourceUtils.normalizeUrl(eam.group(1).trim(), baseOrigin);
                if (href.isEmpty() || seenEpUrls.contains(href)) continue;
                seenEpUrls.add(href);

                String inner = eam.group(2);
                String epLabel = stripTags(inner);
                if (epLabel.isEmpty()) epLabel = "Tập";

                Matcher pidM = postIdAttr.matcher(inner);
                Matcher sidM = serverAttr.matcher(inner);
                Matcher esM = epSlugAttr.matcher(inner);
                String postId = pidM.find() ? pidM.group(1) : "0";
                String srvId = sidM.find() ? sidM.group(1) : "1";
                String epSlugVal = esM.find() ? esM.group(1) : extractTapSlug(href);

                EpisodeItem ep = new EpisodeItem();
                ep.setName(SourceUtils.formatEpisodeName(epLabel));
                ep.setSlug(href);
                ep.setFilename(postId + ":" + srvId + ":" + epSlugVal);
                epItems.add(ep);
            }

            if (!epItems.isEmpty()) {
                SourceUtils.sortEpisodesAscending(epItems);
                Episode server = new Episode();
                server.setServerName("🏮 Trạm HH3D • " + srvName);
                server.setServerData(epItems);
                servers.add(server);
            }
        }

        if (servers.isEmpty()) {
            Matcher watchBtn = Pattern.compile("(?i)<a[^>]+href=[\"']([^\"']*xem-[^\"']+)[\"'][^>]*>").matcher(html);
            if (watchBtn.find()) {
                String wUrl = SourceUtils.normalizeUrl(watchBtn.group(1).trim(), baseOrigin);
                Episode fallback = new Episode();
                fallback.setServerName("🏮 Trạm HH3D • Server #1");
                EpisodeItem ep = new EpisodeItem();
                ep.setName("Tập 01 (Full)");
                ep.setSlug(wUrl);
                ep.setFilename("0:1:" + extractTapSlug(wUrl));
                fallback.getServerData().add(ep);
                servers.add(fallback);
            }
        }

        int totalEps = servers.isEmpty() ? 0 : servers.get(0).getServerData().size();
        detail.setEpisodeCurrent(totalEps > 0 ? totalEps + " tập" : "Đang cập nhật");

        MovieDetailResponse resp = new MovieDetailResponse();
        resp.setMovie(detail);
        resp.setEpisodes(servers);
        return resp;
    }

    static String[] parseWatchPlayerParams(String html, String filenameMeta, String watchUrl) {
        String postId = "0";
        String serverId = "1";
        String epSlug = extractTapSlug(watchUrl);
        if (filenameMeta != null && filenameMeta.contains(":")) {
            String[] parts = filenameMeta.split(":", -1);
            if (parts.length >= 1 && !parts[0].trim().isEmpty()) postId = parts[0].trim();
            if (parts.length >= 2 && !parts[1].trim().isEmpty()) serverId = parts[1].trim();
            if (parts.length >= 3 && !parts[2].trim().isEmpty()) epSlug = parts[2].trim();
        }

        if (html != null && !html.isEmpty()) {
            if ("0".equals(postId)) {
                Matcher pm = Pattern.compile("\"post_id\"\\s*:\\s*(\\d+)").matcher(html);
                if (pm.find()) postId = pm.group(1);
            }
            Matcher esm = Pattern.compile("\"episode_slug\"\\s*:\\s*\"([^\"]+)\"").matcher(html);
            if (epSlug.isEmpty() && esm.find()) epSlug = esm.group(1);
            Matcher sm = Pattern.compile("\"server\"\\s*:\\s*\"([^\"]+)\"").matcher(html);
            if (sm.find() && !sm.group(1).isEmpty()) serverId = sm.group(1);
        }
        if (epSlug.isEmpty()) epSlug = "tap-1";

        String nonce = "";
        if (html != null && !html.isEmpty()) {
            Matcher nm = Pattern.compile("(?i)<body[^>]*data-nonce=[\"']([^\"']+)[\"']").matcher(html);
            if (nm.find()) {
                nonce = nm.group(1).trim();
            } else {
                Matcher nm2 = Pattern.compile("var\\s+ajax_player\\s*=\\s*\\{[^}]*\"nonce\"\\s*:\\s*\"([^\"]+)\"").matcher(html);
                if (nm2.find()) nonce = nm2.group(1).trim();
            }
        }
        return new String[]{postId, serverId, epSlug, nonce};
    }

    static String extractIframeOrStreamFromAjaxJson(String jsonBody, String baseOrigin) {
        if (jsonBody == null || jsonBody.trim().isEmpty()) return "";
        try {
            JsonElement parsed = new JsonParser().parse(jsonBody.trim());
            if (parsed.isJsonObject()) {
                JsonObject root = parsed.getAsJsonObject();
                JsonElement dataEl = root.get("data");
                if (dataEl != null && dataEl.isJsonObject()) {
                    JsonElement srcEl = dataEl.getAsJsonObject().get("sources");
                    String sourcesHtml = (srcEl != null && !srcEl.isJsonNull() && srcEl.isJsonPrimitive())
                            ? srcEl.getAsString() : "";
                    if (!sourcesHtml.isEmpty()) {
                        String direct = extractStreamFromPlayerHtml(sourcesHtml, baseOrigin);
                        if (!direct.isEmpty()) return direct;

                        Matcher ifm = Pattern.compile("(?i)<iframe[^>]+src=[\"']([^\"']+)[\"']").matcher(sourcesHtml);
                        if (ifm.find()) {
                            return SourceUtils.normalizeUrl(ifm.group(1).replace("\\/", "/").trim(), baseOrigin);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return extractStreamFromPlayerHtml(jsonBody, baseOrigin);
    }

    static String extractStreamFromPlayerHtml(String html, String baseOrigin) {
        if (html == null || html.isEmpty()) return "";
        String unescaped = html.replace("\\/", "/");
        Matcher m3u8 = Pattern.compile("(?i)[\"'](https?://[^\"'\\s<>]+\\.m3u8(?:\\?[^\"'\\s<>]*)?)[\"']").matcher(unescaped);
        if (m3u8.find()) {
            return SourceUtils.normalizeUrl(m3u8.group(1).trim(), baseOrigin);
        }
        Matcher mp4 = Pattern.compile("(?i)[\"'](https?://[^\"'\\s<>]+\\.mp4(?:\\?[^\"'\\s<>]*)?)[\"']").matcher(unescaped);
        if (mp4.find()) {
            return SourceUtils.normalizeUrl(mp4.group(1).trim(), baseOrigin);
        }
        return "";
    }

    private static String extractTapSlug(String url) {
        if (url == null) return "";
        Matcher m = Pattern.compile("(?i)(tap-\\d+[^/.?#]*)").matcher(url);
        return m.find() ? m.group(1).toLowerCase(Locale.US) : "";
    }

    private static String stripDomainPath(String href) {
        if (href == null) return "";
        String clean = href.trim().replaceAll("(?i)^https?://[^/]+/?", "");
        int q = clean.indexOf('?');
        if (q >= 0) clean = clean.substring(0, q);
        int hash = clean.indexOf('#');
        if (hash >= 0) clean = clean.substring(0, hash);
        while (clean.startsWith("/")) clean = clean.substring(1);
        while (clean.endsWith("/")) clean = clean.substring(0, clean.length() - 1);
        return clean;
    }

    private static String stripTags(String raw) {
        if (raw == null) return "";
        return raw.replaceAll("<[^>]+>", " ")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#039;", "'")
                .replace("&nbsp;", " ")
                .replaceAll("\\s+", " ")
                .trim();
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
