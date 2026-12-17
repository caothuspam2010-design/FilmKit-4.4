package com.filmkit.android44.sync;

import com.filmkit.android44.model.WatchHistoryItem;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SyncMergeEngineTest {

    @Test
    public void merge_combinesMultiDeviceProgressAndRespectsTombstones() {
        long now = 1_700_000_000_000L;

        // Device A (TV): watched Tien Nghich Ep 10 @ t=1000, Gia Thien Ep 5 @ t=1500, Conan @ t=1200
        SyncSnapshot tv = new SyncSnapshot();
        tv.accountName = "tester";
        tv.profileName = "default";
        tv.history.add(makeHistory("yanhh3dyou_tien-nghich", "Tiên Nghịch", "Tập 10", "tap-10", 600_000L, 1_200_000L, now - 5000));
        tv.history.add(makeHistory("yanhh3dyou_gia-thien", "Già Thiên", "Tập 5", "tap-5", 420_000L, 1_200_000L, now - 3000));
        tv.history.add(makeHistory("conan", "Thám Tử Lừng Danh Conan", "Tập 1", "tap-1", 100_000L, 1_400_000L, now - 4000));
        // Re-watched Dau Pha after it was deleted earlier on phone
        tv.history.add(makeHistory("dau-pha", "Đấu Phá", "Tập 20", "tap-20", 300_000L, 1_200_000L, now - 1000));

        // Device B (Phone): watched Tien Nghich Ep 11 @ newer time, deleted Conan @ newer time, deleted Dau Pha earlier
        SyncSnapshot phone = new SyncSnapshot();
        phone.accountName = "tester";
        phone.profileName = "default";
        phone.history.add(makeHistory("yanhh3dyou_tien-nghich", "Tiên Nghịch", "Tập 11", "tap-11", 250_000L, 1_200_000L, now - 2000));
        phone.deletedHistory.put("conan", now - 2500);
        phone.deletedHistory.put("dau-pha", now - 3500);

        SyncSnapshot merged = SyncMergeEngine.merge(tv, phone, now);

        // Expect 3 items sorted newest first: dau-pha (now-1000), tien-nghich Ep 11 (now-2000), gia-thien (now-3000)
        // Conan must be deleted (tombstone now-2500 > watch now-4000)
        assertEquals(3, merged.history.size());
        assertEquals("dau-pha", merged.history.get(0).getSlug());
        assertEquals("yanhh3dyou_tien-nghich", merged.history.get(1).getSlug());
        assertEquals("Tập 11", merged.history.get(1).getEpisodeName());
        assertEquals(250_000L, merged.history.get(1).getPositionMs());
        assertEquals("yanhh3dyou_gia-thien", merged.history.get(2).getSlug());

        assertTrue(merged.deletedHistory.containsKey("conan"));
        assertFalse(merged.deletedHistory.containsKey("dau-pha"));
    }

    @Test
    public void merge_favoritesAndJsonRoundTrip_sanitizeExpiringUrlsAndDetectDiff() {
        long now = 1_700_000_000_000L;

        SyncSnapshot local = new SyncSnapshot();
        local.accountName = "tester";
        local.history.add(makeHistoryWithUrl("yanhh3dyou_tn", "Tiên Nghịch", "Tập 1",
                "https://scontent-sin2-9-xx.streamrpt2.site/o2/v/test.m3u8/stream", now - 1000));
        local.history.add(makeHistoryWithUrl("phim_stable", "Phim Ổn Định", "Tập 2",
                "https://s3.phim1280.tv/2025/master.m3u8", now - 2000));
        local.favorites.add(new SyncSnapshot.FavoriteEntry("fav-1", "Phim 1", "", "", 2025, "Full", now - 1000));
        local.favorites.add(new SyncSnapshot.FavoriteEntry("fav-del", "Phim Bị Xóa", "", "", 2025, "Full", now - 5000));

        SyncSnapshot remote = new SyncSnapshot();
        remote.deletedFavorites.put("fav-del", now - 2000);
        remote.favorites.add(new SyncSnapshot.FavoriteEntry("fav-2", "Phim 2", "", "", 2025, "Tập 8", now - 500));

        SyncSnapshot merged = SyncMergeEngine.merge(local, remote, now);
        assertEquals(2, merged.favorites.size());
        assertEquals("fav-2", merged.favorites.get(0).slug);
        assertEquals("fav-1", merged.favorites.get(1).slug);

        String json = SyncSnapshot.toJson(merged);
        SyncSnapshot restored = SyncSnapshot.fromJson(json);
        assertEquals(2, restored.history.size());
        assertEquals("", restored.history.get(0).getM3u8Url());
        assertEquals("https://s3.phim1280.tv/2025/master.m3u8", restored.history.get(1).getM3u8Url());

        // Same logical data with different exportedAt should report no meaningful diff
        restored.exportedAt = now + 99_999L;
        assertFalse(SyncMergeEngine.hasMeaningfulDifference(merged, restored));

        restored.history.get(0).setPositionMs(999_000L);
        assertTrue(SyncMergeEngine.hasMeaningfulDifference(merged, restored));
    }

    @Test
    public void merge_unionsWatchedEpisodesAcrossDevices() {
        long now = 1_700_000_000_000L;
        SyncSnapshot tv = new SyncSnapshot();
        tv.watchedEpisodes.put("yanhh3dyou_muc-than-ky", java.util.Arrays.asList("tap-1", "tap-2"));

        SyncSnapshot phone = new SyncSnapshot();
        phone.watchedEpisodes.put("yanhh3dyou_muc-than-ky", java.util.Arrays.asList("tap-2", "tap-3"));
        phone.watchedEpisodes.put("phim_other", java.util.Collections.singletonList("tap-1"));

        SyncSnapshot merged = SyncMergeEngine.merge(tv, phone, now);
        assertEquals(2, merged.watchedEpisodes.size());
        assertEquals(java.util.Arrays.asList("tap-1", "tap-2", "tap-3"),
                merged.watchedEpisodes.get("yanhh3dyou_muc-than-ky"));
        assertTrue(SyncMergeEngine.hasMeaningfulDifference(tv, merged));
    }

    private static WatchHistoryItem makeHistory(String slug, String name, String epName, String epSlug,
                                                long posMs, long durMs, long updatedAt) {
        WatchHistoryItem item = new WatchHistoryItem(slug, name, "https://img.example/p.jpg",
                epName, epSlug, "", posMs, durMs);
        item.setUpdatedAt(updatedAt);
        return item;
    }

    private static WatchHistoryItem makeHistoryWithUrl(String slug, String name, String epName,
                                                       String m3u8Url, long updatedAt) {
        WatchHistoryItem item = new WatchHistoryItem(slug, name, "", epName, "tap-1", m3u8Url, 60_000L, 120_000L);
        item.setUpdatedAt(updatedAt);
        return item;
    }
}
