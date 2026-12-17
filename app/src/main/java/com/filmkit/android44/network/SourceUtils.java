package com.filmkit.android44.network;

import com.filmkit.android44.model.Episode;
import com.filmkit.android44.model.EpisodeItem;
import com.filmkit.android44.model.MovieItem;
import com.filmkit.android44.model.VideoQuality;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shared helpers for movie source parsing, title matching, episode matching,
 * stream URL normalization, and cross-source M3U8 fallback resolution.
 */
public final class SourceUtils {

    private static final Pattern DIACRITICS_PATTERN = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
    private static final Pattern ANIME_NOISE_PATTERN = Pattern.compile(
            "(?i)\\b(hoạt hình|hoat hinh|3d|phần \\d+|phan \\d+|season \\d+|bản 4k|ban 4k|"
                    + "thuyết minh|thuyet minh|lồng tiếng|long tieng|vietsub|trọn bộ|tron bo|full|hd|fhd|4k|1080p)\\b");
    private static final Pattern EXPLICIT_EP_PATTERN = Pattern.compile(
            "(?i)(?:tập|tap|episode|ep)\\s*[-:.#]?\\s*(\\d+)");
    private static final Pattern EPISODE_NOISE_PATTERN = Pattern.compile(
            "(?i)\\b(4k|2k|1080p?|720p?|480p?|360p?|3d|2d|fhd|uhd|hd|19\\d{2}|20\\d{2})\\b");
    private static final Pattern TRAILER_EP_PATTERN = Pattern.compile(
            "(?i)(?:^|[\\s\\-_])(?:tl|trailer|preview)$");
    private static final Pattern HHTM_ORIGIN_PATTERN = Pattern.compile(
            "(?i)https?://(?:www\\.)?hhtm\\.(?:shop|club|cc|net|tv|vip|me)");

    private SourceUtils() {
    }

    public static String normalizeUrl(String url) {
        if (url == null) return "";
        String clean = url.trim().replace("\\/", "/");
        if (clean.startsWith("//")) {
            clean = "https:" + clean;
        }
        return clean;
    }

    public static String normalizeUrl(String url, String baseOrigin) {
        String clean = normalizeUrl(url);
        if (clean.isEmpty()) return "";
        if (clean.startsWith("/") && baseOrigin != null && !baseOrigin.isEmpty()) {
            return baseOrigin.replaceAll("/+$", "") + clean;
        }
        return clean;
    }

    public static String unwrapDirectM3u8(String url) {
        String trimmed = normalizeUrl(url);
        if (trimmed.isEmpty()) return "";

        Matcher m = Pattern.compile("(?i)[?&]url=([^&#]+)").matcher(trimmed);
        if (m.find()) {
            try {
                String candidate = normalizeUrl(URLDecoder.decode(m.group(1), "UTF-8"));
                if (candidate.contains(".m3u8") || candidate.contains(".mp4")) {
                    return candidate;
                }
            } catch (UnsupportedEncodingException ignored) {
            } catch (IllegalArgumentException ignored) {
            }
        }

        if (trimmed.contains("player.phimapi.com") || trimmed.contains("kkphimplayer")
                || trimmed.contains("/player/")) {
            Matcher nm = Pattern.compile("(?i)(https?://[^\"'\\s&]+\\.m3u8[^\"'\\s&]*)").matcher(trimmed);
            if (nm.find()) {
                try {
                    return URLDecoder.decode(nm.group(1), "UTF-8");
                } catch (UnsupportedEncodingException ignored) {
                    return nm.group(1);
                } catch (IllegalArgumentException ignored) {
                    return nm.group(1);
                }
            }
        }

        return trimmed;
    }

    public static String stripAccents(String s) {
        if (s == null) return "";
        String normalized = Normalizer.normalize(s, Normalizer.Form.NFD);
        return DIACRITICS_PATTERN.matcher(normalized)
                .replaceAll("")
                .replace('\u0111', 'd')
                .replace('\u0110', 'D')
                .trim();
    }

    public static String cleanTitleForSearch(String title) {
        if (title == null) return "";
        int pipeIdx = title.indexOf('|');
        if (pipeIdx != -1) {
            title = title.substring(0, pipeIdx);
        }
        title = title.replaceAll("\\(.*?\\)", " ");
        title = title.replaceAll("\\[.*?\\]", " ");
        title = title.replace("&quot;", " ");
        title = title.replace("&#x27;", "'");
        title = title.replaceAll("[\"':\\-\u2013\u2014]", " ");
        return title.replaceAll("\\s+", " ").trim();
    }

