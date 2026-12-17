package com.filmkit.android44.network;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SourceHealthCheckerTest {

    @Test
    public void defaultEndpoints_coverAllEightLiveMovieSourcesAndStrictFirebase() {
        List<SourceHealthChecker.Endpoint> endpoints = SourceHealthChecker.getDefaultEndpoints();
        assertEquals(9, endpoints.size());
        int strictCount = 0;
        for (SourceHealthChecker.Endpoint ep : endpoints) {
            assertTrue(ep.url.startsWith("https://"));
            if (ep.strictTls) strictCount++;
        }
        assertEquals(1, strictCount);
    }

    @Test
    public void formatReport_summarizesOnlineAndOfflineServicesClearly() {
        List<SourceHealthChecker.SourceStatus> statuses = Arrays.asList(
                new SourceHealthChecker.SourceStatus("PhimAPI", "https://phimapi.com", true, 200, 120, "Hoạt động (120ms)"),
                new SourceHealthChecker.SourceStatus("TVHay", "https://tvhay.buzz", false, 503, 400, "HTTP 503")
        );
        String report = SourceHealthChecker.formatReport(statuses);
        assertTrue(report.contains("1/2"));
        assertTrue(report.contains("✅ PhimAPI"));
        assertTrue(report.contains("❌ TVHay"));
    }
}
