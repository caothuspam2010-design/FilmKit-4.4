package com.filmkit.android44.util;

import android.content.Context;
import android.os.Build;

import com.filmkit.android44.BuildConfig;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Thread-safe persistent ring-buffer logger for app crashes, movie source/API failures,
 * and video playback / decoder errors on Android 4.4+ devices.
 */
public class AppErrorLogger {
    public static final String CATEGORY_CRASH = "CRASH";
    public static final String CATEGORY_SOURCE = "SOURCE";
    public static final String CATEGORY_PLAYBACK = "PLAYBACK";

    private static final String LOG_FILE_NAME = "filmkit_error_logs.json";
    private static final int DEFAULT_MAX_ENTRIES = 80;
    private static final int MAX_DETAIL_CHARS = 3500;
    private static final long DEDUPE_WINDOW_MS = 3000L;

    private static AppErrorLogger instance;

    private final File logFile;
    private final int maxEntries;
    private final List<ErrorEntry> entries = new ArrayList<>();
    private boolean loaded = false;

    public static final class ErrorEntry {
        public final long timestampMs;
        public final String category;
        public final String title;
        public final String summary;
        public final String detail;

        public ErrorEntry(long timestampMs, String category, String title, String summary, String detail) {
            this.timestampMs = timestampMs;
            this.category = (category != null && !category.trim().isEmpty()) ? category : CATEGORY_PLAYBACK;
            this.title = title != null ? title : "";
            this.summary = summary != null ? summary : "";
            this.detail = detail != null ? detail : "";
        }

        public String getCategoryDisplayName() {
            if (CATEGORY_CRASH.equals(category)) {
                return "💥 Văng app";
            }
            if (CATEGORY_SOURCE.equals(category)) {
                return "🌐 Nguồn phim";
            }
            return "🎬 Lỗi phát";
        }

        public String getFormattedTime() {
            return new SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault())
                    .format(new Date(timestampMs));
        }

        public JsonObject toJson() {
            JsonObject obj = new JsonObject();
            obj.addProperty("timestampMs", timestampMs);
            obj.addProperty("category", category);
            obj.addProperty("title", title);
            obj.addProperty("summary", summary);
            obj.addProperty("detail", detail);
            return obj;
        }

