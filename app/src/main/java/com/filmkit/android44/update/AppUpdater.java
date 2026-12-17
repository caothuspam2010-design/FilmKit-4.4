package com.filmkit.android44.update;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import com.filmkit.android44.BuildConfig;
import com.filmkit.android44.network.ApiClient;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.CacheControl;
import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * GitHub / HTTP auto-updater for FilmKit 4.4 (Android 4.4 KitKat API 19 through Android 12+).
 * Uses ApiClient's TLS 1.2 + FallbackDns OkHttpClient so GitHub HTTPS + CDN redirects work reliably on KitKat.
 */
public final class AppUpdater {
    private static final int MAX_JSON_BYTES = 128 * 1024;
    private static final long PROGRESS_THROTTLE_MS = 150L;
    private static final String USER_AGENT = "FilmKit/" + BuildConfig.VERSION_NAME + " (Android)";

    public static final class UpdateInfo {
        public final int versionCode;
        @NonNull
        public final String versionName;
        @NonNull
        public final String apkUrl;
        @NonNull
        public final String changelog;
        @NonNull
        public final String sha256;

        public UpdateInfo(
                int versionCode,
                @NonNull String versionName,
                @NonNull String apkUrl,
                @NonNull String changelog) {
            this(versionCode, versionName, apkUrl, changelog, "");
        }

        public UpdateInfo(
                int versionCode,
                @NonNull String versionName,
                @NonNull String apkUrl,
                @NonNull String changelog,
                @Nullable String sha256) {
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.apkUrl = apkUrl;
            this.changelog = changelog;
            this.sha256 = sha256 != null ? sha256.trim().toLowerCase(Locale.US) : "";
        }

        public boolean isNewerThan(int currentVersionCode) {
            return versionCode > currentVersionCode;
        }
    }

    public interface CheckCallback {
        void onResult(@NonNull UpdateInfo info);

        void onError(@NonNull String message);
    }

    public interface DownloadCallback {
        void onProgress(long downloadedBytes, long totalBytes);

        void onSuccess(@NonNull File apkFile);

        void onError(@NonNull String message);
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile AtomicBoolean downloadCancelFlag;
    private volatile Future<?> downloadFuture;
    private volatile Call activeDownloadCall;

    public static boolean isValidHttpUrl(@Nullable String url) {
        if (url == null) return false;
        String trimmed = url.trim();
        String lower = trimmed.toLowerCase(Locale.US);
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
            return false;
        }
        int schemeEnd = lower.startsWith("https://") ? 8 : 7;
        return trimmed.length() > schemeEnd + 3 && trimmed.indexOf('.', schemeEnd) > schemeEnd;
    }

    @Nullable
    public static UpdateInfo parseUpdateJson(@Nullable String jsonText) {
        if (jsonText == null || jsonText.trim().isEmpty()) {
            return null;
        }
        try {
            JsonElement parsed = new JsonParser().parse(jsonText.trim());
            if (parsed == null || !parsed.isJsonObject()) {
                return null;
            }
            JsonObject obj = parsed.getAsJsonObject();
            int versionCode = getJsonInt(obj, "versionCode", -1);
            String versionName = getJsonString(obj, "versionName").trim();
            String apkUrl = getJsonString(obj, "apkUrl").trim();
            String changelog = getJsonString(obj, "changelog").trim();
            String sha256 = getJsonString(obj, "sha256").trim();
            if (versionCode <= 0 || versionName.isEmpty() || !isValidHttpUrl(apkUrl)) {
                return null;
            }
            return new UpdateInfo(versionCode, versionName, apkUrl, changelog, sha256);
        } catch (Exception e) {
            return null;
        }
    }

    static boolean hasZipApkMagic(@Nullable byte[] bytes, int length) {
        return bytes != null
                && length >= 4
                && bytes[0] == 0x50
                && bytes[1] == 0x4B
                && bytes[2] == 0x03
                && bytes[3] == 0x04;
    }

