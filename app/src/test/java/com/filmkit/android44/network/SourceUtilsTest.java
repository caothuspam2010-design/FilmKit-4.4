package com.filmkit.android44.network;

import com.filmkit.android44.model.Episode;
import com.filmkit.android44.model.EpisodeItem;
import com.filmkit.android44.model.MovieDetail;
import com.filmkit.android44.model.MovieItem;
import com.filmkit.android44.model.VideoQuality;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class SourceUtilsTest {

    @Test
    public void findBestTitleMatch_prefersExactNormalizedAndRejectsUnrelated() {
        MovieItem unrelated = new MovieItem();
        unrelated.setName("Đấu La Đại Lục");
        unrelated.setOriginName("Soul Land");
        unrelated.setSlug("dau-la-dai-luc");

        MovieItem target = new MovieItem();
        target.setName("Tiên Nghịch");
        target.setOriginName("Xian Ni");
        target.setSlug("tien-nghich");

        MovieItem matched = SourceUtils.findBestTitleMatch(
                Arrays.asList(unrelated, target),
                "Tiên Nghịch [3D Thuyết Minh]");
        assertNotNull(matched);
        assertEquals("tien-nghich", matched.getSlug());

        assertNull(SourceUtils.findBestTitleMatch(
                Collections.singletonList(unrelated),
                "Conan"));
    }

    @Test
    public void extractStreamVsMovM3u8_handlesUnsignedAndSignedConfigs() {
        String unsignedHtml = "<script>"
                + "const enableSignedUrl = false; "
                + "var playerConfig = { enableSignedUrl: false, signedMasterUrl: \"\" };\n"
                + "const baseUrl = \"https://v14.streamvsmov.com\";\n"
                + "const videoHash = \"a1b2c3d4-5678\";\n"
                + "</script>";
        assertEquals(
                "https://v14.streamvsmov.com/stream/a1b2c3d4-5678/master.m3u8",
                SourceUtils.extractStreamVsMovM3u8(unsignedHtml));

        String signedHtml = "<script>"
                + "var playerConfig = { enableSignedUrl: true, signedMasterUrl: \"https://cdn.vsmov.com/signed/master.m3u8?t=123\" };\n"
                + "const baseUrl = \"https://v14.streamvsmov.com\";\n"
                + "const videoHash = \"a1b2c3d4-5678\";\n"
                + "</script>";
        assertEquals(
                "https://cdn.vsmov.com/signed/master.m3u8?t=123",
                SourceUtils.extractStreamVsMovM3u8(signedHtml));
    }

    @Test
    public void extractEpisodeNumber_andFindMatchingEpisode_avoidFalseMatches() {
        assertEquals(15, SourceUtils.extractEpisodeNumber("Tập 15", ""));
        assertEquals(12, SourceUtils.extractEpisodeNumber("Tập 12 [4K]", ""));
        assertEquals(10, SourceUtils.extractEpisodeNumber("Tập 10 (1080p)", ""));
        assertEquals(276, SourceUtils.extractEpisodeNumber("Tập 276 Thuyết Minh", ""));
        assertEquals(1, SourceUtils.extractEpisodeNumber("FULL HD", ""));
        assertEquals(42, SourceUtils.extractEpisodeNumber("", "https://tvhay.buzz/xem/tien-nghich/tap-42"));

        EpisodeItem ep1 = new EpisodeItem();
        ep1.setName("Tập 1");
        ep1.setSlug("tap-1");
        EpisodeItem ep12 = new EpisodeItem();
        ep12.setName("12");
        ep12.setSlug("tap-12");

        EpisodeItem found = SourceUtils.findMatchingEpisode(Arrays.asList(ep1, ep12), "Tập 12", "");
        assertNotNull(found);
        assertEquals("tap-12", found.getSlug());

        // Không tự động rơi về Tập 1 khi nguồn thiếu tập đang yêu cầu
        assertNull(SourceUtils.findMatchingEpisode(Arrays.asList(ep1, ep12), "Tập 50", ""));
        assertNull(SourceUtils.findMatchingEpisode(Collections.singletonList(ep1), "Tập 5", ""));
        assertNotNull(SourceUtils.findMatchingEpisode(Collections.singletonList(ep1), "FULL HD", ""));
    }

    @Test
    public void streamClassificationAndQualitySelection_prioritizeDirectM3u8OverEmbeds() {
        assertTrue(SourceUtils.isBrokenPlaceholderUrl("https://cdn.imgpile.com/f/dyfcDes.mp4"));
        assertFalse(SourceUtils.isDirectPlayableStream("https://cdn.imgpile.com/f/dyfcDes.mp4"));

        assertTrue(SourceUtils.isEmbedOnlyUrl("https://streamfree.vip/embed/abc"));
        assertTrue(SourceUtils.isEmbedOnlyUrl("https://holi.starzd.pro/play?id=1"));
        assertTrue(SourceUtils.isEmbedOnlyUrl("https://tvhayd.pro/tvc?id=12345"));
        assertFalse(SourceUtils.isDirectPlayableStream("https://streamfree.vip/embed/abc"));

        // Trang HTML trung gian streamrpt1, streamvsmov/video hoặc kkphimplayer không phải luồng phát trực tiếp cho ExoPlayer
        assertFalse(SourceUtils.isDirectPlayableStream("https://streamrpt1.xyz/v/abcdef"));
        assertFalse(SourceUtils.isDirectPlayableStream("https://v14.streamvsmov.com/video/abc123"));
        assertFalse(SourceUtils.isDirectPlayableStream("https://kkphimplayer7.com/player/abc123"));
        assertTrue(SourceUtils.isDirectPlayableStream("https://streamrpt1.xyz/stream-plain/abcdef"));
        assertTrue(SourceUtils.isDirectPlayableStream("https://s6.phim1280.tv/2025/master.m3u8"));

        List<VideoQuality> qualities = Arrays.asList(
                new VideoQuality("VIP 4K (Web)", "https://streamfree.vip/embed/xyz", "", true),
                new VideoQuality("KKPhim M3U8", "https://s6.phim1280.tv/2025/master.m3u8", "", true)
        );
        assertEquals(1, SourceUtils.selectPreferredQualityIndex(qualities));
    }

    @Test
    public void modelImageResolution_handlesProtocolRelativeAndThumbFallback() {
        assertEquals("https://cdn.example.com/poster.jpg",
                MovieItem.resolveImageUrl("//cdn.example.com/poster.jpg"));
        assertEquals("https://phimimg.com/upload/poster.jpg",
                MovieItem.resolveImageUrl("/upload/poster.jpg"));

        MovieDetail detail = new MovieDetail();
        detail.setName("Conan");
        detail.setSlug("conan");
        detail.setThumbUrl("//img.example.com/conan.webp");
        MovieItem item = detail.toMovieItem();
        assertEquals("https://img.example.com/conan.webp", item.getPosterUrl());
    }

    @Test
    public void hhtmUrlAndStreamRpt2_handleMigrationAndWrapperDetection() {
        assertTrue(SourceUtils.isHhtmUrl("https://hhtm.shop/muc-than-ky/tap-111"));
        assertTrue(SourceUtils.isHhtmUrl("https://hhtm.club/muc-than-ky/tap-111"));
        assertFalse(SourceUtils.isHhtmUrl("https://yanhh3d.ee/tu-tien/muc-than-ky"));

        assertEquals(
                "https://hhtm.shop/muc-than-ky/tap-111",
                SourceUtils.rewriteHhtmUrlToBase("https://hhtm.club/muc-than-ky/tap-111", "https://hhtm.shop"));
        assertEquals(
                "https://hhtm.shop/muc-than-ky/tap-111",
                SourceUtils.rewriteHhtmUrlToBase("/muc-than-ky/tap-111", "https://hhtm.shop"));

        // Trang HTML wrapper của streamrpt2 có đuôi .m3u8 hoặc chứa /stream/ ở giữa không phải playlist phát thẳng
        assertFalse(SourceUtils.isDirectPlayableStream(
                "https://scontent-sin2-7-xx.streamrpt2.site/o2/v/t2/f2/m366/b1eaa588.m3u8"));
        assertFalse(SourceUtils.isDirectPlayableStream(
                "https://scontent-sin2-3-xx.streamrpt2.site/o1/v/t2/f2/m366/24ebf22a-57e2-41d3-a780-2b42c1df2a6c.m3u8"));
        assertFalse(SourceUtils.isDirectPlayableStream(
                "https://scontent-sin2-4-xx.streamrpt2.site/embed/62ba4bff-b80f-4ab1-9763-66a0bd4cd93f"));
        assertFalse(SourceUtils.isDirectPlayableStream(
                "https://streamrpt2.site/stream/play/abcdef"));
        // Đường dẫn playlist #EXTM3U trực tiếp trên streamrpt2 (/m3u8/stream, /stream/m3u8/*.m3u8, /file/.../master.m3u8)
        assertTrue(SourceUtils.isDirectPlayableStream(
                "https://scontent-sin2-7-xx.streamrpt2.site/o2/v/t2/f2/m366/b1eaa588.m3u8/stream"));
        assertTrue(SourceUtils.isDirectPlayableStream(
                "https://scontent-sin2-3-xx.streamrpt2.site/stream/m3u8/24ebf22a-57e2-41d3-a780-2b42c1df2a6c.m3u8"));
        assertTrue(SourceUtils.isDirectPlayableStream(
                "https://scontent-sin2-4-xx.streamrpt2.site/file/62ba4bff-b80f-4ab1-9763-66a0bd4cd93f/master.m3u8?storage=drive"));
        assertTrue(SourceUtils.isHlsStreamUrl(
                "https://scontent-sin2-3-xx.streamrpt2.site/stream/m3u8/24ebf22a-57e2-41d3-a780-2b42c1df2a6c.m3u8"));
        assertTrue(SourceUtils.isHlsStreamUrl(
                "https://scontent-sin2-4-xx.streamrpt2.site/file/62ba4bff-b80f-4ab1-9763-66a0bd4cd93f/master.m3u8?storage=drive"));
        assertEquals(111, SourceUtils.extractEpisodeNumber("",
                "https://yanhh3d.ee/tu-tien/muc-than-ky/tap-111.html#tm"));
    }

    @Test
    public void yanThuyetMinhDetectionAndServerPriority_preventTruncatedEpisodes() {
        String footerOnlyHtml = "<title>Phim Test | YanHH3D | Hoạt Hình Thuyết Minh 4K</title>"
                + "<footer>YanHH3D | Hoạt Hình Trung Quốc Thuyết Minh VietSub 4K</footer>";
        assertFalse(SourceUtils.hasYanThuyetMinhIndicator(footerOnlyHtml));

        String mtkDetailHtml = "<title>Mục Thần Ký Thuyết Minh Vietsub</title>"
                + "<div class=\"tick-item tick-sub\">SUB+TM</div>";
        assertTrue(SourceUtils.hasYanThuyetMinhIndicator(mtkDetailHtml));

        Episode phimApiPartialTm = new Episode();
        phimApiPartialTm.setServerName("🎙️ PhimAPI Thuyết Minh (1080p)");
        for (int i = 1; i <= 91; i++) {
            EpisodeItem e = new EpisodeItem();
            e.setName("Tập " + i);
            phimApiPartialTm.getServerData().add(e);
        }

        Episode yanTmComplete = new Episode();
        yanTmComplete.setServerName("🎙️ YanHH3D Gốc (Thuyết Minh 4K)");
        for (int i = 1; i <= 111; i++) {
            EpisodeItem e = new EpisodeItem();
            e.setName("Tập " + i);
            yanTmComplete.getServerData().add(e);
        }

        Episode hhtmTmComplete = new Episode();
        hhtmTmComplete.setServerName("🎙️ HHTM Thuyết Minh (4K)");
        for (int i = 1; i <= 111; i++) {
            EpisodeItem e = new EpisodeItem();
            e.setName("Tập " + i);
            hhtmTmComplete.getServerData().add(e);
        }

        List<Episode> servers = new java.util.ArrayList<>(
                Arrays.asList(phimApiPartialTm, yanTmComplete, hhtmTmComplete));
        SourceUtils.prioritizeCompleteThuyetMinhServer(servers);
        assertEquals("🎙️ HHTM Thuyết Minh (4K)", servers.get(0).getServerName());
        assertEquals(111, servers.get(0).getServerData().size());

        List<Episode> withoutHhtm = new java.util.ArrayList<>(
                Arrays.asList(phimApiPartialTm, yanTmComplete));
        SourceUtils.prioritizeCompleteThuyetMinhServer(withoutHhtm);
        assertEquals("🎙️ YanHH3D Gốc (Thuyết Minh 4K)", withoutHhtm.get(0).getServerName());
        assertEquals(111, withoutHhtm.get(0).getServerData().size());
    }

    @Test
    public void trailerDetectionAndEpisodeSorting_keepEpisodesOrdered() {
        assertTrue(SourceUtils.isTrailerEpisodeLabel("112 TL"));
        assertTrue(SourceUtils.isTrailerEpisodeLabel("Tập 50 Trailer"));
        assertFalse(SourceUtils.isTrailerEpisodeLabel("111"));
        assertFalse(SourceUtils.isTrailerEpisodeLabel("Tập 111"));

        EpisodeItem ep111 = new EpisodeItem();
        ep111.setName("Tập 111");
        ep111.setSlug("https://hhtm.shop/muc-than-ky/tap-111");
        EpisodeItem ep2 = new EpisodeItem();
        ep2.setName("Tập 2");
        ep2.setSlug("https://hhtm.shop/muc-than-ky/tap-2");
        EpisodeItem ep10 = new EpisodeItem();
        ep10.setName("Tập 10");
        ep10.setSlug("https://hhtm.shop/muc-than-ky/tap-10");

        List<EpisodeItem> list = new java.util.ArrayList<>(Arrays.asList(ep111, ep10, ep2));
        SourceUtils.sortEpisodesAscending(list);
        assertEquals("Tập 2", list.get(0).getName());
        assertEquals("Tập 10", list.get(1).getName());
        assertEquals("Tập 111", list.get(2).getName());
    }

    @Test
    public void tvhayReverseOrderAndVsMovSubdomains_sortAndClassifyProperly() {
        EpisodeItem ep1 = new EpisodeItem();
        ep1.setName("Tập 1");
        ep1.setSlug("https://tvhay.buzz/xem/test-vsm/tap-1");
        EpisodeItem ep72 = new EpisodeItem();
        ep72.setName("Tập 72");
        ep72.setSlug("https://tvhay.buzz/xem/test-vsm/tap-72");
        EpisodeItem ep2 = new EpisodeItem();
        ep2.setName("Tập 2");
        ep2.setSlug("https://tvhay.buzz/xem/test-vsm/tap-2");

        List<EpisodeItem> list = new java.util.ArrayList<>(Arrays.asList(ep1, ep72, ep2));
        SourceUtils.sortEpisodesAscending(list);
        assertEquals("Tập 1", list.get(0).getName());
        assertEquals("Tập 2", list.get(1).getName());
        assertEquals("Tập 72", list.get(2).getName());

        assertFalse(SourceUtils.isDirectPlayableStream("https://v8.streamvsmov.com/video/abc123"));
        assertTrue(SourceUtils.isDirectPlayableStream("https://v9.streamvsmov.com/stream/abc123/master.m3u8"));
    }

    @Test
    public void unwrapDirectM3u8_decodesPlayerWrappersAndPreservesPlainOrRelativeSlugs() {
        assertEquals("", SourceUtils.unwrapDirectM3u8(null));
        assertEquals("", SourceUtils.unwrapDirectM3u8("   "));
        assertEquals("tap-1", SourceUtils.unwrapDirectM3u8("tap-1"));
        assertEquals(
                "https://s3.phim1280.tv/2025/index.m3u8",
                SourceUtils.unwrapDirectM3u8(
                        "//player.phimapi.com/player/?url=https%3A%2F%2Fs3.phim1280.tv%2F2025%2Findex.m3u8"));
        assertEquals(
                "https://cdn.example.com/v/master.m3u8",
                SourceUtils.unwrapDirectM3u8(
                        "https://kkphimplayer7.com/player/?url=//cdn.example.com/v/master.m3u8"));
    }

    @Test
    public void yanListSvParsing_extractsAllButtonsAndRejectsSeoFalsePositives() {
        String tienNghichWatchHtml = "<title>Tiên Nghịch Tập 169</title>"
                + "<div id=\"list_sv\">"
                + "<span class=\"btn btn3dsv active\" data-type=\"tiktik\">VIETSUB 1080 V1</span>"
                + "<span class=\"btn btn3dsv\" data-type=\"pro\">VIETSUB 1080 V2</span>"
                + "<span class=\"btn btn3dsv\" data-type=\"vip4k\">VIETSUB 4K V1</span>"
                + "<span class=\"btn btn3dsv\" data-type=\"vip4k_v2\">VIETSUB 4K V2</span>"
                + "<span class=\"btn btn3dsv\" data-type=\"tiktm\">Thuyết minh 1080 V1</span>"
                + "<span class=\"btn btn3dsv\" data-type=\"pro_tm\">Thuyết minh 1080 V2</span>"
                + "<span class=\"btn btn3dsv\" data-type=\"vip4ktm\">Thuyết minh 4k V1</span>"
                + "<span class=\"btn btn3dsv\" data-type=\"vip4ktm_v2\">Thuyết minh 4k V2</span>"
                + "</div>"
                + "<a class=\"ssl-item ep-item active\" data-post-id=\"1010\" data-ep=\"tap-169\" data-sv=\"2\">Tập 169</a>";

        List<SourceUtils.YanServerOption> allBtns = SourceUtils.parseYanListSvButtons(tienNghichWatchHtml);
        assertEquals(8, allBtns.size());
        assertTrue(SourceUtils.hasYanListSvThuyetMinh(tienNghichWatchHtml));
        assertFalse(allBtns.get(0).thuyetMinh);
        assertTrue(allBtns.get(4).thuyetMinh);

        String[] params = SourceUtils.parseYanActiveWatchParams(tienNghichWatchHtml);
        assertEquals("1010", params[0]);
        assertEquals("tap-169", params[1]);
        assertEquals("2", params[2]);

        // Trang không có nút TM trong #list_sv dù tiêu đề SEO có chứa chữ "Thuyết Minh"
        String hoaVuongHtml = "<title>Hoa Vương Tập 1 Thuyết Minh VietSub</title>"
                + "<div id=\"list_sv\">"
                + "<span class=\"btn btn3dsv active\" data-type=\"tiktik\">VIETSUB 1080 V1</span>"
                + "<span class=\"btn btn3dsv\" data-type=\"pro\">VIETSUB 1080 V2</span>"
                + "</div>";
        assertEquals(2, SourceUtils.parseYanListSvButtons(hoaVuongHtml).size());
        assertFalse(SourceUtils.hasYanListSvThuyetMinh(hoaVuongHtml));
    }

    @Test
    public void preferredServerSelection_skipsDeadKkPhimPlayer7AndMatchesAudioCategory() {
        EpisodeItem brokenTmEp = new EpisodeItem();
        brokenTmEp.setName("Tập 1");
        brokenTmEp.setLinkM3u8("https://v7.kkphimplayer7.com/video/dead");
        Episode brokenTmSrv = new Episode();
        brokenTmSrv.setServerName("Thuyết Minh #1");
        brokenTmSrv.getServerData().add(brokenTmEp);

        EpisodeItem vsEp = new EpisodeItem();
        vsEp.setName("Tập 1");
        vsEp.setLinkM3u8("https://s6.phim1280.tv/2025/master.m3u8");
        Episode vsSrv = new Episode();
        vsSrv.setServerName("Vietsub");
        vsSrv.getServerData().add(vsEp);

        EpisodeItem healthyTmEp = new EpisodeItem();
        healthyTmEp.setName("Tập 1");
        healthyTmEp.setLinkM3u8("https://a.kvp1202.com/2025/master.m3u8");
        Episode healthyTmSrv = new Episode();
        healthyTmSrv.setServerName("Thuyết Minh #2");
        healthyTmSrv.getServerData().add(healthyTmEp);

        List<Episode> servers = Arrays.asList(brokenTmSrv, vsSrv, healthyTmSrv);
        assertEquals(2, SourceUtils.selectPreferredServerIndex(servers));

        assertTrue(SourceUtils.isSameAudioCategory("Thuyết Minh #1", "🎙️ Thuyết Minh (VIP 2)"));
        assertFalse(SourceUtils.isSameAudioCategory("Thuyết Minh #1", "Vietsub"));
        assertTrue(SourceUtils.isSameAudioCategory("Lồng Tiếng #1", "🔊 Lồng Tiếng 2"));
        assertFalse(SourceUtils.isLikelyDeadStreamHost(
                "https://kkphimplayer7.com/player/?url=https%3A%2F%2Fs6.phim1280.tv%2Fmaster.m3u8"));
        assertTrue(SourceUtils.isLikelyDeadStreamHost("https://v7.kkphimplayer7.com/video/dead"));
    }

    @Test
    public void playerHeadersAndIframeWrapper_respectSourceIsolationAndUaRules() {
        assertEquals("https://yanhh3d.ee/",
                SourceUtils.getPlayerRefererForUrl("https://streamfree.vip/embed/vt/o5zPE1af", "yanhh3d_tien-nghich"));
        assertEquals("https://hhkungfu.ee/",
                SourceUtils.getPlayerRefererForUrl("https://streamfree.vip/embed/vt/abc", "hhkungfu_tien-nghich"));
        assertEquals("https://tvhayd.pro/",
                SourceUtils.getPlayerRefererForUrl("https://holi.starzd.pro/player/index.php?data=1", "tvhay_bao-thu"));
        assertEquals("https://phim.nguonc.com/",
                SourceUtils.getPlayerRefererForUrl("https://embed11.streamc.xyz/player.php?data=1", "nguonc_phim"));
        assertEquals("https://phimapi.com/",
                SourceUtils.getPlayerRefererForUrl("https://player.phimapi.com/player/x", "tien-nghich"));

        assertTrue(SourceUtils.requiresIframeWrapper("https://streamfree.vip/embed/vt/o5zPE1af"));
        assertTrue(SourceUtils.requiresIframeWrapper("https://holi.starzd.pro/player/index.php?data=1"));
        assertTrue(SourceUtils.requiresIframeWrapper("https://embed11.streamc.xyz/player.php?data=1"));
        assertTrue(SourceUtils.requiresAndroidUserAgentForEmbed("https://streamfree.vip/embed/vt/1"));
        assertTrue(SourceUtils.requiresAndroidUserAgentForEmbed("https://holi.starzd.pro/player/index.php"));

        String html = SourceUtils.buildIframeWrapperHtml("https://streamfree.vip/embed/vt/a&b=1");
        assertTrue(html.contains("<iframe src=\"https://streamfree.vip/embed/vt/a&amp;b=1\""));
        assertTrue(html.contains("background:#000"));
    }

    @Test
    public void tvhayPatterns_matchBothRelativeAndAbsoluteUrls() {
        String absDetailHtml = "<a class=\"btn\" href=\"https://tvhayd.pro/xem-phim/bao-thu-30830-117775?sv=1\">Xem phim</a>";
        assertEquals(
                "https://tvhayd.pro/xem-phim/bao-thu-30830-117775",
                SourceUtils.extractTvHayWatchUrl(absDetailHtml, "https://tvhayd.pro", "bao-thu-30830"));

        String relDetailHtml = "<a href='/xem/tien-nghich/tap-1'>Xem ngay</a>";
        assertEquals(
                "https://tvhay.buzz/xem/tien-nghich/tap-1",
                SourceUtils.extractTvHayWatchUrl(relDetailHtml, "https://tvhay.buzz", "tien-nghich"));

        String epHtml = "<a href=\"https://tvhayd.pro/xem-phim/test-123\">Tập 1</a>"
                + "<a href='/xem/test-124'>Tập 2</a>";
        java.util.regex.Matcher epM = SourceUtils.TVHAY_EPISODE_LINK_PATTERN.matcher(epHtml);
        assertTrue(epM.find());
        assertEquals("/xem-phim/test-123", epM.group(1));
        assertTrue(epM.find());
        assertEquals("/xem/test-124", epM.group(1));

        java.util.regex.Matcher slugM = SourceUtils.TVHAY_MOVIE_SLUG_PATTERN.matcher(
                "<a href=\"https://tvhayd.pro/phim/bao-thu-30830\">Báo Thù</a>");
        assertTrue(slugM.find());
        assertEquals("bao-thu-30830", slugM.group(1));
    }

    @Test
    public void streamDetection_andHostMatching_behaveCorrectly() {
        assertTrue(SourceUtils.isHlsStreamUrl("https://v8.streamvsmov.com/stream/abc/master.m3u8"));
        assertTrue(SourceUtils.isHlsStreamUrl("https://streamrpt2.site/video123.m3u8/stream"));
        assertTrue(SourceUtils.isHlsStreamUrl("https://cdn.example.com/hls/abc"));
        assertTrue(SourceUtils.isHlsStreamUrl("https://cdn.example.com/api/stream?token=123"));
        assertTrue(SourceUtils.isHlsStreamUrl("https://cdn.example.com/stream-plain/abc"));
        assertTrue(SourceUtils.isHlsStreamUrl("https://cdn.example.com/playlist/index.txt"));

        assertFalse(SourceUtils.isHlsStreamUrl("https://cdn.example.com/movie.mp4"));
        assertFalse(SourceUtils.isHlsStreamUrl("https://cdn.example.com/movie.mkv?hd=1"));
        assertFalse(SourceUtils.isHlsStreamUrl("https://cdn.example.com/file/12345"));
        assertFalse(SourceUtils.isHlsStreamUrl(""));
        assertFalse(SourceUtils.isHlsStreamUrl(null));

        assertTrue(SourceUtils.shouldBypassPngTsProbe("https://cdn.example.com/master.m3u8"));
        assertTrue(SourceUtils.shouldBypassPngTsProbe("https://cdn.example.com/video.mp4"));
        assertTrue(SourceUtils.shouldBypassPngTsProbe("https://streamrpt2.site/video.m3u8/stream"));
        assertTrue(SourceUtils.shouldBypassPngTsProbe("https://cdn.example.com/segment.m4s"));
        assertTrue(SourceUtils.shouldBypassPngTsProbe("https://cdn.example.com/enc.key"));
        assertFalse(SourceUtils.shouldBypassPngTsProbe("https://p25.streamvsmov.com/img/file-tiktok_1.png"));
        assertFalse(SourceUtils.shouldBypassPngTsProbe("https://m.defifa.com/seg/001.image"));
        assertFalse(SourceUtils.shouldBypassPngTsProbe("https://cdn.tiktokcdn.com/seg_01"));

        assertTrue(SourceUtils.isSameOrSubdomainHost(
                "https://v8.streamvsmov.com/stream/abc/master.m3u8",
                "https://v8.streamvsmov.com/"));
        assertTrue(SourceUtils.isSameOrSubdomainHost(
                "https://p25.streamvsmov.com/img/seg.png",
                "https://streamvsmov.com/"));
        assertFalse(SourceUtils.isSameOrSubdomainHost(
                "https://m.defifa.com/seg.png",
                "https://phimmoi.net/"));

        assertTrue(SourceUtils.isHh3dHayUrl("https://hh3dhay.shop/pham-nhan-tu-tien"));
        assertTrue(SourceUtils.isYanHh3dYouUrl("https://yanhh3d.you/tien-nghich"));
        assertEquals(
                "https://hh3dhay.shop/tien-nghich/tap-1",
                SourceUtils.rewriteHhtmUrlToBase("https://hh3dhay.cc/tien-nghich/tap-1", "https://hh3dhay.shop"));
        assertEquals(
                "https://hoathinh3d.ee/",
                SourceUtils.getPlayerRefererForUrl("https://streamfree.vip/embed/vt/abc", "hoathinh3d_tien-nghich"));
        assertEquals(
                "https://play.tramhh3d.biz/",
                SourceUtils.getPlayerRefererForUrl("https://hlsurl.site/m3u8/demo.m3u8", "tramhh3d_tien-nghich"));
        assertEquals(
                "https://play.tramhh3d.biz/",
                SourceUtils.getPlayerRefererForUrl("https://hlshd01.site/media/demo/segment-0000.png", "tramhh3d_tien-nghich"));
        assertEquals(
                "https://tutien.com.vn/",
                SourceUtils.getPlayerRefererForUrl("", "tutien_tien-nghich"));
    }
}
