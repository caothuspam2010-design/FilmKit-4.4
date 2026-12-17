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
 * Coordinates login, logout, automatic debounced background sync, and manual sync
 * between local SQLite (DatabaseHelper) and the user's private GitHub Gist.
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
        void onSuccess(GitHubSyncClient.AccountInfo account, SyncResult initialSync);

        void onError(String message);
    }

    public interface SyncCallback {
        void onSuccess(SyncResult result);

        void onError(String message);
    }

    public interface SyncStateListener {
        void onSyncStateChanged();
    }

    private static CloudSyncManager instance;

    private final Context appContext;
    private final DatabaseHelper dbHelper;
    private final SyncPrefs prefs;
    private final GitHubSyncClient githubClient;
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
        this.githubClient = new GitHubSyncClient();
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

    public GitHubSyncClient getGitHubClient() {
        return githubClient;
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

    public void loginWithToken(final String rawToken, final String profileName, final LoginCallback callback) {
        final String cleanProfile = SyncSnapshot.normalizeProfileName(profileName);
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final GitHubSyncClient.AccountInfo account = githubClient.verifyToken(rawToken);
                    prefs.saveSession(rawToken, account.username, account.displayName, cleanProfile);
                    final SyncResult syncResult = executeSyncInternal(true);
                    notifyListeners();
                    if (callback != null) {
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                callback.onSuccess(account, syncResult);
                            }
                        });
                    }
                } catch (Exception e) {
                    final String msg = safeErrorMessage(e, "Không thể đăng nhập tài khoản GitHub");
                    AppErrorLogger.logError(appContext, AppErrorLogger.CATEGORY_SOURCE,
                            "Cloud Login Error", msg, "Profile: " + cleanProfile);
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
        String token = prefs.getAccessToken();
        String username = prefs.getUsername();
        String profile = prefs.getProfileName();
        String cachedGistId = prefs.getGistId();

        if (token.isEmpty() || username.isEmpty()) {
            throw new IllegalStateException("Chưa có phiên đăng nhập hợp lệ");
        }

        long now = System.currentTimeMillis();
        SyncSnapshot localSnapshot = buildLocalSnapshot(username, profile, now);
        GitHubSyncClient.RemoteBackup remoteBackup = githubClient.fetchBackup(token, cachedGistId, profile);

        String activeGistId = (remoteBackup != null && remoteBackup.gistId != null) ? remoteBackup.gistId : "";
        SyncSnapshot remoteSnapshot = remoteBackup != null ? remoteBackup.snapshot : null;

        SyncSnapshot merged = SyncMergeEngine.merge(localSnapshot, remoteSnapshot, now);

        // Apply merged data back to local SQLite & tombstones if anything changed locally
        if (SyncMergeEngine.hasMeaningfulDifference(localSnapshot, merged)) {
            dbHelper.replaceWithMergedSnapshot(merged);
            prefs.setDeletedHistoryMap(merged.deletedHistory);
            prefs.setDeletedFavoritesMap(merged.deletedFavorites);
        }

        boolean needsUpload = forceUpload
                || activeGistId.isEmpty()
                || remoteSnapshot == null
                || SyncMergeEngine.hasMeaningfulDifference(merged, remoteSnapshot);

        boolean uploaded = false;
        if (needsUpload) {
            String savedGistId = githubClient.saveBackup(token, activeGistId, profile, merged);
            if (savedGistId != null && !savedGistId.isEmpty()) {
                prefs.setGistId(savedGistId);
            }
            uploaded = true;
        } else if (!activeGistId.isEmpty() && !activeGistId.equals(cachedGistId)) {
            prefs.setGistId(activeGistId);
        }

        int histCount = merged.history != null ? merged.history.size() : 0;
        int favCount = merged.favorites != null ? merged.favorites.size() : 0;
        String summary = "Đã đồng bộ • " + histCount + " phim đang xem • " + favCount + " yêu thích";
        prefs.saveSyncOutcome(now, summary, false);
        return new SyncResult(histCount, favCount, uploaded, now, summary);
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
        return local;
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
        // Never leak GitHub tokens in any error display or log
        msg = msg.replaceAll("(?i)(gh[pousr]_[A-Za-z0-9_]+|github_pat_[A-Za-z0-9_]+|Bearer\\s+\\S+)", "[REDACTED]");
        return msg;
    }
}
