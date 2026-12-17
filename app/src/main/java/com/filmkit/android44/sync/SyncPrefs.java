package com.filmkit.android44.sync;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Persists cloud sync login session, profile settings, and local deletion tombstones
 * without touching or resetting local SQLite watch history.
 */
public final class SyncPrefs {
    private static final String PREF_NAME = "filmkit_sync_prefs";
    private static final String KEY_TOKEN = "github_token";
    private static final String KEY_USERNAME = "github_username";
    private static final String KEY_DISPLAY_NAME = "github_display_name";
    private static final String KEY_GIST_ID = "github_gist_id";
    private static final String KEY_PROFILE_NAME = "sync_profile_name";
    private static final String KEY_OAUTH_CLIENT_ID = "github_oauth_client_id";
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
        return !getAccessToken().isEmpty() && !getUsername().isEmpty();
    }

    public String getAccessToken() {
        String t = prefs.getString(KEY_TOKEN, "");
        return t != null ? t.trim() : "";
    }

    public String getUsername() {
        String u = prefs.getString(KEY_USERNAME, "");
        return u != null ? u.trim() : "";
    }

    public String getDisplayName() {
        String d = prefs.getString(KEY_DISPLAY_NAME, "");
        if (d == null || d.trim().isEmpty()) {
            return getUsername();
        }
        return d.trim();
    }

    public String getGistId() {
        String id = prefs.getString(KEY_GIST_ID, "");
        return id != null ? id.trim() : "";
    }

    public void setGistId(String gistId) {
        prefs.edit().putString(KEY_GIST_ID, gistId != null ? gistId.trim() : "").apply();
    }

    public String getProfileName() {
        return SyncSnapshot.normalizeProfileName(prefs.getString(KEY_PROFILE_NAME, "default"));
    }

    public void setProfileName(String profileName) {
        prefs.edit().putString(KEY_PROFILE_NAME, SyncSnapshot.normalizeProfileName(profileName)).apply();
    }

    public String getOAuthClientId() {
        String id = prefs.getString(KEY_OAUTH_CLIENT_ID, "");
        return id != null ? id.trim() : "";
    }

    public void setOAuthClientId(String clientId) {
        prefs.edit().putString(KEY_OAUTH_CLIENT_ID, clientId != null ? clientId.trim() : "").apply();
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

    public void saveSession(String token, String username, String displayName, String profileName) {
        String normProfile = SyncSnapshot.normalizeProfileName(profileName);
        String prevUser = getUsername();
        SharedPreferences.Editor editor = prefs.edit()
                .putString(KEY_TOKEN, token != null ? token.trim() : "")
                .putString(KEY_USERNAME, username != null ? username.trim() : "")
                .putString(KEY_DISPLAY_NAME, displayName != null ? displayName.trim() : "")
                .putString(KEY_PROFILE_NAME, normProfile)
                .putBoolean(KEY_DIRTY, true);
        if (!prevUser.equalsIgnoreCase(username != null ? username.trim() : "")) {
            editor.putString(KEY_GIST_ID, "");
        }
        editor.apply();
    }

    public void clearSession() {
        prefs.edit()
                .remove(KEY_TOKEN)
                .remove(KEY_USERNAME)
                .remove(KEY_DISPLAY_NAME)
                .remove(KEY_GIST_ID)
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