    public static String cleanAnimationTitle(String title) {
        if (title == null || title.isEmpty()) return "";
        String cleaned = ANIME_NOISE_PATTERN.matcher(title).replaceAll(" ");
        return cleanTitleForSearch(cleaned);
    }

    private static String normalizeForMatch(String title) {
        return stripAccents(cleanAnimationTitle(title)).toLowerCase().trim();
    }

    /**
     * Finds the candidate that best matches any of the supplied query strings,
     * preferring exact normalized matches on title/originName over partial matches.
     */
    public static MovieItem findBestTitleMatch(List<MovieItem> candidates, String... queries) {
        if (candidates == null || candidates.isEmpty() || queries == null) {
            return null;
        }
        MovieItem partialMatch = null;
        for (String rawQuery : queries) {
            String normQuery = normalizeForMatch(rawQuery);
            if (normQuery.length() < 2) continue;

            for (MovieItem item : candidates) {
                if (item == null) continue;
                String normName = normalizeForMatch(item.getName());
                String normOrig = normalizeForMatch(item.getOriginName());

                if (normName.equals(normQuery) || (!normOrig.isEmpty() && normOrig.equals(normQuery))) {
                    return item;
                }
                if (partialMatch == null && normQuery.length() >= 3) {
                    boolean nameMatches = normName.length() >= 3
                            && (normName.contains(normQuery) || normQuery.contains(normName));
                    boolean origMatches = normOrig.length() >= 3
                            && (normOrig.contains(normQuery) || normQuery.contains(normOrig));
                    if (nameMatches || origMatches) {
                        partialMatch = item;
                    }
                }
            }
        }
        return partialMatch;
    }

    public static String formatEpisodeName(String epTitle) {
        if (epTitle == null || epTitle.trim().isEmpty()) {
            return "Tập 1";
        }
        String trimmed = epTitle.trim();
        String lower = trimmed.toLowerCase();
        if (lower.startsWith("tập") || lower.startsWith("tap") || lower.contains("full") || lower.contains("ova")) {
            return trimmed;
        }
        return "Tập " + trimmed;
    }

    public static int extractEpisodeNumber(String name, String slug) {
        int fromName = extractEpisodeFromText(name);
        if (fromName > 0) return fromName;

        int fromSlug = extractEpisodeFromText(stripUrlFragment(slug));
        if (fromSlug > 0) return fromSlug;

        if ((name != null && name.toLowerCase(Locale.US).contains("full"))
                || (slug != null && slug.toLowerCase(Locale.US).contains("full"))) {
            return 1;
        }
        return -1;
    }

    public static String stripUrlFragment(String url) {
        if (url == null) return "";
        int hash = url.indexOf('#');
        return hash >= 0 ? url.substring(0, hash) : url;
    }

    public static boolean isHhtmUrl(String url) {
        if (url == null || url.trim().isEmpty()) return false;
        String lower = url.toLowerCase(Locale.US);
        return lower.contains("hhtm.shop")
                || lower.contains("hhtm.club")
                || lower.contains("hhtm.cc")
                || lower.contains("hhtm.net")
                || lower.contains("hhtm.tv")
                || lower.contains("hhtm.vip")
                || lower.contains("hhtm.me");
    }

    public static boolean isHh3dHayUrl(String url) {
        if (url == null || url.trim().isEmpty()) return false;
        String lower = url.toLowerCase(Locale.US);
        return lower.contains("hh3dhay.shop") || lower.contains("hh3dhay.cc");
    }

    public static boolean isYanHh3dYouUrl(String url) {
        if (url == null || url.trim().isEmpty()) return false;
        return url.toLowerCase(Locale.US).contains("yanhh3d.you");
    }

    public static String rewriteHhtmUrlToBase(String url, String baseOrigin) {
        String clean = normalizeUrl(url, baseOrigin);
        if (clean.isEmpty() || baseOrigin == null || baseOrigin.isEmpty()) return clean;
        String targetBase = baseOrigin.replaceAll("/+$", "");
        if (targetBase.toLowerCase(Locale.US).contains("hh3dhay")) {
            return clean.replaceFirst("(?i)^https?://(?:www\\.)?hh3dhay\\.(?:shop|cc|net|tv|vip)",
                    Matcher.quoteReplacement(targetBase));
        }
        if (targetBase.toLowerCase(Locale.US).contains("yanhh3d.you")) {
            return clean.replaceFirst("(?i)^https?://(?:www\\.)?yanhh3d\\.you",
                    Matcher.quoteReplacement(targetBase));
        }
        return HHTM_ORIGIN_PATTERN.matcher(clean).replaceFirst(Matcher.quoteReplacement(targetBase));
    }