    public void checkForUpdate(@NonNull final String updateUrl, @NonNull final CheckCallback callback) {
        if (!isValidHttpUrl(updateUrl)) {
            postCheckError(callback, "Link kiểm tra cập nhật không hợp lệ");
            return;
        }
        executor.execute(new Runnable() {
            @Override
            public void run() {
                Response response = null;
                try {
                    OkHttpClient client = ApiClient.getInstance().getStrictOkHttpClient();
                    Request request = new Request.Builder()
                            .url(updateUrl.trim())
                            .cacheControl(CacheControl.FORCE_NETWORK)
                            .header("User-Agent", USER_AGENT)
                            .header("Accept", "application/json, text/plain, */*")
                            .build();

                    response = client.newCall(request).execute();
                    if (!response.isSuccessful()) {
                        postCheckError(callback, "Máy chủ cập nhật phản hồi lỗi HTTP " + response.code());
                        return;
                    }
                    ResponseBody body = response.body();
                    if (body == null) {
                        postCheckError(callback, "Phản hồi version.json rỗng");
                        return;
                    }

                    String json = readLimitedUtf8(body.byteStream(), MAX_JSON_BYTES);
                    final UpdateInfo info = parseUpdateJson(json);
                    if (info == null) {
                        postCheckError(callback, "Tệp version.json không đúng định dạng");
                        return;
                    }
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onResult(info);
                        }
                    });
                } catch (Exception e) {
                    String msg = (e.getMessage() != null && !e.getMessage().trim().isEmpty())
                            ? e.getMessage().trim()
                            : "Không kết nối được máy chủ cập nhật";
                    postCheckError(callback, msg);
                } finally {
                    if (response != null) {
                        try {
                            response.close();
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        });
    }

    public void downloadApk(
            @NonNull Context context,
            @NonNull final UpdateInfo info,
            @NonNull final DownloadCallback callback) {
        cancelDownload();
        if (!isValidHttpUrl(info.apkUrl)) {
            callback.onError("Đường dẫn tải APK không hợp lệ");
            return;
        }
        final Context appContext = context.getApplicationContext();
        final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        this.downloadCancelFlag = cancelFlag;

        this.downloadFuture = executor.submit(new Runnable() {
            @Override
            public void run() {
                Response response = null;
                File partFile = null;
                try {
                    File updatesDir = resolveUpdatesDir(appContext);
                    if (!updatesDir.exists() && !updatesDir.mkdirs()) {
                        throw new IOException("Không tạo được thư mục lưu bản cập nhật");
                    }
                    ensureWorldAccessibleIfNeeded(updatesDir, false);

                    final File finalFile = new File(updatesDir, "FilmKit-v" + info.versionCode + ".apk");
                    if (finalFile.exists()
                            && isValidDownloadedApk(appContext, finalFile)
                            && verifySha256IfProvided(finalFile, info.sha256)) {
                        ensureWorldAccessibleIfNeeded(finalFile, true);
                        final long cachedLen = finalFile.length();
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                if (!cancelFlag.get()) {
                                    callback.onProgress(cachedLen, cachedLen);
                                    callback.onSuccess(finalFile);
                                }
                            }
                        });
                        return;
                    }

                    cleanupStaleFiles(updatesDir, finalFile.getName());

                    partFile = new File(updatesDir, finalFile.getName() + ".part");
                    if (partFile.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        partFile.delete();
                    }

                    OkHttpClient client = ApiClient.getInstance().getStrictOkHttpClient()
                            .newBuilder()
                            .connectTimeout(20, TimeUnit.SECONDS)
                            .readTimeout(60, TimeUnit.SECONDS)
                            .build();
                    Request request = new Request.Builder()
                            .url(info.apkUrl.trim())
                            .cacheControl(CacheControl.FORCE_NETWORK)
                            .header("User-Agent", USER_AGENT)
                            .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                            .build();

                    Call call = client.newCall(request);
                    activeDownloadCall = call;
                    response = call.execute();
                    if (!response.isSuccessful()) {
                        throw new IOException("Tải APK lỗi HTTP " + response.code());
                    }
                    ResponseBody body = response.body();
                    if (body == null) {
                        throw new IOException("Không nhận được dữ liệu APK");
                    }

                    final long totalBytes = body.contentLength();
                    long downloaded = 0L;
                    long lastNotifyMs = 0L;

                    InputStream in = body.byteStream();
                    FileOutputStream out = null;
                    try {
                        out = new FileOutputStream(partFile);
                        byte[] buf = new byte[16 * 1024];
                        int read;
                        while ((read = in.read(buf)) != -1) {
                            if (cancelFlag.get() || Thread.currentThread().isInterrupted()) {
                                throw new IOException("Đã hủy tải xuống");
                            }
                            out.write(buf, 0, read);
                            downloaded += read;

                            long now = System.currentTimeMillis();
                            if (now - lastNotifyMs >= PROGRESS_THROTTLE_MS) {
                                lastNotifyMs = now;
                                final long dlSnapshot = downloaded;
                                mainHandler.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (!cancelFlag.get()) {
                                            callback.onProgress(dlSnapshot, totalBytes);
                                        }
                                    }
                                });
                            }
                        }
                        out.flush();
                    } finally {
                        if (out != null) {
                            try {
                                out.close();
                            } catch (IOException ignored) {
                            }
                        }
                        try {
                            in.close();
                        } catch (IOException ignored) {
                        }
                    }

