package com.filmkit.android44.network;

import com.filmkit.android44.model.MovieDetailResponse;
import com.filmkit.android44.model.MovieItem;
import com.filmkit.android44.model.VideoQuality;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class NewSourcesParserTest {

    @Test
    public void hhtmClient_parsesBothCheckLinkJsAndDataSrcButtons() {
        String yanYouHtml = "<div id=\"list_sv\">"
                + "<a href=\"javascript:void(0)\" class=\"btn btn3dsv\" id=\"sv_LINK1\" name=\"LINK1\" "
                + "data-src=\"https://scontent-sin2-9-xx.streamrpt2.site/o2/v/test1.m3u8\">1080</a>"
                + "<a href=\"javascript:void(0)\" class=\"btn btn3dsv\" id=\"sv_LINK5\" name=\"LINK5\" "
                + "data-src=\"https://scontent-sin2-9-xx.streamrpt2.site/o2/v/test4k.m3u8\">4K</a>"
                + "</div>";
        List<VideoQuality> yanQualities = HHTMClient.parseWatchQualitiesFromHtml(yanYouHtml, "https://yanhh3d.you");
        assertEquals(2, yanQualities.size());
        assertEquals("1080", yanQualities.get(0).getName());
        assertEquals("https://scontent-sin2-9-xx.streamrpt2.site/o2/v/test1.m3u8", yanQualities.get(0).getCheckUrl());
        assertEquals("4K", yanQualities.get(1).getName());

        String hayHtml = "<div id=\"list_sv\">"
                + "<a href=\"javascript:void(0)\" class=\"btn btn3dsv\" id=\"sv_LINK2\" name=\"LINK2\">1080</a>"
                + "</div>"
                + "<script>var $checkLink2 = \"https://scontent-sin2-9-xx.streamrpt2.site/o2/v/hay.m3u8\";</script>";
        List<VideoQuality> hayQualities = HHTMClient.parseWatchQualitiesFromHtml(hayHtml, "https://hh3dhay.shop");
        assertEquals(1, hayQualities.size());
        assertEquals("1080", hayQualities.get(0).getName());
        assertEquals("https://scontent-sin2-9-xx.streamrpt2.site/o2/v/hay.m3u8", hayQualities.get(0).getCheckUrl());
    }

    @Test
    public void tuTienClient_parsesListSearchAndDetailWithWorkingM3u8Url2() {
        String listJson = "[{\"id\":46,\"title\":\"Tiên Nghịch\",\"slug\":\"tien-nghich\","
                + "\"thumbnailUrl1\":\"/thumbnail/a27/poster.jpg\",\"episodeCount\":169,"
                + "\"genre\":\"Cổ Trang,Tiên Hiệp\",\"year\":\"2023\",\"complete\":0,"
                + "\"episode\":{\"episodeNumber\":169}}]";
        List<MovieItem> items = TuTienClient.parseMovieListJson(listJson);
        assertEquals(1, items.size());
        assertEquals("tutien_tien-nghich", items.get(0).getSlug());
        assertEquals("https://img.tutien.com.vn/thumbnail/a27/poster.jpg", items.get(0).getPosterUrl());
        assertEquals("Tập 169", items.get(0).getEpisodeCurrent());

        String detailJson = "{\"success\":true,\"data\":{\"title\":\"Tiên Nghịch\",\"slug\":\"tien-nghich\","
                + "\"genre\":\"Tiên Hiệp\",\"thumbnailUrl1\":\"/thumbnail/a.jpg\",\"year\":\"2023\","
                + "\"episodes\":["
                + "{\"episodeNumber\":2,\"title\":\"2\",\"episode_slug_2\":\"tap-2\","
                + "\"m3u8Url\":\"movies/dead/2.m3u8\",\"m3u8Url2\":\"https://x3.tutien.com.vn/movie/tn/2/playlist.m3u8\"},"
                + "{\"episodeNumber\":1,\"title\":\"1\",\"episode_slug_2\":\"tap-1\","
                + "\"m3u8Url\":\"movies/dead/1.m3u8\",\"m3u8Url2\":\"https://x3.tutien.com.vn/movie/tn/1/playlist.m3u8\"}"
                + "]}}";
        MovieDetailResponse detail = TuTienClient.parseMovieDetailJson(detailJson, "tien-nghich");
        assertNotNull(detail);
        assertEquals(1, detail.getEpisodes().size());
        assertEquals(2, detail.getEpisodes().get(0).getServerData().size());
        // Sorted ascending: Tập 1 first, Tập 2 second; uses live m3u8Url2
        assertEquals("Tập 1", detail.getEpisodes().get(0).getServerData().get(0).getName());
        assertEquals("https://x3.tutien.com.vn/movie/tn/1/playlist.m3u8",
                detail.getEpisodes().get(0).getServerData().get(0).getLinkM3u8());
        assertEquals("Tập 2", detail.getEpisodes().get(0).getServerData().get(1).getName());
    }

    @Test
    public void tramHH3DClient_parsesCardsDetailNonceAndHlsStream() {
        String homeHtml = "<article class=\"thumb grid-item post-3384\"><div class=\"halim-item\">"
                + "<a class=\"halim-thumb\" href=\"https://tramhh3d.biz/tien-nghich\" title=\"Tiên Nghịch\">"
                + "<figure><img data-src=\"https://tramhh3d.biz/wp-content/uploads/tn.webp\"></figure>"
                + "<span class=\"status\">Thuyết Minh</span><span class=\"episode\">Tập 169</span>"
                + "<div class=\"halim-post-title\"><h2 class=\"entry-title\">Tiên Nghịch</h2>"
                + "<p class=\"original_title\">Renegade Immortal</p></div></a></div></article>";
        List<MovieItem> movies = TramHH3DClient.parseMoviesFromHtml(homeHtml, "https://tramhh3d.biz");
        assertEquals(1, movies.size());
        assertEquals("tramhh3d_tien-nghich", movies.get(0).getSlug());
        assertEquals("Tập 169 [Thuyết Minh]", movies.get(0).getEpisodeCurrent());

        String detailHtml = "<h1 class=\"entry-title\">Tiên Nghịch</h1>"
                + "<div id=\"halim-list-server\"><div class=\"halim-server\">"
                + "<span class=\"halim-server-name\">Server #1</span><ul id=\"listsv-1\">"
                + "<li><a href=\"https://tramhh3d.biz/xem-tien-nghich/tap-169-sv1.html\">"
                + "<span class=\"halim-btn\" data-post-id=\"3384\" data-server=\"1\" data-episode-slug=\"tap-169\">169</span></a></li>"
                + "<li><a href=\"https://tramhh3d.biz/xem-tien-nghich/tap-1-sv1.html\">"
                + "<span class=\"halim-btn\" data-post-id=\"3384\" data-server=\"1\" data-episode-slug=\"tap-1\">1</span></a></li>"
                + "</ul></div></div>";
        MovieDetailResponse detail = TramHH3DClient.parseDetailFromHtml(detailHtml, "tien-nghich", "https://tramhh3d.biz");
        assertNotNull(detail);
        assertEquals(1, detail.getEpisodes().size());
        assertEquals("Tập 1", detail.getEpisodes().get(0).getServerData().get(0).getName());
        assertEquals("3384:1:tap-1", detail.getEpisodes().get(0).getServerData().get(0).getFilename());

        String watchHtml = "<body data-nonce=\"49d98262cb\"></body>";
        String[] params = TramHH3DClient.parseWatchPlayerParams(
                watchHtml, "3384:1:tap-169", "https://tramhh3d.biz/xem-tien-nghich/tap-169-sv1.html");
        assertEquals("3384", params[0]);
        assertEquals("1", params[1]);
        assertEquals("tap-169", params[2]);
        assertEquals("49d98262cb", params[3]);

        String ajaxJson = "{\"data\":{\"status\":true,\"sources\":\"<iframe src=\\\"https://play.tramhh3d.biz/player/hls.php?list=0&url=abc\\\"></iframe>\"}}";
        assertEquals("https://play.tramhh3d.biz/player/hls.php?list=0&url=abc",
                TramHH3DClient.extractIframeOrStreamFromAjaxJson(ajaxJson, "https://tramhh3d.biz"));

        String playerHtml = "player.setup({sources: [{\"file\":\"https://hlsurl.site/m3u8/dd6d687.m3u8\",\"type\":\"hls\"}]});";
        assertTrue(TramHH3DClient.extractStreamFromPlayerHtml(playerHtml, "https://tramhh3d.biz")
                .equals("https://hlsurl.site/m3u8/dd6d687.m3u8"));
    }

    @Test
    public void hhtmClient_demotesPlayFbBelowDirectM3u8() {
        int m3u8Rank = HHTMClient.getQualityRank("1080",
                "https://scontent-sin2-9-xx.streamrpt2.site/o2/v/t2/f2/m366/demo.m3u8");
        int playFbRank = HHTMClient.getQualityRank("1080",
                "https://scontent-sin2-10-xx.streamrpt2.site/play-fb-v8/play/1199635509690844");
        assertTrue(m3u8Rank > playFbRank);
    }

    @Test
    public void tvhayClient_extractsOgPosterAndOkRuDirectHls() {
        String detailHtml = "<head><meta property=\"og:image\" content=\"https://img.tvhay.buzz/poster.jpg\" /></head>";
        assertEquals("https://img.tvhay.buzz/poster.jpg", TVHayClient.extractOgPosterUrl(detailHtml));

        String okRuHtml = "data-options=\"{&quot;flashvars&quot;:{&quot;metadata&quot;:&quot;{"
                + "&quot;video&quot;:{&quot;url&quot;:&quot;https://ok.ru/video/11125685553764&quot;},"
                + "&quot;ondemandHls&quot;:&quot;https:\\/\\/vd423.okcdn.ru\\/ondemand\\/hls4_demo.m3u8&quot;}\"}}";
        assertEquals(
                "https://vd423.okcdn.ru/ondemand/hls4_demo.m3u8",
                TVHayClient.extractDirectStreamFromEmbedHtml(okRuHtml, "https://ok.ru/videoembed/123"));
    }
}
