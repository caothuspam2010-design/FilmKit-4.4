package com.filmkit.android44.sync;

import com.filmkit.android44.model.MovieItem;
import com.filmkit.android44.model.WatchHistoryItem;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Serializable cloud backup snapshot containing watch history, favorites,
 * and deletion tombstones for conflict-free multi-device sync.
 */
public final class SyncSnapshot {
    public static final int CURRENT_SCHEMA_VERSION = 1;

    private static final Gson GSON = new GsonBuilder()
            .disableHtmlEscaping()
            .create();

    public static final class FavoriteEntry {
        @SerializedName("slug")
        public String slug;

        @SerializedName("name")
        public String name;

        @SerializedName("originName")
        public String originName;

        @SerializedName("posterUrl")
        public String posterUrl;

        @SerializedName("year")
        public int year;

        @SerializedName("episodeCurrent")
        public String episodeCurrent;

        @SerializedName("createdAt")
        public long createdAt;

        public FavoriteEntry() {
        }

        public FavoriteEntry(String slug, String name, String originName, String posterUrl,
                             int year, String episodeCurrent, long createdAt) {
            this.slug = slug;
            this.name = name;
            this.originName = originName;
            this.posterUrl = posterUrl;
            this.year = year;
            this.episodeCurrent = episodeCurrent;
            this.createdAt = createdAt;
        }

        public static FavoriteEntry fromMovieItem(MovieItem item, long createdAt) {
            return new FavoriteEntry(
                    safe(item.getSlug()),
                    safe(item.getName()),
                    safe(item.getOriginName()),
                    safe(item.getPosterUrl()),
                    item.getYear(),
                    safe(item.getEpisodeCurrent()),
                    createdAt
            );
        }

        public MovieItem toMovieItem() {
            MovieItem item = new MovieItem();
            item.setSlug(safe(slug));
            item.setName(safe(name));
            item.setOriginName(safe(originName));
            item.setPosterUrl(safe(posterUrl));
            item.setYear(year);
            item.setEpisodeCurrent(safe(episodeCurrent));
            return item;
        }
    }

    @SerializedName("schemaVersion")
    public int schemaVersion = CURRENT_SCHEMA_VERSION;

    @SerializedName("exportedAt")
    public long exportedAt;

    @SerializedName("accountName")
    public String accountName = "";

    @SerializedName("profileName")
    public String profileName = "default";

    @SerializedName("history")
    public List<WatchHistoryItem> history = new ArrayList<>();

    @SerializedName("favorites")
    public List<FavoriteEntry> favorites = new ArrayList<>();

    @SerializedName("deletedHistory")
    public Map<String, Long> deletedHistory = new LinkedHashMap<>();

    @SerializedName("deletedFavorites")
    public Map<String, Long> deletedFavorites = new LinkedHashMap<>();

    @SerializedName("watchedEpisodes")
    public Map<String, List<String>> watchedEpisodes = new LinkedHashMap<>();

    public SyncSnapshot() {
    }

    public static String toJson(SyncSnapshot snapshot) {
        if (snapshot == null) {
            return "{}";
        }
        SyncSnapshot clean = new SyncSnapshot();
        clean.schemaVersion = CURRENT_SCHEMA_VERSION;
        clean.exportedAt = snapshot.exportedAt;
        clean.accountName = safe(snapshot.accountName);
        clean.profileName = normalizeProfileName(snapshot.profileName);
        if (snapshot.history != null) {
            for (WatchHistoryItem item : snapshot.history) {
                if (item == null || safe(item.getSlug()).isEmpty()) {
                    continue;
                }
                WatchHistoryItem copy = copyHistory(item, true);
                clean.history.add(copy);
            }
        }
        if (snapshot.favorites != null) {
            for (FavoriteEntry fav : snapshot.favorites) {
                if (fav == null || safe(fav.slug).isEmpty()) {
                    continue;
                }
                clean.favorites.add(new FavoriteEntry(
                        safe(fav.slug),
                        safe(fav.name),
                        safe(fav.originName),
                        safe(fav.posterUrl),
                        fav.year,
                        safe(fav.episodeCurrent),
                        fav.createdAt
                ));
            }
        }
        if (snapshot.deletedHistory != null) {
            clean.deletedHistory.putAll(snapshot.deletedHistory);
        }
        if (snapshot.deletedFavorites != null) {
            clean.deletedFavorites.putAll(snapshot.deletedFavorites);
        }
        if (snapshot.watchedEpisodes != null) {
            for (Map.Entry<String, List<String>> entry : snapshot.watchedEpisodes.entrySet()) {
                String mSlug = safe(entry.getKey());
                List<String> eps = entry.getValue();
                if (mSlug.isEmpty() || eps == null || eps.isEmpty()) continue;
                List<String> cleanEps = new ArrayList<>();
                for (String ep : eps) {
                    String ce = safe(ep);
                    if (!ce.isEmpty() && !cleanEps.contains(ce)) {
                        cleanEps.add(ce);
                    }
                }
                if (!cleanEps.isEmpty()) {
                    clean.watchedEpisodes.put(mSlug, cleanEps);
                }
            }
        }
        return GSON.toJson(clean);
    }

