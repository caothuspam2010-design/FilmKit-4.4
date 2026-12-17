package com.filmkit.android44.sync;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.filmkit.android44.db.DatabaseHelper;
import com.filmkit.android44.model.WatchHistoryItem;
import com.filmkit.android44.util.AppErrorLogger;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Coordinates username/password registration, login, password management,
 * profile listing/deletion, silent token refresh, automatic debounced background sync,
 * and manual sync between local SQLite (DatabaseHelper) and Cloud Firestore.
 */
public final class CloudSyncManager {
    private static final long MIN_AUTO_PULL_INTERVAL_MS = 60L * 1000L;
    private static final long PLAYBACK_DEBOUNCE_MS = 4000L;

    public static final class SyncResult {
        public final int historyCount;
        public final int favoriteCount;
        public final boolean uploaded;
        public final long syncedAtMs;
        public final String summary;

        public SyncResult(int historyCount, int favoriteCount, boolean uploaded, long syncedAtMs, String summary) {
            this.historyCount = historyCount;
            this.favoriteCount = favoriteCount;
            this.uploaded = uploaded;
            this.syncedAtMs = syncedAtMs;
            this.summary = summary;
        }
    }

    public interface LoginCallback {
        void onSuccess(FirebaseSyncClient.AuthSession session, SyncResult initialSync);

        void onError(String message);
    }

    public interface SyncCallback {
        void onSuccess(SyncResult result);

        void onError(String message);
    }

    public interface ProfilesCallback {
        void onSuccess(List<FirebaseSyncClient.ProfileSummary> profiles);

        void onError(String message);
    }

    public interface SimpleCallback {
        void onSuccess(String message);

        void onError(String message);
    }

    public interface SyncStateListener {
        void onSyncStateChanged();
    }

    private static CloudSyncManager instance;

    private final Context appContext;
    private final DatabaseHelper dbHelper;
    private final SyncPrefs prefs;
    private final FirebaseSyncClient firebaseClient;
    private final ExecutorService executor;
    private final Handler mainHandler;
    private final CopyOnWriteArrayList<SyncStateListener> listeners = new CopyOnWriteArrayList<>();
    private final AtomicBoolean syncInFlight = new AtomicBoolean(false);

    private final Runnable debouncedSyncRunnable = new Runnable() {
        @Override
        public void run() {
            syncInBackgroundIfNeeded(true);
        }
    };