    public static boolean isTrailerEpisodeLabel(String label) {
        return label != null && TRAILER_EP_PATTERN.matcher(label.trim()).find();
    }

    /**
     * Sorts episodes ascending by extracted episode number (keeping original order on ties/specials).
     */
    public static void sortEpisodesAscending(List<EpisodeItem> episodes) {
        if (episodes == null || episodes.size() <= 1) return;
        final List<EpisodeItem> snapshot = new ArrayList<>(episodes);
        Collections.sort(episodes, new Comparator<EpisodeItem>() {
            @Override
            public int compare(EpisodeItem a, EpisodeItem b) {
                int numA = a != null ? extractEpisodeNumber(a.getName(), a.getSlug()) : -1;
                int numB = b != null ? extractEpisodeNumber(b.getName(), b.getSlug()) : -1;
                if (numA > 0 && numB > 0 && numA != numB) {
                    return Integer.compare(numA, numB);
                }
                if (numA > 0 && numB <= 0) return -1;
                if (numB > 0 && numA <= 0) return 1;
                return Integer.compare(snapshot.indexOf(a), snapshot.indexOf(b));
            }
        });
    }

    /**
     * Checks movie-specific metadata (excluding site-wide footer SEO) on YanHH3D detail HTML
     * to determine whether the movie offers a Thuyết Minh audio track.
     */
    public static boolean hasYanThuyetMinhIndicator(String html) {
        if (html == null || html.isEmpty()) return false;
        Matcher titleMatcher = Pattern.compile("(?is)<title>([^<]+)</title>").matcher(html);
        if (titleMatcher.find()) {
            String title = titleMatcher.group(1);
            int pipeIdx = title.indexOf('|');
            if (pipeIdx > 0) {
                title = title.substring(0, pipeIdx);
            }
            String norm = stripAccents(title).toLowerCase(Locale.US);
            if (norm.contains("thuyet minh")) {
                return true;
            }
        }
        Matcher ogMatcher = Pattern.compile("(?is)<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']").matcher(html);
        if (ogMatcher.find()) {
            String ogTitle = ogMatcher.group(1);
            int pipeIdx = ogTitle.indexOf('|');
            if (pipeIdx > 0) {
                ogTitle = ogTitle.substring(0, pipeIdx);
            }
            if (stripAccents(ogTitle).toLowerCase(Locale.US).contains("thuyet minh")) {
                return true;
            }
        }
        Matcher badgeMatcher = Pattern.compile("(?is)<div[^>]*class=[\"'][^\"']*tick-sub[^\"']*[\"'][^>]*>([^<]+)</div>").matcher(html);
        if (badgeMatcher.find()) {
            String badge = badgeMatcher.group(1).toUpperCase(Locale.US);
            if (badge.contains("TM")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Moves the best complete Thuyết Minh server to index 0.
     * Ranks candidate Thuyết Minh servers primarily by episode count so a partial backup
     * (e.g. 91 eps on PhimAPI) never eclipses a complete 111-ep primary server.
     */
    public static void prioritizeCompleteThuyetMinhServer(List<Episode> servers) {
        if (servers == null || servers.size() <= 1) return;
        int bestIdx = -1;
        int bestCount = -1;
        int bestSourceRank = -1;
        for (int i = 0; i < servers.size(); i++) {
            Episode srv = servers.get(i);
            if (srv == null || srv.getServerName() == null || srv.getServerData() == null || srv.getServerData().isEmpty()) {
                continue;
            }
            String normName = stripAccents(srv.getServerName()).toLowerCase(Locale.US);
            if (!normName.contains("thuyet minh")) {
                continue;
            }
            int count = srv.getServerData().size();
            int sourceRank = normName.contains("hhtm") ? 3
                    : normName.contains("hhkungfu") ? 2
                    : normName.contains("phimapi") ? 1
                    : 0;
            if (count > bestCount || (count == bestCount && sourceRank > bestSourceRank)) {
                bestIdx = i;
                bestCount = count;
                bestSourceRank = sourceRank;
            }
        }
        if (bestIdx > 0) {
            Episode best = servers.remove(bestIdx);
            servers.add(0, best);
        }
    }

    private static int extractEpisodeFromText(String text) {
        if (text == null || text.trim().isEmpty()) return -1;

        Matcher explicit = EXPLICIT_EP_PATTERN.matcher(text);
        if (explicit.find()) {
            try {
                return Integer.parseInt(explicit.group(1));
            } catch (Exception ignored) {}
        }

        // Loại bỏ thông tin chất lượng/năm (4K, 1080p, 2025...) và phần trong ngoặc trước khi trích số
        String cleaned = text.replaceAll("\\[.*?\\]|\\(.*?\\)", " ");
        cleaned = EPISODE_NOISE_PATTERN.matcher(cleaned).replaceAll(" ");
        return extractLastNumber(cleaned);
    }

    public static int extractLastNumber(String text) {
        if (text == null) return -1;
        try {
            Matcher nm = Pattern.compile("(\\d+)").matcher(text);
            String lastN = null;
            while (nm.find()) {
                lastN = nm.group(1);
            }
            if (lastN != null) {
                return Integer.parseInt(lastN);
            }
        } catch (Exception ignored) {}
        return -1;
    }

    /**
     * Tìm đúng tập tương ứng. Không tự động rơi về Tập 1 khi người dùng yêu cầu tập > 1
     * để tránh phát nhầm tập khi nguồn dự phòng chưa cập nhật kịp.
     */
    public static EpisodeItem findMatchingEpisode(List<EpisodeItem> serverData, String targetName, String targetSlug) {
        if (serverData == null || serverData.isEmpty()) return null;
        int targetNum = extractEpisodeNumber(targetName, targetSlug);
        for (EpisodeItem item : serverData) {
            if (item == null) continue;
            int itemNum = extractEpisodeNumber(item.getName(), item.getSlug());
            if ((targetNum > 0 && itemNum == targetNum)
                    || (targetName != null && !targetName.isEmpty() && item.getName().equalsIgnoreCase(targetName))
                    || (targetSlug != null && !targetSlug.isEmpty() && item.getSlug().equalsIgnoreCase(targetSlug))) {
                return item;
            }
        }
        // Chỉ trả về phần tử duy nhất khi đây là phim lẻ (Full / Tập 1)
        if (serverData.size() == 1 && targetNum <= 1) {
            return serverData.get(0);
        }
        return null;
    }

    public static boolean isBrokenPlaceholderUrl(String url) {
        if (url == null || url.trim().isEmpty()) return true;
        String lower = url.toLowerCase();
        return lower.contains("cdn.imgpile.com/f/dyfcdes.mp4")
                || lower.contains("not-found.jpg")
                || lower.contains("not-found.webp")
                || lower.equals("about:blank");
    }

    public static boolean isEmbedOnlyUrl(String url) {
        if (url == null || url.trim().isEmpty()) return true;
        String lower = url.toLowerCase();
        if (lower.contains("streamfree.vip") || lower.contains("holi.starzd")
                || lower.contains("/tvc?id=")) {
            return true;
        }
        return (lower.contains("/embed") || lower.contains("embed.php"))
                && !lower.contains(".m3u8") && !lower.contains(".mp4");
    }

    public static boolean isDirectPlayableStream(String url) {
        if (isBrokenPlaceholderUrl(url) || isEmbedOnlyUrl(url)) return false;
        String lower = url.toLowerCase();
        if (lower.contains("player.phimapi.com") || lower.contains("/player/")
                || lower.contains("play-fb")) {
            return false;
        }
        if (lower.contains("stream-plain")) {
            return true;
        }
        // Tránh nhận nhầm trang HTML bọc data-obf/data-stream trên streamrpt1/streamrpt2 (/o1/, /o2/, /embed/, /stream/play/) là luồng phát thuần
        if (lower.contains("streamrpt")) {
            return lower.contains(".m3u8/stream")
                    || lower.contains("/stream/m3u8/")
                    || (lower.contains("/file/") && lower.contains(".m3u8"))
                    || lower.endsWith("/stream")
                    || lower.contains("/stream?")
                    || lower.endsWith(".mp4")
                    || lower.contains(".mp4?");
        }
        return lower.contains(".m3u8")
                || lower.contains(".mp4")
                || lower.contains(".mkv")
                || lower.contains("kvp726.com");
    }

    /**
     * Picks the index of the best ready VideoQuality, preferring direct M3U8/MP4 streams
     * over web embeds like streamfree.vip (which fail on Android 4.4 WebView).
     */
    public static int selectPreferredQualityIndex(List<VideoQuality> qualities) {
        if (qualities == null || qualities.isEmpty()) return 0;
        for (int i = 0; i < qualities.size(); i++) {
            VideoQuality q = qualities.get(i);
            if (q != null && q.isResolved() && isDirectPlayableStream(q.getUrl())) {
                return i;
            }
        }
        for (int i = 0; i < qualities.size(); i++) {
            VideoQuality q = qualities.get(i);
            if (q != null && q.isResolved() && !isBrokenPlaceholderUrl(q.getUrl())) {
                return i;
            }
        }
        return 0;
    }

    /**
     * Represents one playable server option parsed from YanHH3D's #list_sv bar.
     */
    public static final class YanServerOption {
        public final String type;
        public final String label;
        public final boolean thuyetMinh;

        public YanServerOption(String type, String label, boolean thuyetMinh) {
            this.type = type;
            this.label = label;
            this.thuyetMinh = thuyetMinh;
        }
    }

    public static boolean isYanThuyetMinhButton(String type, String label) {
        if (type != null) {
            String lt = type.trim().toLowerCase(Locale.US);
            if (lt.contains("tm")) {
                return true;
            }
        }
        if (label != null) {
            String nl = stripAccents(label).toLowerCase(Locale.US);
            if (nl.contains("thuyet minh") || nl.contains("long tieng") || nl.matches(".*\\btm\\b.*")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Extracts available YanHH3D player button options from watch-page HTML (#list_sv).
     */
    public static List<YanServerOption> parseYanListSvButtons(String watchHtml) {
        List<YanServerOption> options = new ArrayList<>();
        if (watchHtml == null || watchHtml.isEmpty()) return options;

        String scope = watchHtml;
        Matcher container = Pattern.compile("(?is)<div[^>]*id=[\"']list_sv[\"'][^>]*>([\\s\\S]*?)</div>")
                .matcher(watchHtml);
        if (container.find()) {
            scope = container.group(1);
        }

        Matcher btnMatcher = Pattern.compile(
                "(?is)<(?:span|a)([^>]*class=[\"'][^\"']*btn3dsv[^\"']*[\"'][^>]*)>([\\s\\S]*?)</(?:span|a)>")
                .matcher(scope);
        Map<String, YanServerOption> seen = new LinkedHashMap<>();
        while (btnMatcher.find()) {
            String attrs = btnMatcher.group(1);
            String rawLabel = btnMatcher.group(2);
            Matcher typeMatcher = Pattern.compile("(?i)data-type=[\"']([^\"']+)[\"']").matcher(attrs);
            if (!typeMatcher.find()) continue;
            String type = typeMatcher.group(1).trim();
            if (type.isEmpty()) continue;
            String label = rawLabel != null ? rawLabel.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim() : "";
            if (label.isEmpty()) label = type;
            String key = type.toLowerCase(Locale.US);
            if (!seen.containsKey(key)) {
                seen.put(key, new YanServerOption(type, label, isYanThuyetMinhButton(type, label)));
            }
        }
        options.addAll(seen.values());
        return options;
    }

    public static boolean hasYanListSvThuyetMinh(String watchHtml) {
        List<YanServerOption> buttons = parseYanListSvButtons(watchHtml);
        for (YanServerOption opt : buttons) {
            if (opt.thuyetMinh) return true;
        }
        return false;
    }

    /**
     * Extracts active episode metadata {postId, epKey, sv} from a YanHH3D watch page.
     */
    public static String[] parseYanActiveWatchParams(String watchHtml) {
        String postId = "";
        String epKey = "";
        String sv = "1";
        if (watchHtml == null || watchHtml.isEmpty()) {
            return new String[] { postId, epKey, sv };
        }

        Matcher activeEp = Pattern.compile(
                "(?is)<a[^>]*class=[\"'][^\"']*(?:ssl-item|ep-item)[^\"']*active[^\"']*[\"'][^>]*>")
                .matcher(watchHtml);
        String tag = activeEp.find() ? activeEp.group(0) : watchHtml;

        Matcher pidM = Pattern.compile("(?i)data-post-id=[\"'](\\d+)[\"']").matcher(tag);
        if (pidM.find()) {
            postId = pidM.group(1).trim();
        } else {
            Matcher bodyPid = Pattern.compile("(?i)(?:postid-|data-post-id=[\"']|wc_post_id\"\\s*:\\s*\")(\\d+)").matcher(watchHtml);
            if (bodyPid.find()) postId = bodyPid.group(1).trim();
        }

        Matcher epM = Pattern.compile("(?i)data-ep=[\"']([^\"']+)[\"']").matcher(tag);
        if (epM.find()) {
            epKey = epM.group(1).trim();
        }

        Matcher svM = Pattern.compile("(?i)data-sv=[\"']([^\"']+)[\"']").matcher(tag);
        if (svM.find() && !svM.group(1).trim().isEmpty()) {
            sv = svM.group(1).trim();
        }

        return new String[] { postId, epKey, sv };
    }

    /**
     * Classifies a server tab name into audio category: "TM", "LT", or "VS".
     */
    public static String detectAudioCategory(String serverName) {
        if (serverName == null) return "VS";
        String norm = stripAccents(serverName).toLowerCase(Locale.US);
        if (norm.contains("thuyet minh") || norm.matches(".*\\btm\\b.*")) {
            return "TM";
        }
        if (norm.contains("long tieng") || norm.matches(".*\\blt\\b.*")) {
            return "LT";
        }
        return "VS";
    }

    public static boolean isSameAudioCategory(String serverNameA, String serverNameB) {
        return detectAudioCategory(serverNameA).equals(detectAudioCategory(serverNameB));
    }

    public static boolean isLikelyDeadStreamHost(String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) return false;
        String unwrapped = unwrapDirectM3u8(rawUrl);
        if (isBrokenPlaceholderUrl(unwrapped)) return true;
        String lower = unwrapped.toLowerCase(Locale.US);
        return lower.contains("kkphimplayer7.com");
    }

    public static boolean isLikelyDeadServer(Episode server) {
        if (server == null || server.getServerData() == null || server.getServerData().isEmpty()) {
            return true;
        }
        int checked = 0;
        for (EpisodeItem ep : server.getServerData()) {
            if (ep == null) continue;
            checked++;
            String m3u8 = ep.getLinkM3u8();
            String embed = ep.getLinkEmbed();
            if (isLikelyDeadStreamHost(m3u8) || (!hasText(m3u8) && isLikelyDeadStreamHost(embed))) {
                return true;
            }
            if (checked >= 2) break;
        }
        return false;
    }

    /**
     * Picks the best initial server index, preferring working Thuyết Minh / Lồng Tiếng servers
     * over broken hosts (e.g. v7.kkphimplayer7.com) before falling back to any working server.
     */
    public static int selectPreferredServerIndex(List<Episode> servers) {
        if (servers == null || servers.isEmpty()) return 0;
        int firstAudioIdx = -1;
        int firstHealthyIdx = -1;
        for (int i = 0; i < servers.size(); i++) {
            Episode srv = servers.get(i);
            if (srv == null) continue;
            String audio = detectAudioCategory(srv.getServerName());
            boolean isDubOrVoice = "TM".equals(audio) || "LT".equals(audio);
            boolean dead = isLikelyDeadServer(srv);
            if (isDubOrVoice) {
                if (!dead) return i;
                if (firstAudioIdx < 0) firstAudioIdx = i;
            }
            if (!dead && firstHealthyIdx < 0) {
                firstHealthyIdx = i;
            }
        }
        if (firstAudioIdx >= 0) return firstAudioIdx;
        if (firstHealthyIdx >= 0) return firstHealthyIdx;
        return 0;
    }

    private static boolean hasText(String s) {
        return s != null && !s.trim().isEmpty();
    }

    public static boolean requiresIframeWrapper(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase(Locale.US);
        return lower.contains("streamfree.")
                || lower.contains("starzd.")
                || lower.contains("/tvc?id=")
                || lower.contains("streamc.");
    }

    public static boolean requiresAndroidUserAgentForEmbed(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase(Locale.US);
        return lower.contains("streamfree.")
                || lower.contains("starzd.")
                || lower.contains("tvhayd.pro")
                || lower.contains("streamc.");
    }

    public static String getPlayerRefererForUrl(String url, String movieSlug) {
        String slugLower = movieSlug != null ? movieSlug.toLowerCase(Locale.US) : "";
        if (url != null) {
            String lower = url.toLowerCase(Locale.US);
            if (lower.contains("streamfree.")) {
                if (slugLower.startsWith("hoathinh3d_")) return "https://hoathinh3d.ee/";
                return slugLower.startsWith("hhkungfu_") ? "https://hhkungfu.ee/" : "https://yanhh3d.ee/";
            }
            if (lower.contains("play.tramhh3d.biz") || lower.contains("hlsurl.")
                    || lower.contains("hlshd01.") || lower.contains("hlshd02.")) {
                return "https://play.tramhh3d.biz/";
            }
            if (lower.contains("tramhh3d")) {
                return "https://tramhh3d.biz/";
            }
            if (lower.contains("tutien.")) {
                return "https://tutien.com.vn/";
            }
            if (lower.contains("hh3dhay")) {
                return "https://hh3dhay.shop/";
            }
            if (lower.contains("yanhh3d.you")) {
                return "https://yanhh3d.you/";
            }
            if (lower.contains("hhtm") || lower.contains("streamrpt") || lower.contains("defifa")) {
                if (slugLower.startsWith("hh3dhay_")) return "https://hh3dhay.shop/";
                if (slugLower.startsWith("yanhh3dyou_") || slugLower.startsWith("yanhh3d_")) return "https://yanhh3d.you/";
                return "https://hhtm.shop/";
            }
            if (lower.contains("tvhayd.pro") || lower.contains("starzd")) {
                return "https://tvhayd.pro/";
            }
            if (lower.contains("streamc.")) {
                return slugLower.startsWith("tvhay_") ? "https://tvhay.buzz/" : "https://phim.nguonc.com/";
            }
            if (lower.contains("phimapi.com") || lower.contains("kkphimplayer") || lower.contains("kvp1202")) {
                return slugLower.startsWith("tvhay_") ? "https://tvhay.buzz/" : "https://phimapi.com/";
            }
            if (lower.contains("tvhay") || lower.contains("kvp726.com")) {
                return "https://tvhay.buzz/";
            }
            if (lower.contains("vsmov")) {
                return "https://vsmov.com/";
            }
            if (lower.contains("hoathinh3d")) {
                return "https://hoathinh3d.ee/";
            }
            if (lower.contains("hhkungfu")) {
                return "https://hhkungfu.ee/";
            }
            if (lower.contains("yanhh3d")) {
                return "https://yanhh3d.ee/";
            }
            if (lower.contains("nguonc")) {
                return "https://phim.nguonc.com/";
            }
            if (lower.contains("phimchill")) {
                return "https://phimchill.org/";
            }
        }
        if (slugLower.startsWith("hhkungfu_")) return "https://hhkungfu.ee/";
        if (slugLower.startsWith("hoathinh3d_")) return "https://hoathinh3d.ee/";
        if (slugLower.startsWith("yanhh3dyou_")) return "https://yanhh3d.you/";
        if (slugLower.startsWith("yanhh3d_")) return "https://yanhh3d.ee/";
        if (slugLower.startsWith("hh3dhay_")) return "https://hh3dhay.shop/";
        if (slugLower.startsWith("hhtm_")) return "https://hhtm.shop/";
        if (slugLower.startsWith("tutien_")) return "https://tutien.com.vn/";
        if (slugLower.startsWith("tramhh3d_")) return "https://tramhh3d.biz/";
        if (slugLower.startsWith("tvhay_")) return "https://tvhay.buzz/";
        if (slugLower.startsWith("nguonc_")) return "https://phim.nguonc.com/";
        if (slugLower.startsWith("phimchill_")) return "https://phimchill.org/";
        if (slugLower.startsWith("phimmoi_")) return "https://vsmov.com/";
        return "";
    }

    public static String getPlayerOriginForUrl(String url, String movieSlug) {
        String ref = getPlayerRefererForUrl(url, movieSlug);
        if (ref.endsWith("/")) {
            return ref.substring(0, ref.length() - 1);
        }
        return ref;
    }

    /**
     * Wraps an embed player URL in a black fullscreen iframe document so window.self !== window.top
     * and loadDataWithBaseURL preserves the required Referer origin header.
     */
    public static String buildIframeWrapperHtml(String embedUrl) {
        String safe = embedUrl == null ? "" : embedUrl
                .replace("&", "&amp;")
                .replace("\"", "&quot;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1\">"
                + "<style>html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden;}"
                + "iframe{position:fixed;top:0;left:0;width:100%;height:100%;border:0;background:#000;}</style>"
                + "</head><body><iframe src=\"" + safe + "\" "
                + "allow=\"autoplay; fullscreen; encrypted-media; picture-in-picture\" "
                + "allowfullscreen=\"true\" webkitallowfullscreen=\"true\" referrerpolicy=\"origin\"></iframe>"
                + "</body></html>";
    }

    /**
     * Extracts the playable M3U8 URL from streamvsmov.com / PhimMoi player HTML.
     */
    public static String extractStreamVsMovM3u8(String html) {
        if (html == null || html.isEmpty()) return null;

        boolean signedExplicitlyDisabled = Pattern.compile("(?i)enableSignedUrl\\s*:\\s*false").matcher(html).find();
        String signedUrl = null;
        Matcher mSigned = Pattern.compile("signedMasterUrl\\s*:\\s*[\"']([^\"']+\\.m3u8[^\"']*)[\"']").matcher(html);
        if (mSigned.find()) {
            String candidate = normalizeUrl(mSigned.group(1));
            if (!candidate.isEmpty()) {
                signedUrl = candidate;
            }
        }

        String constructedUrl = null;
        Matcher mBase = Pattern.compile("baseUrl\\s*=\\s*[\"']([^\"']+)[\"']").matcher(html);
        Matcher mHash = Pattern.compile("videoHash\\s*=\\s*[\"']([^\"']+)[\"']").matcher(html);
        if (mBase.find() && mHash.find()) {
            String base = normalizeUrl(mBase.group(1)).replaceAll("/+$", "");
            String hash = mHash.group(1).trim();
            if (!base.isEmpty() && !hash.isEmpty()) {
                constructedUrl = base + "/stream/" + hash + "/master.m3u8";
            }
        }

        if (!signedExplicitlyDisabled && signedUrl != null) {
            return signedUrl;
        }
        if (constructedUrl != null) {
            return constructedUrl;
        }
        if (signedUrl != null) {
            return signedUrl;
        }

        Matcher mM3u8 = Pattern.compile("(?i)https?://[^\"'\\s<>]+\\.m3u8[^\"'\\s<>]*").matcher(html);
        while (mM3u8.find()) {
            String candidate = normalizeUrl(mM3u8.group(0));
            if (isDirectPlayableStream(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    public static final Pattern TVHAY_MOVIE_SLUG_PATTERN = Pattern.compile(
            "(?i)<a[^>]+href=[\"'](?:https?://[^/\"']+)?/phim/([^\"'#?]+)(?:[?#][^\"']*)?[\"']");
    public static final Pattern TVHAY_WATCH_LINK_PATTERN = Pattern.compile(
            "(?i)<a[^>]+href=[\"'](?:https?://[^/\"']+)?((?:/xem|/xem-phim)/[^\"'#?]+)(?:[?#][^\"']*)?[\"']");
    public static final Pattern TVHAY_EPISODE_LINK_PATTERN = Pattern.compile(
            "(?i)<a[^>]+href=[\"'](?:https?://[^/\"']+)?((?:/xem|/xem-phim)/[^\"'#]+)[\"'][^>]*>([\\s\\S]*?)</a>");

    public static String extractTvHayWatchUrl(String html, String origin, String fallbackSlug) {
        String safeOrigin = origin != null ? origin : "https://tvhay.buzz";
        if (html != null && !html.isEmpty()) {
            Matcher wm = TVHAY_WATCH_LINK_PATTERN.matcher(html);
            if (wm.find()) {
                return safeOrigin + wm.group(1).trim();
            }
        }
        return safeOrigin + "/xem/" + fallbackSlug + "/tap-1";
    }

    public static boolean isHlsStreamUrl(String url) {
        if (url == null || url.trim().isEmpty()) return false;
        String lower = url.toLowerCase(Locale.US);
        if (lower.contains(".mp4") || lower.contains(".mkv")
                || lower.contains(".webm") || lower.contains(".avi")
                || lower.contains(".flv") || lower.contains(".mov")) {
            return false;
        }
        return lower.contains(".m3u8")
                || lower.contains("m3u8")
                || lower.contains("stream-plain")
                || lower.contains("/hls/")
                || lower.endsWith("/stream")
                || lower.contains("/stream?")
                || lower.contains("master.txt")
                || lower.contains("index.txt");
    }

    public static boolean shouldBypassPngTsProbe(String url) {
        if (url == null || url.trim().isEmpty()) return false;
        String lower = url.toLowerCase(Locale.US);
        return lower.contains(".m3u8")
                || lower.contains(".mp4")
                || lower.contains(".mkv")
                || lower.contains(".webm")
                || lower.contains(".m4s")
                || lower.contains(".vtt")
                || lower.contains(".srt")
                || lower.contains(".key")
                || lower.contains("stream-plain")
                || lower.endsWith("/stream")
                || lower.contains("/stream?");
    }

    public static boolean isSameOrSubdomainHost(String urlA, String urlB) {
        String hostA = extractHostFromUrl(urlA);
        String hostB = extractHostFromUrl(urlB);
        if (hostA.isEmpty() || hostB.isEmpty()) return false;
        if (hostA.equals(hostB)) return true;
        return hostA.endsWith("." + hostB) || hostB.endsWith("." + hostA);
    }

    private static String extractHostFromUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) return "";
        try {
            java.net.URI uri = new java.net.URI(rawUrl.trim());
            String host = uri.getHost();
            return host != null ? host.toLowerCase(Locale.US) : "";
        } catch (Exception ignored) {
            return "";
        }
    }
}
