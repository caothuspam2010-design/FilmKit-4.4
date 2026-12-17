package com.filmkit.android44.network;

import com.filmkit.android44.model.MovieItem;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class UnifiedSearchCoordinatorTest {

    @Test
    public void buildBatchResult_tagsSourcesDeduplicatesAndRanksExactMatchesFirst() {
        MovieItem m1 = makeMovie("phim-muc-than-ky-2", "Mục Thần Ký Ngoại Truyện", "HD", 2024);
        MovieItem m2 = makeMovie("yanhh3dyou_muc-than-ky", "Mục Thần Ký", "4K", 2025);
        MovieItem m2Dup = makeMovie("yanhh3dyou_muc-than-ky", "Mục Thần Ký", "4K", 2025);
        MovieItem m3 = makeMovie("tutien_dau-pha", "Đấu Phá Thương Khung", "FullHD", 2023);

        Map<String, List<MovieItem>> bySource = new LinkedHashMap<>();
        bySource.put("PhimAPI", UnifiedSearchCoordinator.tagSourceItems(Arrays.asList(m1, m3), "PhimAPI"));
        bySource.put("YanHH3D", UnifiedSearchCoordinator.tagSourceItems(Arrays.asList(m2, m2Dup), "YanHH3D"));

        UnifiedSearchCoordinator.SearchBatchResult res =
                UnifiedSearchCoordinator.buildBatchResult("muc than ky", bySource, 8, 8, true);

        assertEquals(3, res.movies.size());
        // Exact accent-insensitive match "Mục Thần Ký" must rank first!
        assertEquals("yanhh3dyou_muc-than-ky", res.movies.get(0).getSlug());
        assertTrue(res.movies.get(0).getQuality().startsWith("YanHH3D • "));
        assertEquals("phim-muc-than-ky-2", res.movies.get(1).getSlug());
        assertTrue(res.summary.contains("3 phim"));
        assertTrue(res.summary.contains("PhimAPI"));
        assertTrue(res.summary.contains("YanHH3D"));
    }

    @Test
    public void normalizeForMatch_handlesVietnameseDiacriticsAndSpecialChars() {
        assertEquals("muc than ky", UnifiedSearchCoordinator.normalizeForMatch("Mục Thần Ký!!"));
        assertEquals("dau pha thuong khung", UnifiedSearchCoordinator.normalizeForMatch("Đấu Phá Thương Khung"));
    }

    private static MovieItem makeMovie(String slug, String name, String quality, int year) {
        MovieItem m = new MovieItem();
        m.setSlug(slug);
        m.setName(name);
        m.setQuality(quality);
        m.setYear(year);
        return m;
    }
}