    private CloudSyncManager(Context context) {
        this.appContext = context.getApplicationContext();
        this.dbHelper = DatabaseHelper.getInstance(this.appContext);
        this.prefs = new SyncPrefs(this.appContext);
        this.firebaseClient = new FirebaseSyncClient();
        this.executor = Executors.newSingleThreadExecutor();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public static synchronized CloudSyncManager getInstance(Context context) {
        if (instance == null) {
            instance = new CloudSyncManager(context);
        }
        return instance;
    }

    public SyncPrefs getPrefs() {
        return prefs;
    }

    public boolean isLoggedIn() {
        return prefs.isLoggedIn();
    }

    public boolean isSyncing() {
        return syncInFlight.get();
    }

    public void addListener(SyncStateListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(SyncStateListener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    public void notifyHistorySavedLocally(String slug) {
        if (slug != null && !slug.trim().isEmpty()) {
            prefs.clearHistoryDeleted(slug);
        }
        prefs.markDirty();
        if (prefs.isLoggedIn() && prefs.isAutoSyncEnabled()) {
            scheduleDebouncedSync();
        }
    }

    public void notifyEpisodeWatchedLocally(String movieSlug, String episodeSlug) {
        if (movieSlug == null || movieSlug.trim().isEmpty()
                || episodeSlug == null || episodeSlug.trim().isEmpty()) {
            return;
        }
        dbHelper.markEpisodeWatched(movieSlug, episodeSlug, System.currentTimeMillis());
        prefs.markDirty();
        if (prefs.isLoggedIn() && prefs.isAutoSyncEnabled()) {
            scheduleDebouncedSync();
        }
    }

    public void notifyHistoryDeletedLocally(String slug) {
        if (slug != null && !slug.trim().isEmpty()) {
            prefs.recordHistoryDeleted(slug, System.currentTimeMillis());
        }
        if (prefs.isLoggedIn() && prefs.isAutoSyncEnabled()) {
            scheduleDebouncedSync();
        }
    }

    public void notifyAllHistoryClearedLocally(List<WatchHistoryItem> clearedItems) {
        long now = System.currentTimeMillis();
        if (clearedItems != null) {
            for (WatchHistoryItem item : clearedItems) {
                if (item != null && item.getSlug() != null && !item.getSlug().trim().isEmpty()) {
                    prefs.recordHistoryDeleted(item.getSlug(), now);
                }
            }
        }
        prefs.markDirty();
        if (prefs.isLoggedIn() && prefs.isAutoSyncEnabled()) {
            syncInBackgroundIfNeeded(true);
        }
    }

    public void notifyFavoriteAddedLocally(String slug) {
        if (slug != null && !slug.trim().isEmpty()) {
            prefs.clearFavoriteDeleted(slug);
        }
        prefs.markDirty();
        if (prefs.isLoggedIn() && prefs.isAutoSyncEnabled()) {
            scheduleDebouncedSync();
        }
    }

    public void notifyFavoriteRemovedLocally(String slug) {
        if (slug != null && !slug.trim().isEmpty()) {
            prefs.recordFavoriteDeleted(slug, System.currentTimeMillis());
        }
        if (prefs.isLoggedIn() && prefs.isAutoSyncEnabled()) {
            scheduleDebouncedSync();
        }
    }

    public void scheduleDebouncedSync() {
        mainHandler.removeCallbacks(debouncedSyncRunnable);
        mainHandler.postDelayed(debouncedSyncRunnable, PLAYBACK_DEBOUNCE_MS);
    }

    public void flushSyncNowAsync() {
        mainHandler.removeCallbacks(debouncedSyncRunnable);
        if (prefs.isLoggedIn() && prefs.isAutoSyncEnabled()) {
            syncInBackgroundIfNeeded(true);
        }
    }

    public void syncOnAppStartOrResume(boolean forcePull) {
        if (!prefs.isLoggedIn() || !prefs.isAutoSyncEnabled()) {
            return;
        }
        long elapsed = System.currentTimeMillis() - prefs.getLastSyncAtMs();
        if (forcePull || prefs.isDirty() || elapsed >= MIN_AUTO_PULL_INTERVAL_MS) {
            syncInBackgroundIfNeeded(false);
        }
    }

    public void authenticateWithPassword(final String rawAccount, final String password,
                                         final String profileName, final boolean registerNew,
                                         final LoginCallback callback) {
        final String cleanProfile = SyncSnapshot.normalizeProfileName(profileName);
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final FirebaseSyncClient.AuthSession session = registerNew
                            ? firebaseClient.signUp(rawAccount, password)
                            : firebaseClient.signIn(rawAccount, password);
                    prefs.saveSession(session, cleanProfile);
                    final SyncResult syncResult = executeSyncInternal(true);
                    notifyListeners();
                    if (callback != null) {
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                callback.onSuccess(session, syncResult);
                            }
                        });
                    }
                } catch (Exception e) {
                    final String fallback = registerNew
                            ? "Không thể đăng ký tài khoản mới"
                            : "Không thể đăng nhập tài khoản";
                    final String msg = safeErrorMessage(e, fallback);
                    AppErrorLogger.logError(appContext, AppErrorLogger.CATEGORY_SOURCE,
                            registerNew ? "Cloud Register Error" : "Cloud Login Error",
                            msg, "Profile: " + cleanProfile);
                    if (callback != null) {
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                callback.onError(msg);
                            }
                        });
                    }
                }
            }
        });
    }

    public void listCloudProfiles(final ProfilesCallback callback) {
        if (!prefs.isLoggedIn()) {
            if (callback != null) {
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        callback.onError("Bạn chưa đăng nhập");
                    }
                });
            }
            return;
        }
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    String uid = prefs.getUid();
                    String idToken = ensureFreshIdToken(System.currentTimeMillis(), false);
                    List<FirebaseSyncClient.ProfileSummary> list;
                    try {
                        list = firebaseClient.listProfiles(uid, idToken);
                    } catch (FirebaseSyncClient.AuthExpiredException expired) {
                        idToken = ensureFreshIdToken(System.currentTimeMillis(), true);
                        list = firebaseClient.listProfiles(uid, idToken);
                    }
                    final List<FirebaseSyncClient.ProfileSummary> finalList = list;
                    if (callback != null) {
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                callback.onSuccess(finalList);
                            }
                        });
                    }
                } catch (Exception e) {
                    final String msg = safeErrorMessage(e, "Không tải được danh sách hồ sơ");
                    if (callback != null) {
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                callback.onError(msg);
                            }
                        });
                    }
                }
            }
        });
    }

    public void deleteCloudProfile(final String profileName, final SimpleCallback callback) {
        if (!prefs.isLoggedIn()) {
            postSimpleError(callback, "Bạn chưa đăng nhập");
            return;
        }
        final String clean = SyncSnapshot.normalizeProfileName(profileName);
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    String uid = prefs.getUid();
                    String idToken = ensureFreshIdToken(System.currentTimeMillis(), false);
                    try {
                        firebaseClient.deleteProfile(uid, idToken, clean);
                    } catch (FirebaseSyncClient.AuthExpiredException expired) {
                        idToken = ensureFreshIdToken(System.currentTimeMillis(), true);
                        firebaseClient.deleteProfile(uid, idToken, clean);
                    }
                    if (clean.equals(prefs.getProfileName()) && !"default".equals(clean)) {
                        prefs.setProfileName("default");
                    }
                    notifyListeners();
                    postSimpleSuccess(callback, "Đã xóa hồ sơ '" + clean + "' trên đám mây");
                } catch (Exception e) {
                    postSimpleError(callback, safeErrorMessage(e, "Không xóa được hồ sơ"));
                }
            }
        });
    }

    public void changePassword(final String newPassword, final SimpleCallback callback) {
        if (!prefs.isLoggedIn()) {
            postSimpleError(callback, "Bạn chưa đăng nhập");
            return;
        }
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    String idToken = ensureFreshIdToken(System.currentTimeMillis(), true);
                    FirebaseSyncClient.AuthSession updated = firebaseClient.changePassword(idToken, newPassword);
                    prefs.updateTokens(updated.idToken, updated.refreshToken, updated.expiresAtMs);
                    postSimpleSuccess(callback, "Đã đổi mật khẩu thành công");
                } catch (Exception e) {
                    postSimpleError(callback, safeErrorMessage(e, "Đổi mật khẩu thất bại"));
                }
            }
        });
    }

    public void sendPasswordReset(final String rawEmail, final SimpleCallback callback) {
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    firebaseClient.sendPasswordResetEmail(rawEmail);
                    postSimpleSuccess(callback, "Đã gửi Email hướng dẫn đặt lại mật khẩu. Hãy kiểm tra hộp thư (kể cả Spam).");
                } catch (Exception e) {
                    postSimpleError(callback, safeErrorMessage(e, "Không gửi được Email đặt lại mật khẩu"));
                }
            }
        });
    }

    public void deleteCloudAccount(final SimpleCallback callback) {
        if (!prefs.isLoggedIn()) {
            postSimpleError(callback, "Bạn chưa đăng nhập");
            return;
        }
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    String uid = prefs.getUid();
                    String idToken = ensureFreshIdToken(System.currentTimeMillis(), true);
                    firebaseClient.deleteAccount(uid, idToken);
                    mainHandler.removeCallbacks(debouncedSyncRunnable);
                    prefs.clearSession();
                    notifyListeners();
                    postSimpleSuccess(callback, "Đã xóa vĩnh viễn tài khoản đám mây (lịch sử trên máy này vẫn được giữ nguyên)");
                } catch (Exception e) {
                    postSimpleError(callback, safeErrorMessage(e, "Không thể xóa tài khoản"));
                }
            }
        });
    }

    public void syncNow(final boolean forceUpload, final SyncCallback callback) {
        if (!prefs.isLoggedIn()) {
            if (callback != null) {
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        callback.onError("Bạn chưa đăng nhập tài khoản sao lưu");
                    }
                });
            }
            return;
        }
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final SyncResult result = executeSyncInternal(forceUpload);
                    notifyListeners();
                    if (callback != null) {
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                callback.onSuccess(result);
                            }
                        });
                    }
                } catch (Exception e) {
                    final String msg = safeErrorMessage(e, "Lỗi đồng bộ đám mây");
                    prefs.saveSyncOutcome(prefs.getLastSyncAtMs(), "Lỗi đồng bộ: " + msg, true);
                    AppErrorLogger.logError(appContext, AppErrorLogger.CATEGORY_SOURCE,
                            "Cloud Sync Error", msg, "User: @" + prefs.getUsername());
                    notifyListeners();
                    if (callback != null) {
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                callback.onError(msg);
                            }
                        });
                    }
                }
            }
        });
    }

    public void switchProfileAndSync(final String newProfileName, final SyncCallback callback) {
        if (!prefs.isLoggedIn()) {
            if (callback != null) {
                callback.onError("Bạn chưa đăng nhập");
            }
            return;
        }
        prefs.setProfileName(newProfileName);
        prefs.markDirty();
        syncNow(true, callback);
    }

    public void logout() {
        mainHandler.removeCallbacks(debouncedSyncRunnable);
        prefs.clearSession();
        notifyListeners();
    }

    public String getFormattedLastSyncTime() {
        long ts = prefs.getLastSyncAtMs();
        if (ts <= 0L) {
            return "Chưa đồng bộ";
        }
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("HH:mm dd/MM", Locale.getDefault());
            return sdf.format(new Date(ts));
        } catch (Exception ignored) {
            return "Vừa xong";
        }
    }

    private void syncInBackgroundIfNeeded(final boolean forceUpload) {
        if (!prefs.isLoggedIn() || !syncInFlight.compareAndSet(false, true)) {
            return;
        }
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    executeSyncInternal(forceUpload);
                    notifyListeners();
                } catch (Exception e) {
                    String msg = safeErrorMessage(e, "Lỗi đồng bộ nền");
                    prefs.saveSyncOutcome(prefs.getLastSyncAtMs(), "Chờ đồng bộ: " + msg, true);
                    notifyListeners();
                } finally {
                    syncInFlight.set(false);
                }
            }
        });
    }

    private SyncResult executeSyncInternal(boolean forceUpload) throws Exception {
        String uid = prefs.getUid();
        String username = prefs.getUsername();
        String profile = prefs.getProfileName();

        if (uid.isEmpty() || username.isEmpty() || prefs.getRefreshToken().isEmpty()) {
            throw new IllegalStateException("Chưa có phiên đăng nhập hợp lệ");
        }

        long now = System.currentTimeMillis();
        String idToken = ensureFreshIdToken(now, false);

        SyncSnapshot localSnapshot = buildLocalSnapshot(username, profile, now);
        SyncSnapshot remoteSnapshot;
        try {
            remoteSnapshot = firebaseClient.fetchBackup(uid, idToken, profile);
        } catch (FirebaseSyncClient.AuthExpiredException expired) {
            idToken = ensureFreshIdToken(System.currentTimeMillis(), true);
            remoteSnapshot = firebaseClient.fetchBackup(uid, idToken, profile);
        }

        SyncSnapshot merged = SyncMergeEngine.merge(localSnapshot, remoteSnapshot, now);

        if (SyncMergeEngine.hasMeaningfulDifference(localSnapshot, merged)) {
            dbHelper.replaceWithMergedSnapshot(merged);
            prefs.setDeletedHistoryMap(merged.deletedHistory);
            prefs.setDeletedFavoritesMap(merged.deletedFavorites);
        }

        boolean needsUpload = forceUpload
                || remoteSnapshot == null
                || SyncMergeEngine.hasMeaningfulDifference(merged, remoteSnapshot);

        boolean uploaded = false;
        if (needsUpload) {
            try {
                firebaseClient.saveBackup(uid, idToken, username, profile, merged, now);
            } catch (FirebaseSyncClient.AuthExpiredException expired) {
                idToken = ensureFreshIdToken(System.currentTimeMillis(), true);
                firebaseClient.saveBackup(uid, idToken, username, profile, merged, now);
            }
            uploaded = true;
        }

        int histCount = merged.history != null ? merged.history.size() : 0;
        int favCount = merged.favorites != null ? merged.favorites.size() : 0;
        String summary = "Đã đồng bộ • " + histCount + " phim đang xem • " + favCount + " yêu thích";
        prefs.saveSyncOutcome(now, summary, false);
        return new SyncResult(histCount, favCount, uploaded, now, summary);
    }

    private String ensureFreshIdToken(long nowMs, boolean forceRefresh) throws Exception {
        String currentIdToken = prefs.getIdToken();
        if (!forceRefresh
                && !currentIdToken.isEmpty()
                && !FirebaseSyncClient.isTokenExpiringSoon(prefs.getTokenExpiresAtMs(), nowMs)) {
            return currentIdToken;
        }
        FirebaseSyncClient.AuthSession refreshed =
                firebaseClient.refreshIdToken(prefs.getRefreshToken(), prefs.getEmail());
        prefs.updateTokens(refreshed.idToken, refreshed.refreshToken, refreshed.expiresAtMs);
        return refreshed.idToken;
    }

    private SyncSnapshot buildLocalSnapshot(String username, String profile, long now) {
        SyncSnapshot local = new SyncSnapshot();
        local.schemaVersion = SyncSnapshot.CURRENT_SCHEMA_VERSION;
        local.exportedAt = now;
        local.accountName = username;
        local.profileName = profile;
        local.history = dbHelper.getAllHistory();
        local.favorites = dbHelper.getAllFavoriteEntries();
        local.deletedHistory = prefs.getDeletedHistoryMap();
        local.deletedFavorites = prefs.getDeletedFavoritesMap();
        local.watchedEpisodes = dbHelper.getAllWatchedEpisodesMap();
        return local;
    }

    private void postSimpleSuccess(final SimpleCallback cb, final String msg) {
        if (cb != null) {
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    cb.onSuccess(msg);
                }
            });
        }
    }

    private void postSimpleError(final SimpleCallback cb, final String msg) {
        if (cb != null) {
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    cb.onError(msg);
                }
            });
        }
    }

    private void notifyListeners() {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                for (SyncStateListener l : listeners) {
                    try {
                        l.onSyncStateChanged();
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
    }

    private static String safeErrorMessage(Throwable t, String fallback) {
        if (t == null || t.getMessage() == null || t.getMessage().trim().isEmpty()) {
            return fallback;
        }
        String msg = t.getMessage().trim();
        msg = msg.replaceAll("(?i)(Bearer\\s+\\S+|key=[A-Za-z0-9_-]+|eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+)", "[REDACTED]");
        return msg;
    }
}