                    if (cancelFlag.get()) {
                        //noinspection ResultOfMethodCallIgnored
                        partFile.delete();
                        return;
                    }

                    if (!isValidDownloadedApk(appContext, partFile)) {
                        //noinspection ResultOfMethodCallIgnored
                        partFile.delete();
                        throw new IOException("Tệp APK tải về bị lỗi hoặc sai gói ứng dụng");
                    }
                    if (!verifySha256IfProvided(partFile, info.sha256)) {
                        //noinspection ResultOfMethodCallIgnored
                        partFile.delete();
                        throw new IOException("Tệp APK tải về không khớp chữ ký kiểm tra SHA-256 (có thể bị hỏng hoặc giả mạo)");
                    }

                    if (finalFile.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        finalFile.delete();
                    }
                    if (!partFile.renameTo(finalFile)) {
                        throw new IOException("Không thể lưu tệp APK cài đặt");
                    }
                    ensureWorldAccessibleIfNeeded(finalFile, true);

                    final long finalSize = finalFile.length();
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!cancelFlag.get()) {
                                callback.onProgress(finalSize, totalBytes > 0 ? totalBytes : finalSize);
                                callback.onSuccess(finalFile);
                            }
                        }
                    });
                } catch (Exception e) {
                    if (partFile != null && partFile.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        partFile.delete();
                    }
                    if (!cancelFlag.get()) {
                        String msg = (e.getMessage() != null && !e.getMessage().trim().isEmpty())
                                ? e.getMessage().trim()
                                : "Tải tệp cập nhật APK thất bại";
                        postDownloadError(callback, msg, cancelFlag);
                    }
                } finally {
                    activeDownloadCall = null;
                    if (response != null) {
                        try {
                            response.close();
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        });
    }

    public void cancelDownload() {
        if (downloadCancelFlag != null) {
            downloadCancelFlag.set(true);
        }
        Call call = activeDownloadCall;
        if (call != null) {
            try {
                call.cancel();
            } catch (Exception ignored) {
            }
            activeDownloadCall = null;
        }
        if (downloadFuture != null) {
            downloadFuture.cancel(true);
            downloadFuture = null;
        }
    }

    public void shutdown() {
        cancelDownload();
        executor.shutdownNow();
        mainHandler.removeCallbacksAndMessages(null);
    }

    /**
     * Launches the Android APK installer.
     * Returns true if install intent was launched; returns false if user was directed to
     * enable "Install unknown apps" permission first (Android 8.0+ / API 26+).
     */
    public static boolean installApk(@NonNull Activity activity, @NonNull File apkFile) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!activity.getPackageManager().canRequestPackageInstalls()) {
                Intent permIntent = new Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + activity.getPackageName()));
                permIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                activity.startActivity(permIntent);
                return false;
            }
        }

        Uri apkUri;
        Intent intent = new Intent(Intent.ACTION_VIEW);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            apkUri = FileProvider.getUriForFile(
                    activity,
                    BuildConfig.APPLICATION_ID + ".fileprovider",
                    apkFile);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            ensureWorldAccessibleIfNeeded(apkFile, true);
            apkUri = Uri.fromFile(apkFile);
        }
        intent.setDataAndType(apkUri, "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity.startActivity(intent);
        return true;
    }

    private static boolean isValidDownloadedApk(@NonNull Context context, @NonNull File apkFile) {
        if (!apkFile.isFile() || apkFile.length() < 64 * 1024) {
            return false;
        }
        byte[] header = new byte[4];
        FileInputStream fis = null;
        try {
            fis = new FileInputStream(apkFile);
            int read = fis.read(header);
            if (!hasZipApkMagic(header, read)) {
                return false;
            }
        } catch (IOException e) {
            return false;
        } finally {
            if (fis != null) {
                try {
                    fis.close();
                } catch (IOException ignored) {
                }
            }
        }
        try {
            PackageManager pm = context.getPackageManager();
            PackageInfo pkgInfo = pm != null ? pm.getPackageArchiveInfo(apkFile.getAbsolutePath(), 0) : null;
            if (pkgInfo != null && pkgInfo.packageName != null && !pkgInfo.packageName.isEmpty()) {
                return BuildConfig.APPLICATION_ID.equals(pkgInfo.packageName);
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    public static boolean verifySha256IfProvided(@NonNull File file, @Nullable String expectedHex) {
        if (expectedHex == null || expectedHex.trim().isEmpty()) {
            return true;
        }
        String cleanExpected = expectedHex.trim().toLowerCase(Locale.US);
        if (cleanExpected.length() != 64) {
            return false;
        }
        String actual = computeFileSha256(file);
        return cleanExpected.equals(actual);
    }

    @NonNull
    public static String computeFileSha256(@NonNull File file) {
        FileInputStream fis = null;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            fis = new FileInputStream(file);
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = fis.read(buf)) != -1) {
                md.update(buf, 0, n);
            }
            byte[] digest = md.digest();
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format(Locale.US, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        } finally {
            if (fis != null) {
                try {
                    fis.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    @NonNull
    private static File resolveUpdatesDir(@NonNull Context context) {
        try {
            if (Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
                File ext = context.getExternalFilesDir("updates");
                if (ext != null) {
                    return ext;
                }
            }
        } catch (Throwable ignored) {
        }
        return new File(context.getCacheDir(), "updates");
    }

    private static void ensureWorldAccessibleIfNeeded(@NonNull File file, boolean isApkFile) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            try {
                if (isApkFile) {
                    //noinspection ResultOfMethodCallIgnored
                    file.setReadable(true, false);
                } else {
                    //noinspection ResultOfMethodCallIgnored
                    file.setExecutable(true, false);
                    //noinspection ResultOfMethodCallIgnored
                    file.setReadable(true, false);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void cleanupStaleFiles(@NonNull File dir, @NonNull String keepName) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f != null && f.isFile() && !keepName.equals(f.getName())) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    private static String readLimitedUtf8(@NonNull InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try {
            byte[] buf = new byte[4096];
            int total = 0;
            int n;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > maxBytes) {
                    throw new IOException("Tệp version.json quá lớn");
                }
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), "UTF-8");
        } finally {
            try {
                in.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static String getJsonString(@NonNull JsonObject obj, @NonNull String key) {
        if (!obj.has(key)) return "";
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) return "";
        String val = el.getAsString();
        return val != null ? val : "";
    }

    private static int getJsonInt(@NonNull JsonObject obj, @NonNull String key, int defaultVal) {
        if (!obj.has(key)) return defaultVal;
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) return defaultVal;
        try {
            return el.getAsInt();
        } catch (Exception e) {
            return defaultVal;
        }
    }

    private void postCheckError(@NonNull final CheckCallback callback, @NonNull final String message) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onError(message);
            }
        });
    }

    private void postDownloadError(
            @NonNull final DownloadCallback callback,
            @NonNull final String message,
            @NonNull final AtomicBoolean cancelFlag) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (!cancelFlag.get()) {
                    callback.onError(message);
                }
            }
        });
    }
}
