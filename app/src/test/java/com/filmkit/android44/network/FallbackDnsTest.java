package com.filmkit.android44.network;

import org.junit.Test;

import java.net.InetAddress;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class FallbackDnsTest {

    @Test
    public void parseDohIpv4Responses_extractsValidIpv4AndSkipsCnameOrInvalid() {
        String sampleJson = "{\"Status\":0,\"Answer\":["
                + "{\"name\":\"s3.phim1280.tv.\",\"type\":5,\"TTL\":300,\"data\":\"vn2new.abfedgecanme.com.\"},"
                + "{\"name\":\"vn2new.abfedgecanme.com.\",\"type\":1,\"TTL\":300,\"data\":\"85.149.233.210\"},"
                + "{\"name\":\"invalid.example.\",\"type\":1,\"TTL\":60,\"data\":\"999.10.20.30\"},"
                + "{\"name\":\"vn2new.abfedgecanme.com.\",\"type\":1,\"TTL\":300,\"data\":\"85.149.232.18\"}"
                + "]}";

        List<InetAddress> parsed = FallbackDns.parseDohIpv4Responses("s3.phim1280.tv", sampleJson);
        assertEquals(2, parsed.size());
        assertEquals("s3.phim1280.tv", parsed.get(0).getHostName());
        assertEquals("85.149.233.210", parsed.get(0).getHostAddress());
        assertEquals("85.149.232.18", parsed.get(1).getHostAddress());
    }

    @Test
    public void staticFallbackMap_includesAllStreamingAndCdnHosts() {
        String[] requiredHosts = {
                "phimapi.com",
                "phimimg.com",
                "phim.nguonc.com",
                "embed10.streamc.xyz",
                "s3.phim1280.tv",
                "phimchill.org",
                "phimmoichill.org",
                "hhtm.shop",
                "hhtm.club",
                "yanhh3d.ee",
                "hhkungfu.ee",
                "hoathinh3d.ee",
                "vsmov.com",
                "v8.streamvsmov.com",
                "v9.streamvsmov.com",
                "v10.streamvsmov.com",
                "v11.streamvsmov.com",
                "v12.streamvsmov.com",
                "v13.streamvsmov.com",
                "v14.streamvsmov.com",
                "v15.streamvsmov.com",
                "v16.streamvsmov.com",
                "p25.streamvsmov.com",
                "tvhay.buzz",
                "tvhayd.pro",
                "a.kvp1202.com",
                "s4.phim1280.tv",
                "s5.phim1280.tv",
                "s6.kkphimplayer6.com",
                "m.defifa.com",
                "embed11.streamc.xyz",
                "streamrpt2.site",
                "scontent-sin2-2-xx.streamrpt2.site",
                "scontent-sin2-3-xx.streamrpt2.site",
                "scontent-sin2-4-xx.streamrpt2.site",
                "scontent-sin2-6-xx.streamrpt2.site",
                "scontent-sin2-7-xx.streamrpt2.site",
                "scontent-sin2-8-xx.streamrpt2.site",
                "scontent-sin2-9-xx.streamrpt2.site",
                "scontent-sin2-10-xx.streamrpt2.site",
                "sf16-ads-format-sign.tiktokcdn.com",
                "sf19-ads-format-sign.tiktokcdn.com",
                "p16-ad-site-sign-sg.tiktokcdn.com",
                "p19-ad-site-sign-sg.tiktokcdn.com",
                "hh3dhay.shop",
                "yanhh3d.you",
                "tramhh3d.biz",
                "play.tramhh3d.biz",
                "hlsurl.site",
                "hlshd01.site",
                "hlshd02.site",
                "tutien.com.vn",
                "api.tutien.com.vn",
                "img.tutien.com.vn",
                "x3.tutien.com.vn",
                "github.com",
                "api.github.com",
                "raw.githubusercontent.com",
                "gist.githubusercontent.com",
                "objects.githubusercontent.com",
                "release-assets.githubusercontent.com",
                "identitytoolkit.googleapis.com",
                "securetoken.googleapis.com",
                "firestore.googleapis.com"
        };

        for (String host : requiredHosts) {
            List<InetAddress> addrs = FallbackDns.getStaticFallback(host);
            assertNotNull("Missing static DNS fallback for " + host, addrs);
            assertTrue("Empty static DNS fallback for " + host, !addrs.isEmpty());
        }
    }
}
