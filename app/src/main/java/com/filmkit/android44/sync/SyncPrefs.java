package com.filmkit.android44.sync;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Persists Firebase cloud sync session, profile settings, and local deletion tombstones
 * without touching or resetting local SQLite watch history.
 */
public final class SyncPrefs {
    private static final String PREF_NAME = "filmkit_sync_prefs";

    private static final String KEY_UID = "firebase_uid";
    private static final String KEY_EMAIL = "firebase_email";
    private static final String KEY_USERNAME = "firebase_username";
    private static final String KEY_ID_TOKEN = "firebase_id_token";
    private static final String KEY_REFRESH_TOKEN = "firebase_refresh_token";
    private static final String KEY_TOKEN_EXPIRES_AT = "firebase_token_expires_at_ms";

    // Legacy v2.0.0 keys cleaned up on logout/new login
    private static final String LEGACY_KEY_TOKEN = "github_token";
    private static final String LEGACY_KEY_USERNAME = "github_username";
    private static final String LEGACY_KEY_DISPLAY_NAME = "github_display_name";
    private static final String LEGACY_KEY_GIST_ID = "github_gist_id";
    private static final String LEGACY_KEY_OAUTH_CLIENT_ID = "github_oauth_client_id";

    private static final String KEY_PROFILE_NAME = "sync_profile_name";
    private static final String KEY_AUTO_SYNC = "auto_sync_enabled";
    private static final String KEY_LAST_SYNC_AT = "last_sync_at_ms";
    private static final String KEY_LAST_SYNC_STATUS = "last_sync_status";
    private static final String KEY_DIRTY = "local_dirty";
    private static final String KEY_DELETED_HISTORY = "deleted_history_json";
    private static final String KEY_DELETED_FAVORITES = "deleted_favorites_json";

    private static final Gson GSON = new Gson();
    private static final Type TOMBSTONE_MAP_TYPE = new TypeToken<LinkedHashMap<String, Long>>() {}.getType();

    private final SharedPreferences prefs;

