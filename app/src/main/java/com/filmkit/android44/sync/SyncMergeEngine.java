package com.filmkit.android44.sync;

import com.filmkit.android44.model.WatchHistoryItem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Deterministic Last-Write-Wins (LWW) + tombstone merge engine for multi-device watch history
 * and favorites synchronization. Ensures devices never silently overwrite newer watch progress
 * or resurrect explicitly deleted items.
 */
public final class SyncMergeEngine {
    public static final int MAX_HISTORY_ITEMS = 200;
    public static final int MAX_FAVORITE_ITEMS = 300;
    public static final long TOMBSTONE_TTL_MS = 90L * 24L * 60L * 60L * 1000L;

    private SyncMergeEngine() {
    }

    public static SyncSnapshot merge(SyncSnapshot local, SyncSnapshot remote, long nowMs) {
        SyncSnapshot safeLocal = local != null ? local : new SyncSnapshot();
        SyncSnapshot safeRemote = remote != null ? remote : new SyncSnapshot();

        SyncSnapshot merged = new SyncSnapshot();
        merged.schemaVersion = SyncSnapshot.CURRENT_SCHEMA_VERSION;
        merged.exportedAt = nowMs;
        merged.accountName = !safeLocal.accountName.isEmpty() ? safeLocal.accountName : safeRemote.accountName;
        merged.profileName = !safeLocal.profileName.isEmpty()
                ? SyncSnapshot.normalizeProfileName(safeLocal.profileName)
                : SyncSnapshot.normalizeProfileName(safeRemote.profileName);

        long minTombstoneTime = nowMs > TOMBSTONE_TTL_MS ? (nowMs - TOMBSTONE_TTL_MS) : 0L;

        // 1. Merge history tombstones
        Map<String, Long> mergedDeletedHistory = mergeTombstones(
                safeLocal.deletedHistory, safeRemote.deletedHistory, minTombstoneTime);

        // 2. Merge watch history by slug (newest updatedAt wins; tie-breaker favors higher positionMs)
        Map<String, WatchHistoryItem> historyBySlug = new LinkedHashMap<>();
        ingestHistory(historyBySlug, safeRemote.history);
        ingestHistory(historyBySlug, safeLocal.history);

        List<WatchHistoryItem> finalHistory = new ArrayList<>();
        for (Map.Entry<String, WatchHistoryItem> entry : historyBySlug.entrySet()) {
            String slug = entry.getKey();
            WatchHistoryItem item = entry.getValue();
            Long deletedAt = mergedDeletedHistory.get(slug);
            if (deletedAt != null && deletedAt >= item.getUpdatedAt()) {
                continue;
            }
            if (deletedAt != null && item.getUpdatedAt() > deletedAt) {
                mergedDeletedHistory.remove(slug);
            }
            finalHistory.add(item);
        }

        Collections.sort(finalHistory, new Comparator<WatchHistoryItem>() {
            @Override
            public int compare(WatchHistoryItem a, WatchHistoryItem b) {
                int cmp = Long.compare(b.getUpdatedAt(), a.getUpdatedAt());
                if (cmp != 0) return cmp;
                return safeStr(a.getSlug()).compareTo(safeStr(b.getSlug()));
            }
        });
        if (finalHistory.size() > MAX_HISTORY_ITEMS) {
            finalHistory = new ArrayList<>(finalHistory.subList(0, MAX_HISTORY_ITEMS));
        }

        // 3. Merge favorite tombstones
        Map<String, Long> mergedDeletedFavorites = mergeTombstones(
                safeLocal.deletedFavorites, safeRemote.deletedFavorites, minTombstoneTime);

        // 4. Merge favorites by slug
        Map<String, SyncSnapshot.FavoriteEntry> favoritesBySlug = new LinkedHashMap<>();
        ingestFavorites(favoritesBySlug, safeRemote.favorites);
        ingestFavorites(favoritesBySlug, safeLocal.favorites);

        List<SyncSnapshot.FavoriteEntry> finalFavorites = new ArrayList<>();
        for (Map.Entry<String, SyncSnapshot.FavoriteEntry> entry : favoritesBySlug.entrySet()) {
            String slug = entry.getKey();
            SyncSnapshot.FavoriteEntry fav = entry.getValue();
            Long deletedAt = mergedDeletedFavorites.get(slug);
            if (deletedAt != null && deletedAt >= fav.createdAt) {
                continue;
            }
            if (deletedAt != null && fav.createdAt > deletedAt) {
                mergedDeletedFavorites.remove(slug);
            }
            finalFavorites.add(fav);
        }

        Collections.sort(finalFavorites, new Comparator<SyncSnapshot.FavoriteEntry>() {
            @Override
            public int compare(SyncSnapshot.FavoriteEntry a, SyncSnapshot.FavoriteEntry b) {
                int cmp = Long.compare(b.createdAt, a.createdAt);
                if (cmp != 0) return cmp;
                return safeStr(a.slug).compareTo(safeStr(b.slug));
            }
        });
        if (finalFavorites.size() > MAX_FAVORITE_ITEMS) {
            finalFavorites = new ArrayList<>(finalFavorites.subList(0, MAX_FAVORITE_ITEMS));
        }

        merged.history = finalHistory;
        merged.favorites = finalFavorites;
        merged.deletedHistory = mergedDeletedHistory;
        merged.deletedFavorites = mergedDeletedFavorites;
        merged.watchedEpisodes = mergeWatchedEpisodes(safeLocal.watchedEpisodes, safeRemote.watchedEpisodes);
        return merged;
    }