        public static ErrorEntry fromJson(JsonObject obj) {
            if (obj == null) {
                return null;
            }
            long ts = obj.has("timestampMs") && !obj.get("timestampMs").isJsonNull()
                    ? obj.get("timestampMs").getAsLong()
                    : System.currentTimeMillis();
            String cat = obj.has("category") && !obj.get("category").isJsonNull()
                    ? obj.get("category").getAsString()
                    : CATEGORY_PLAYBACK;
            String title = obj.has("title") && !obj.get("title").isJsonNull()
                    ? obj.get("title").getAsString()
                    : "";
            String summary = obj.has("summary") && !obj.get("summary").isJsonNull()
                    ? obj.get("summary").getAsString()
                    : "";
            String detail = obj.has("detail") && !obj.get("detail").isJsonNull()
                    ? obj.get("detail").getAsString()
                    : "";
            return new ErrorEntry(ts, cat, title, summary, detail);
        }
    }

    public AppErrorLogger(File logFile, int maxEntries) {
        this.logFile = logFile;
        this.maxEntries = Math.max(1, maxEntries);
    }

    public static synchronized AppErrorLogger getInstance(Context context) {
        if (instance == null) {
            Context appCtx = context.getApplicationContext();
            File filesDir = appCtx.getFilesDir();
            File storeFile = new File(filesDir, LOG_FILE_NAME);
            instance = new AppErrorLogger(storeFile, DEFAULT_MAX_ENTRIES);
        }
        return instance;
    }

    public static void logError(Context context, String category, String title, String summary, String detail) {
        if (context == null) {
            return;
        }
        try {
            getInstance(context).recordError(category, title, summary, detail);
        } catch (Throwable ignored) {
        }
    }

    public synchronized void recordCrash(String sourceTitle, Thread thread, Throwable throwable) {
        recordCrash(sourceTitle,
                thread != null ? thread.getName() : "unknown",
                throwable,
                buildAndroidDeviceSummary(),
                System.currentTimeMillis());
    }

    public synchronized void recordCrash(
            String sourceTitle,
            String threadName,
            Throwable throwable,
            String deviceSummary,
            long timestampMs) {
        String title = (sourceTitle != null && !sourceTitle.trim().isEmpty())
                ? sourceTitle.trim()
                : "UncaughtException";
        String exName = throwable != null ? throwable.getClass().getSimpleName() : "UnknownError";
        String exMsg = (throwable != null && throwable.getMessage() != null && !throwable.getMessage().trim().isEmpty())
                ? throwable.getMessage().trim()
                : "Không có thông điệp chi tiết";
        String summary = exName + ": " + exMsg;

        StringBuilder detailBuilder = new StringBuilder();
        if (deviceSummary != null && !deviceSummary.isEmpty()) {
            detailBuilder.append("Thiết bị: ").append(deviceSummary).append("\n");
        }
        detailBuilder.append("Thread: ").append(threadName != null ? threadName : "unknown").append("\n\n");
        if (throwable != null) {
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            throwable.printStackTrace(pw);
            pw.flush();
            detailBuilder.append(sw.toString());
        }
        recordInternal(timestampMs, CATEGORY_CRASH, title, summary, detailBuilder.toString(), false);
    }

    public synchronized void recordError(String category, String title, String summary, String detail) {
        recordError(System.currentTimeMillis(), category, title, summary, detail);
    }

    public synchronized void recordError(
            long timestampMs, String category, String title, String summary, String detail) {
        String fullDetail = detail != null ? detail : "";
        String deviceSummary = buildAndroidDeviceSummary();
        if (!deviceSummary.isEmpty() && !fullDetail.contains("Thiết bị:")) {
            if (fullDetail.isEmpty()) {
                fullDetail = "Thiết bị: " + deviceSummary;
            } else {
                fullDetail = "Thiết bị: " + deviceSummary + "\n" + fullDetail;
            }
        }
        recordInternal(timestampMs, category, title, summary, fullDetail, true);
    }

    private void recordInternal(
            long timestampMs,
            String category,
            String title,
            String summary,
            String detail,
            boolean dedupe) {
        loadEntriesIfNeeded();

        String safeCat = (category != null && !category.trim().isEmpty()) ? category.trim() : CATEGORY_PLAYBACK;
        String safeTitle = title != null ? title.trim() : "";
        String safeSummary = summary != null ? summary.trim() : "";
        String safeDetail = truncateDetail(detail != null ? detail.trim() : "");

        if (dedupe && !entries.isEmpty()) {
            ErrorEntry latest = entries.get(0);
            if (safeCat.equals(latest.category)
                    && safeTitle.equals(latest.title)
                    && safeSummary.equals(latest.summary)
                    && Math.abs(timestampMs - latest.timestampMs) <= DEDUPE_WINDOW_MS) {
                return;
            }
        }

        entries.add(0, new ErrorEntry(timestampMs, safeCat, safeTitle, safeSummary, safeDetail));
        while (entries.size() > maxEntries) {
            entries.remove(entries.size() - 1);
        }
        saveEntries();
    }

    public synchronized List<ErrorEntry> getEntries() {
        loadEntriesIfNeeded();
        return Collections.unmodifiableList(new ArrayList<>(entries));
    }

    public synchronized List<ErrorEntry> getEntries(String categoryFilter) {
        loadEntriesIfNeeded();
        if (categoryFilter == null || categoryFilter.trim().isEmpty() || "ALL".equalsIgnoreCase(categoryFilter)) {
            return Collections.unmodifiableList(new ArrayList<>(entries));
        }
        List<ErrorEntry> filtered = new ArrayList<>();
        for (ErrorEntry entry : entries) {
            if (categoryFilter.equalsIgnoreCase(entry.category)) {
                filtered.add(entry);
            }
        }
        return Collections.unmodifiableList(filtered);
    }

    public synchronized int getEntryCount() {
        loadEntriesIfNeeded();
        return entries.size();
    }

    public synchronized int getCountByCategory(String category) {
        loadEntriesIfNeeded();
        if (category == null) {
            return 0;
        }
        int count = 0;
        for (ErrorEntry entry : entries) {
            if (category.equalsIgnoreCase(entry.category)) {
                count++;
            }
        }
        return count;
    }

    public synchronized void clear() {
        loaded = true;
        entries.clear();
        saveEntries();
    }

    public synchronized String exportAllAsText() {
        loadEntriesIfNeeded();
        if (entries.isEmpty()) {
            return "Chưa ghi nhận lỗi nào.";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("=== FILMKIT 4.4 ERROR LOGS (").append(entries.size()).append(") ===\n\n");
        for (int i = 0; i < entries.size(); i++) {
            ErrorEntry e = entries.get(i);
            sb.append("#").append(i + 1)
                    .append(" [").append(e.getFormattedTime()).append("] ")
                    .append(e.getCategoryDisplayName()).append("\n")
                    .append("Tiêu đề: ").append(e.title).append("\n")
                    .append("Tóm tắt: ").append(e.summary).append("\n");
            if (!e.detail.isEmpty()) {
                sb.append("Chi tiết:\n").append(e.detail).append("\n");
            }
            sb.append("\n----------------------------------------\n\n");
        }
        return sb.toString();
    }

    private void loadEntriesIfNeeded() {
        if (loaded) {
            return;
        }
        loaded = true;
        entries.clear();
        if (logFile == null || !logFile.exists()) {
            return;
        }
        String json = readFileUtf8(logFile);
        if (json == null || json.trim().isEmpty()) {
            return;
        }
        try {
            JsonElement root = new JsonParser().parse(json);
            if (!root.isJsonArray()) {
                return;
            }
            JsonArray array = root.getAsJsonArray();
            for (int i = 0; i < array.size() && entries.size() < maxEntries; i++) {
                JsonElement el = array.get(i);
                if (el != null && el.isJsonObject()) {
                    ErrorEntry entry = ErrorEntry.fromJson(el.getAsJsonObject());
                    if (entry != null) {
                        entries.add(entry);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void saveEntries() {
        if (logFile == null) {
            return;
        }
        File parent = logFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        JsonArray array = new JsonArray();
        for (ErrorEntry entry : entries) {
            array.add(entry.toJson());
        }
        writeFileUtf8(logFile, array.toString());
    }

    private static String truncateDetail(String detail) {
        if (detail == null) {
            return "";
        }
        if (detail.length() <= MAX_DETAIL_CHARS) {
            return detail;
        }
        return detail.substring(0, MAX_DETAIL_CHARS) + "\n... (đã rút gọn)";
    }

    private static String buildAndroidDeviceSummary() {
        String release = Build.VERSION.RELEASE != null ? Build.VERSION.RELEASE : "unknown";
        String manufacturer = Build.MANUFACTURER != null ? Build.MANUFACTURER : "";
        String model = Build.MODEL != null ? Build.MODEL : "";
        String device = (manufacturer + " " + model).trim();
        if (device.isEmpty()) {
            device = "JVM/Device";
        }
        return "Android " + release + " (SDK " + Build.VERSION.SDK_INT + "), "
                + device + ", FilmKit v" + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")";
    }

    private static String readFileUtf8(File file) {
        FileInputStream fis = null;
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try {
            fis = new FileInputStream(file);
            byte[] buffer = new byte[4096];
            int read;
            while ((read = fis.read(buffer)) != -1) {
                bos.write(buffer, 0, read);
            }
            return new String(bos.toByteArray(), "UTF-8");
        } catch (IOException e) {
            return null;
        } finally {
            if (fis != null) {
                try {
                    fis.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static void writeFileUtf8(File file, String content) {
        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(file, false);
            fos.write(content.getBytes("UTF-8"));
            fos.flush();
        } catch (IOException ignored) {
        } finally {
            if (fos != null) {
                try {
                    fos.close();
                } catch (IOException ignored) {
                }
            }
        }
    }
}