    public static SyncSnapshot fromJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new SyncSnapshot();
        }
        try {
            SyncSnapshot parsed = GSON.fromJson(json.trim(), SyncSnapshot.class);
            if (parsed == null) {
                return new SyncSnapshot();
            }
            if (parsed.history == null) parsed.history = new ArrayList<>();
            if (parsed.favorites == null) parsed.favorites = new ArrayList<>();
            if (parsed.deletedHistory == null) parsed.deletedHistory = new LinkedHashMap<>();
            if (parsed.deletedFavorites == null) parsed.deletedFavorites = new LinkedHashMap<>();
            if (parsed.watchedEpisodes == null) parsed.watchedEpisodes = new LinkedHashMap<>();
            parsed.accountName = safe(parsed.accountName);
            parsed.profileName = normalizeProfileName(parsed.profileName);
            return parsed;
        } catch (Exception ignored) {
            return new SyncSnapshot();
        }
    }

    public static WatchHistoryItem copyHistory(WatchHistoryItem src, boolean sanitizeStreamUrl) {
        WatchHistoryItem copy = new WatchHistoryItem();
        copy.setSlug(safe(src.getSlug()));
        copy.setMovieName(safe(src.getMovieName()));
        copy.setPosterUrl(safe(src.getPosterUrl()));
        copy.setEpisodeName(safe(src.getEpisodeName()));
        copy.setEpisodeSlug(safe(src.getEpisodeSlug()));
        copy.setM3u8Url(sanitizeStreamUrl ? sanitizeStreamUrlForCloud(src.getM3u8Url()) : safe(src.getM3u8Url()));
        copy.setPositionMs(Math.max(0L, src.getPositionMs()));
        copy.setDurationMs(Math.max(0L, src.getDurationMs()));
        copy.setUpdatedAt(Math.max(0L, src.getUpdatedAt()));
        return copy;
    }

    /**
     * Strips short-lived/IP-bound signed stream URLs before uploading to cloud so
     * another device resolves a fresh playable stream instead of hitting 403/expired links.
     */
    public static String sanitizeStreamUrlForCloud(String url) {
        String clean = safe(url);
        if (clean.isEmpty()) return "";
        String lower = clean.toLowerCase(Locale.US);
        if (lower.contains("streamrpt")
                || lower.contains("fbcdn.net")
                || lower.contains("tiktokcdn.com")
                || lower.contains("hlsurl")
                || lower.contains("hlshd01")
                || lower.contains("hlshd02")
                || lower.contains("vkuser.net")
                || lower.contains("okcdn.ru")
                || lower.contains("streamvsmov")
                || lower.contains("x-expires=")
                || lower.contains("expires=")) {
            return "";
        }
        return clean;
    }

    public static String normalizeProfileName(String raw) {
        if (raw == null) return "default";
        String cleaned = raw.trim().toLowerCase(Locale.US).replaceAll("[^a-z0-9_-]", "");
        if (cleaned.isEmpty()) return "default";
        if (cleaned.length() > 32) {
            cleaned = cleaned.substring(0, 32);
        }
        return cleaned;
    }

    private static String safe(String value) {
        return value != null ? value.trim() : "";
    }
}