    public static boolean hasMeaningfulDifference(SyncSnapshot a, SyncSnapshot b) {
        if (a == null && b == null) return false;
        if (a == null || b == null) return true;

        List<WatchHistoryItem> ha = a.history != null ? a.history : Collections.<WatchHistoryItem>emptyList();
        List<WatchHistoryItem> hb = b.history != null ? b.history : Collections.<WatchHistoryItem>emptyList();
        if (ha.size() != hb.size()) return true;
        for (int i = 0; i < ha.size(); i++) {
            WatchHistoryItem ia = ha.get(i);
            WatchHistoryItem ib = hb.get(i);
            if (!safeStr(ia.getSlug()).equals(safeStr(ib.getSlug()))
                    || !safeStr(ia.getEpisodeSlug()).equals(safeStr(ib.getEpisodeSlug()))
                    || !safeStr(ia.getEpisodeName()).equals(safeStr(ib.getEpisodeName()))
                    || ia.getPositionMs() != ib.getPositionMs()
                    || ia.getDurationMs() != ib.getDurationMs()
                    || ia.getUpdatedAt() != ib.getUpdatedAt()) {
                return true;
            }
        }

        List<SyncSnapshot.FavoriteEntry> fa = a.favorites != null ? a.favorites : Collections.<SyncSnapshot.FavoriteEntry>emptyList();
        List<SyncSnapshot.FavoriteEntry> fb = b.favorites != null ? b.favorites : Collections.<SyncSnapshot.FavoriteEntry>emptyList();
        if (fa.size() != fb.size()) return true;
        for (int i = 0; i < fa.size(); i++) {
            SyncSnapshot.FavoriteEntry ea = fa.get(i);
            SyncSnapshot.FavoriteEntry eb = fb.get(i);
            if (!safeStr(ea.slug).equals(safeStr(eb.slug)) || ea.createdAt != eb.createdAt) {
                return true;
            }
        }

        if (!sameMap(a.deletedHistory, b.deletedHistory)) return true;
        if (!sameMap(a.deletedFavorites, b.deletedFavorites)) return true;
        return !sameWatchedMap(a.watchedEpisodes, b.watchedEpisodes);
    }

    private static void ingestHistory(Map<String, WatchHistoryItem> target, List<WatchHistoryItem> items) {
        if (items == null) return;
        for (WatchHistoryItem raw : items) {
            if (raw == null || safeStr(raw.getSlug()).isEmpty()) continue;
            String slug = raw.getSlug().trim();
            WatchHistoryItem candidate = SyncSnapshot.copyHistory(raw, false);
            WatchHistoryItem existing = target.get(slug);
            if (existing == null || isNewerHistory(candidate, existing)) {
                target.put(slug, candidate);
            }
        }
    }

    private static boolean isNewerHistory(WatchHistoryItem candidate, WatchHistoryItem existing) {
        if (candidate.getUpdatedAt() != existing.getUpdatedAt()) {
            return candidate.getUpdatedAt() > existing.getUpdatedAt();
        }
        if (candidate.getPositionMs() != existing.getPositionMs()) {
            return candidate.getPositionMs() > existing.getPositionMs();
        }
        return !safeStr(candidate.getEpisodeSlug()).isEmpty() && safeStr(existing.getEpisodeSlug()).isEmpty();
    }

