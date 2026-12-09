package com.filmkit.android44.util;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AppErrorLoggerTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void recordAndReloadPersistsEntriesInNewestFirstOrder() throws Exception {
        File logFile = new File(tempFolder.getRoot(), "logs.json");
        AppErrorLogger logger = new AppErrorLogger(logFile, 10);

        logger.recordError(1000L, AppErrorLogger.CATEGORY_SOURCE, "PhimAPI", "HTTP 500", "url=https://phimapi.com");
        logger.recordError(2000L, AppErrorLogger.CATEGORY_PLAYBACK, "Conan Tap 1", "ExoPlayer IO error", "url=https://cdn.example/1.m3u8");

        AppErrorLogger reloaded = new AppErrorLogger(logFile, 10);
        List<AppErrorLogger.ErrorEntry> entries = reloaded.getEntries();

        assertEquals(2, entries.size());
        assertEquals(AppErrorLogger.CATEGORY_PLAYBACK, entries.get(0).category);
        assertEquals("Conan Tap 1", entries.get(0).title);
        assertEquals(AppErrorLogger.CATEGORY_SOURCE, entries.get(1).category);
    }

    @Test
    public void ringBufferEvictsOldestEntriesBeyondMaxLimit() throws Exception {
        File logFile = new File(tempFolder.getRoot(), "ring.json");
        AppErrorLogger logger = new AppErrorLogger(logFile, 3);

        for (int i = 1; i <= 5; i++) {
            logger.recordError(i * 5000L, AppErrorLogger.CATEGORY_PLAYBACK, "Ep " + i, "Fail " + i, "");
        }

        List<AppErrorLogger.ErrorEntry> entries = logger.getEntries();
        assertEquals(3, entries.size());
        assertEquals("Ep 5", entries.get(0).title);
        assertEquals("Ep 4", entries.get(1).title);
        assertEquals("Ep 3", entries.get(2).title);
    }

    @Test
    public void deduplicatesIdenticalErrorsWithinWindowAndAllowsAfterWindow() throws Exception {
        File logFile = new File(tempFolder.getRoot(), "dedupe.json");
        AppErrorLogger logger = new AppErrorLogger(logFile, 10);

        logger.recordError(10_000L, AppErrorLogger.CATEGORY_SOURCE, "TVHay", "Timeout", "attempt 1");
        logger.recordError(11_500L, AppErrorLogger.CATEGORY_SOURCE, "TVHay", "Timeout", "attempt 2");
        assertEquals(1, logger.getEntryCount());

        logger.recordError(13_500L, AppErrorLogger.CATEGORY_SOURCE, "TVHay", "Timeout", "attempt 3");
        assertEquals(2, logger.getEntryCount());
    }

    @Test
    public void recordCrashCapturesStackTraceAndFiltersWorkCorrectly() throws Exception {
        File logFile = new File(tempFolder.getRoot(), "crash.json");
        AppErrorLogger logger = new AppErrorLogger(logFile, 10);

        RuntimeException ex = new RuntimeException("Null pointer in player");
        logger.recordCrash("MainCrash", "main", ex, "Android 4.4.2", 50_000L);
        logger.recordError(51_000L, AppErrorLogger.CATEGORY_SOURCE, "NguonC", "404", "");

        assertEquals(2, logger.getEntryCount());
        assertEquals(1, logger.getCountByCategory(AppErrorLogger.CATEGORY_CRASH));
        assertEquals(1, logger.getCountByCategory(AppErrorLogger.CATEGORY_SOURCE));

        List<AppErrorLogger.ErrorEntry> crashes = logger.getEntries(AppErrorLogger.CATEGORY_CRASH);
        assertEquals(1, crashes.size());
        assertTrue(crashes.get(0).detail.contains("RuntimeException: Null pointer in player"));
        assertTrue(crashes.get(0).detail.contains("Android 4.4.2"));

        logger.clear();
        assertEquals(0, logger.getEntryCount());
        assertEquals(0, new AppErrorLogger(logFile, 10).getEntryCount());
    }
}