    public SyncPrefs(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public boolean isLoggedIn() {
        return !getUid().isEmpty() && !getRefreshToken().isEmpty() && !getUsername().isEmpty();
    }

    public String getUid() {
        String s = prefs.getString(KEY_UID, "");
        return s != null ? s.trim() : "";
    }

    public String getEmail() {
        String s = prefs.getString(KEY_EMAIL, "");
        return s != null ? s.trim() : "";
    }

    public String getUsername() {
        String u = prefs.getString(KEY_USERNAME, "");
        return u != null ? u.trim() : "";
    }

    public String getIdToken() {
        String t = prefs.getString(KEY_ID_TOKEN, "");
        return t != null ? t.trim() : "";
    }

    public String getRefreshToken() {
        String t = prefs.getString(KEY_REFRESH_TOKEN, "");
        return t != null ? t.trim() : "";
    }

    public long getTokenExpiresAtMs() {
        return prefs.getLong(KEY_TOKEN_EXPIRES_AT, 0L);
    }

    public String getProfileName() {
        return SyncSnapshot.normalizeProfileName(prefs.getString(KEY_PROFILE_NAME, "default"));
    }

    public void setProfileName(String profileName) {
        prefs.edit().putString(KEY_PROFILE_NAME, SyncSnapshot.normalizeProfileName(profileName)).apply();
    }

    public boolean isAutoSyncEnabled() {
        return prefs.getBoolean(KEY_AUTO_SYNC, true);
    }

    public void setAutoSyncEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_SYNC, enabled).apply();
    }

    public long getLastSyncAtMs() {
        return prefs.getLong(KEY_LAST_SYNC_AT, 0L);
    }

    public String getLastSyncStatus() {
        String s = prefs.getString(KEY_LAST_SYNC_STATUS, "");
        return s != null ? s : "";
    }

    public boolean isDirty() {
        return prefs.getBoolean(KEY_DIRTY, false);
    }

    public void markDirty() {
        prefs.edit().putBoolean(KEY_DIRTY, true).apply();
    }

    public void saveSyncOutcome(long syncedAtMs, String status, boolean stillDirty) {
        prefs.edit()
                .putLong(KEY_LAST_SYNC_AT, syncedAtMs)
                .putString(KEY_LAST_SYNC_STATUS, status != null ? status : "")
                .putBoolean(KEY_DIRTY, stillDirty)
                .apply();
    }

    public void saveSession(FirebaseSyncClient.AuthSession session, String profileName) {
        if (session == null) return;
        String normProfile = SyncSnapshot.normalizeProfileName(profileName);
        prefs.edit()
                .putString(KEY_UID, session.uid)
                .putString(KEY_EMAIL, session.email)
                .putString(KEY_USERNAME, session.username)
                .putString(KEY_ID_TOKEN, session.idToken)
                .putString(KEY_REFRESH_TOKEN, session.refreshToken)
                .putLong(KEY_TOKEN_EXPIRES_AT, session.expiresAtMs)
                .putString(KEY_PROFILE_NAME, normProfile)
                .putBoolean(KEY_DIRTY, true)
                .remove(LEGACY_KEY_TOKEN)
                .remove(LEGACY_KEY_USERNAME)
                .remove(LEGACY_KEY_DISPLAY_NAME)
                .remove(LEGACY_KEY_GIST_ID)
                .remove(LEGACY_KEY_OAUTH_CLIENT_ID)
                .apply();
    }

    public void updateTokens(String idToken, String refreshToken, long expiresAtMs) {
        SharedPreferences.Editor editor = prefs.edit()
                .putString(KEY_ID_TOKEN, idToken != null ? idToken.trim() : "")
                .putLong(KEY_TOKEN_EXPIRES_AT, expiresAtMs);
        if (refreshToken != null && !refreshToken.trim().isEmpty()) {
            editor.putString(KEY_REFRESH_TOKEN, refreshToken.trim());
        }
        editor.apply();
    }

    public void clearSession() {
        prefs.edit()
                .remove(KEY_UID)
                .remove(KEY_EMAIL)
                .remove(KEY_USERNAME)
                .remove(KEY_ID_TOKEN)
                .remove(KEY_REFRESH_TOKEN)
                .remove(KEY_TOKEN_EXPIRES_AT)
                .remove(LEGACY_KEY_TOKEN)
                .remove(LEGACY_KEY_USERNAME)
                .remove(LEGACY_KEY_DISPLAY_NAME)
                .remove(LEGACY_KEY_GIST_ID)
                .remove(LEGACY_KEY_OAUTH_CLIENT_ID)
                .remove(KEY_LAST_SYNC_AT)
                .remove(KEY_LAST_SYNC_STATUS)
                .putBoolean(KEY_DIRTY, false)
                .apply();
    }

    public synchronized Map<String, Long> getDeletedHistoryMap() {
        return readMap(KEY_DELETED_HISTORY);
    }

    public synchronized void setDeletedHistoryMap(Map<String, Long> map) {
        writeMap(KEY_DELETED_HISTORY, map);
    }

    public synchronized void recordHistoryDeleted(String slug, long deletedAtMs) {
        if (slug == null || slug.trim().isEmpty()) return;
        Map<String, Long> map = readMap(KEY_DELETED_HISTORY);
        map.put(slug.trim(), deletedAtMs);
        writeMap(KEY_DELETED_HISTORY, map);
        markDirty();
    }

    public synchronized void clearHistoryDeleted(String slug) {
        if (slug == null || slug.trim().isEmpty()) return;
        Map<String, Long> map = readMap(KEY_DELETED_HISTORY);
        if (map.remove(slug.trim()) != null) {
            writeMap(KEY_DELETED_HISTORY, map);
        }
    }

    public synchronized Map<String, Long> getDeletedFavoritesMap() {
        return readMap(KEY_DELETED_FAVORITES);
    }

    public synchronized void setDeletedFavoritesMap(Map<String, Long> map) {
        writeMap(KEY_DELETED_FAVORITES, map);
    }

    public synchronized void recordFavoriteDeleted(String slug, long deletedAtMs) {
        if (slug == null || slug.trim().isEmpty()) return;
        Map<String, Long> map = readMap(KEY_DELETED_FAVORITES);
        map.put(slug.trim(), deletedAtMs);
        writeMap(KEY_DELETED_FAVORITES, map);
        markDirty();
    }

    public synchronized void clearFavoriteDeleted(String slug) {
        if (slug == null || slug.trim().isEmpty()) return;
        Map<String, Long> map = readMap(KEY_DELETED_FAVORITES);
        if (map.remove(slug.trim()) != null) {
            writeMap(KEY_DELETED_FAVORITES, map);
        }
    }

    private Map<String, Long> readMap(String key) {
        String json = prefs.getString(key, "");
        if (json == null || json.trim().isEmpty()) {
            return new LinkedHashMap<>();
        }
        try {
            Map<String, Long> parsed = GSON.fromJson(json, TOMBSTONE_MAP_TYPE);
            return parsed != null ? new LinkedHashMap<>(parsed) : new LinkedHashMap<String, Long>();
        } catch (Exception ignored) {
            return new LinkedHashMap<>();
        }
    }

    private void writeMap(String key, Map<String, Long> map) {
        String json = (map == null || map.isEmpty()) ? "" : GSON.toJson(map);
        prefs.edit().putString(key, json).apply();
    }
}