    private static void ingestFavorites(Map<String, SyncSnapshot.FavoriteEntry> target,
                                        List<SyncSnapshot.FavoriteEntry> items) {
        if (items == null) return;
        for (SyncSnapshot.FavoriteEntry raw : items) {
            if (raw == null || safeStr(raw.slug).isEmpty()) continue;
            String slug = raw.slug.trim();
            SyncSnapshot.FavoriteEntry existing = target.get(slug);
            if (existing == null || raw.createdAt > existing.createdAt) {
                target.put(slug, new SyncSnapshot.FavoriteEntry(
                        slug,
                        safeStr(raw.name),
                        safeStr(raw.originName),
                        safeStr(raw.posterUrl),
                        raw.year,
                        safeStr(raw.episodeCurrent),
                        raw.createdAt
                ));
            }
        }
    }

    private static Map<String, Long> mergeTombstones(Map<String, Long> mapA, Map<String, Long> mapB, long minTimeMs) {
        Map<String, Long> out = new LinkedHashMap<>();
        ingestTombstones(out, mapA, minTimeMs);
        ingestTombstones(out, mapB, minTimeMs);
        return out;
    }

    private static void ingestTombstones(Map<String, Long> out, Map<String, Long> src, long minTimeMs) {
        if (src == null) return;
        for (Map.Entry<String, Long> entry : src.entrySet()) {
            String key = safeStr(entry.getKey());
            Long ts = entry.getValue();
            if (key.isEmpty() || ts == null || ts < minTimeMs) continue;
            Long prev = out.get(key);
            if (prev == null || ts > prev) {
                out.put(key, ts);
            }
        }
    }

    private static boolean sameMap(Map<String, Long> a, Map<String, Long> b) {
        Map<String, Long> sa = a != null ? a : Collections.<String, Long>emptyMap();
        Map<String, Long> sb = b != null ? b : Collections.<String, Long>emptyMap();
        if (sa.size() != sb.size()) return false;
        for (Map.Entry<String, Long> entry : sa.entrySet()) {
            Long other = sb.get(entry.getKey());
            if (other == null || !other.equals(entry.getValue())) {
                return false;
            }
        }
        return true;
    }

    private static Map<String, List<String>> mergeWatchedEpisodes(
            Map<String, List<String>> mapA, Map<String, List<String>> mapB) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        ingestWatchedEpisodes(out, mapA);
        ingestWatchedEpisodes(out, mapB);
        for (List<String> list : out.values()) {
            Collections.sort(list);
        }
        return out;
    }

    private static void ingestWatchedEpisodes(Map<String, List<String>> out, Map<String, List<String>> src) {
        if (src == null) return;
        for (Map.Entry<String, List<String>> entry : src.entrySet()) {
            String movieSlug = safeStr(entry.getKey());
            List<String> eps = entry.getValue();
            if (movieSlug.isEmpty() || eps == null || eps.isEmpty()) continue;
            List<String> target = out.get(movieSlug);
            if (target == null) {
                target = new ArrayList<>();
                out.put(movieSlug, target);
            }
            for (String ep : eps) {
                String cleanEp = safeStr(ep);
                if (!cleanEp.isEmpty() && !target.contains(cleanEp) && target.size() < 500) {
                    target.add(cleanEp);
                }
            }
        }
    }

    private static boolean sameWatchedMap(Map<String, List<String>> a, Map<String, List<String>> b) {
        Map<String, List<String>> sa = a != null ? a : Collections.<String, List<String>>emptyMap();
        Map<String, List<String>> sb = b != null ? b : Collections.<String, List<String>>emptyMap();
        if (sa.size() != sb.size()) return false;
        for (Map.Entry<String, List<String>> entry : sa.entrySet()) {
            List<String> listA = entry.getValue();
            List<String> listB = sb.get(entry.getKey());
            if (listA == null && listB == null) continue;
            if (listA == null || listB == null || listA.size() != listB.size()) return false;
            List<String> sortedA = new ArrayList<>(listA);
            List<String> sortedB = new ArrayList<>(listB);
            Collections.sort(sortedA);
            Collections.sort(sortedB);
            if (!sortedA.equals(sortedB)) return false;
        }
        return true;
    }

    private static String safeStr(String s) {
        return s != null ? s.trim() : "";
    }
}
