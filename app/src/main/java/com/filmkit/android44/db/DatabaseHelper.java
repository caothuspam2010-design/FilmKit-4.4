package com.filmkit.android44.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.filmkit.android44.model.MovieItem;
import com.filmkit.android44.model.WatchHistoryItem;
import com.filmkit.android44.sync.SyncSnapshot;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class DatabaseHelper extends SQLiteOpenHelper {
    private static final String DATABASE_NAME = "filmkit.db";
    public static final int DATABASE_VERSION = 2;

    // Favorites table
    private static final String TABLE_FAVORITES = "favorites";
    private static final String COL_FAV_ID = "id";
    private static final String COL_FAV_SLUG = "slug";
    private static final String COL_FAV_NAME = "name";
    private static final String COL_FAV_ORIGIN_NAME = "origin_name";
    private static final String COL_FAV_POSTER_URL = "poster_url";
    private static final String COL_FAV_YEAR = "year";
    private static final String COL_FAV_EPISODE_CURRENT = "episode_current";
    private static final String COL_FAV_CREATED_AT = "created_at";

    // History table
    private static final String TABLE_HISTORY = "history";
    private static final String COL_HIST_ID = "id";
    private static final String COL_HIST_SLUG = "slug";
    private static final String COL_HIST_MOVIE_NAME = "movie_name";
    private static final String COL_HIST_POSTER_URL = "poster_url";
    private static final String COL_HIST_EPISODE_NAME = "episode_name";
    private static final String COL_HIST_EPISODE_SLUG = "episode_slug";
    private static final String COL_HIST_M3U8_URL = "m3u8_url";
    private static final String COL_HIST_POSITION_MS = "position_ms";
    private static final String COL_HIST_DURATION_MS = "duration_ms";
    private static final String COL_HIST_UPDATED_AT = "updated_at";

    // Watched episodes table (v2 — non-destructive migration)
    private static final String TABLE_WATCHED_EPISODES = "watched_episodes";
    private static final String COL_WE_ID = "id";
    private static final String COL_WE_MOVIE_SLUG = "movie_slug";
    private static final String COL_WE_EPISODE_SLUG = "episode_slug";
    private static final String COL_WE_WATCHED_AT = "watched_at";

    // Search history table (v2 — TV remote friendly recent queries)
    private static final String TABLE_SEARCH_HISTORY = "search_history";
    private static final String COL_SH_ID = "id";
    private static final String COL_SH_QUERY = "query";
    private static final String COL_SH_SEARCHED_AT = "searched_at";

    private static final int MAX_SEARCH_HISTORY = 15;

    private static DatabaseHelper instance;

    public static synchronized DatabaseHelper getInstance(Context context) {
        if (instance == null) {
            instance = new DatabaseHelper(context.getApplicationContext());
        }
        return instance;
    }

    private DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String createFavoritesTable = "CREATE TABLE IF NOT EXISTS " + TABLE_FAVORITES + " ("
                + COL_FAV_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_FAV_SLUG + " TEXT UNIQUE, "
                + COL_FAV_NAME + " TEXT, "
                + COL_FAV_ORIGIN_NAME + " TEXT, "
                + COL_FAV_POSTER_URL + " TEXT, "
                + COL_FAV_YEAR + " INTEGER, "
                + COL_FAV_EPISODE_CURRENT + " TEXT, "
                + COL_FAV_CREATED_AT + " INTEGER);";

        String createHistoryTable = "CREATE TABLE IF NOT EXISTS " + TABLE_HISTORY + " ("
                + COL_HIST_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_HIST_SLUG + " TEXT UNIQUE, "
                + COL_HIST_MOVIE_NAME + " TEXT, "
                + COL_HIST_POSTER_URL + " TEXT, "
                + COL_HIST_EPISODE_NAME + " TEXT, "
                + COL_HIST_EPISODE_SLUG + " TEXT, "
                + COL_HIST_M3U8_URL + " TEXT, "
                + COL_HIST_POSITION_MS + " INTEGER, "
                + COL_HIST_DURATION_MS + " INTEGER, "
                + COL_HIST_UPDATED_AT + " INTEGER);";

        db.execSQL(createFavoritesTable);
        db.execSQL(createHistoryTable);
        createV2Tables(db);
    }

    /**
     * Non-destructive incremental schema migration: NEVER drops existing favorites or history tables.
     */
    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            createV2Tables(db);
        }
    }

    static void createV2Tables(SQLiteDatabase db) {
        String createWatchedEpisodes = "CREATE TABLE IF NOT EXISTS " + TABLE_WATCHED_EPISODES + " ("
                + COL_WE_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_WE_MOVIE_SLUG + " TEXT NOT NULL, "
                + COL_WE_EPISODE_SLUG + " TEXT NOT NULL, "
                + COL_WE_WATCHED_AT + " INTEGER NOT NULL, "
                + "UNIQUE(" + COL_WE_MOVIE_SLUG + ", " + COL_WE_EPISODE_SLUG + "));";

        String createSearchHistory = "CREATE TABLE IF NOT EXISTS " + TABLE_SEARCH_HISTORY + " ("
                + COL_SH_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_SH_QUERY + " TEXT UNIQUE NOT NULL, "
                + COL_SH_SEARCHED_AT + " INTEGER NOT NULL);";

        db.execSQL(createWatchedEpisodes);
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_we_movie_slug ON " + TABLE_WATCHED_EPISODES
                + " (" + COL_WE_MOVIE_SLUG + ");");
        db.execSQL(createSearchHistory);
    }

    // FAVORITES OPERATIONS
    public synchronized boolean isFavorite(String slug) {
        if (slug == null || slug.trim().isEmpty()) return false;
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_FAVORITES, new String[]{COL_FAV_ID},
                COL_FAV_SLUG + "=?", new String[]{slug}, null, null, null);
        try {
            return cursor != null && cursor.getCount() > 0;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }

    public synchronized void addFavorite(MovieItem item) {
        addFavorite(item, System.currentTimeMillis());
    }

    public synchronized void addFavorite(MovieItem item, long createdAtMs) {
        if (item == null || item.getSlug() == null || item.getSlug().trim().isEmpty()) return;
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(COL_FAV_SLUG, item.getSlug());
        cv.put(COL_FAV_NAME, item.getName());
        cv.put(COL_FAV_ORIGIN_NAME, item.getOriginName());
        cv.put(COL_FAV_POSTER_URL, item.getPosterUrl());
        cv.put(COL_FAV_YEAR, item.getYear());
        cv.put(COL_FAV_EPISODE_CURRENT, item.getEpisodeCurrent());
        cv.put(COL_FAV_CREATED_AT, createdAtMs > 0 ? createdAtMs : System.currentTimeMillis());

        db.insertWithOnConflict(TABLE_FAVORITES, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public synchronized void removeFavorite(String slug) {
        if (slug == null || slug.trim().isEmpty()) return;
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_FAVORITES, COL_FAV_SLUG + "=?", new String[]{slug});
    }

    public synchronized List<MovieItem> getAllFavorites() {
        List<MovieItem> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_FAVORITES, null, null, null, null, null, COL_FAV_CREATED_AT + " DESC");
        try {
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    MovieItem item = new MovieItem();
                    item.setSlug(cursor.getString(cursor.getColumnIndexOrThrow(COL_FAV_SLUG)));
                    item.setName(cursor.getString(cursor.getColumnIndexOrThrow(COL_FAV_NAME)));
                    item.setOriginName(cursor.getString(cursor.getColumnIndexOrThrow(COL_FAV_ORIGIN_NAME)));
                    item.setPosterUrl(cursor.getString(cursor.getColumnIndexOrThrow(COL_FAV_POSTER_URL)));
                    item.setYear(cursor.getInt(cursor.getColumnIndexOrThrow(COL_FAV_YEAR)));
                    item.setEpisodeCurrent(cursor.getString(cursor.getColumnIndexOrThrow(COL_FAV_EPISODE_CURRENT)));
                    list.add(item);
                } while (cursor.moveToNext());
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return list;
    }

    public synchronized List<SyncSnapshot.FavoriteEntry> getAllFavoriteEntries() {
        List<SyncSnapshot.FavoriteEntry> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_FAVORITES, null, null, null, null, null, COL_FAV_CREATED_AT + " DESC");
        try {
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    SyncSnapshot.FavoriteEntry entry = new SyncSnapshot.FavoriteEntry(
                            cursor.getString(cursor.getColumnIndexOrThrow(COL_FAV_SLUG)),
                            cursor.getString(cursor.getColumnIndexOrThrow(COL_FAV_NAME)),
                            cursor.getString(cursor.getColumnIndexOrThrow(COL_FAV_ORIGIN_NAME)),
                            cursor.getString(cursor.getColumnIndexOrThrow(COL_FAV_POSTER_URL)),
                            cursor.getInt(cursor.getColumnIndexOrThrow(COL_FAV_YEAR)),
                            cursor.getString(cursor.getColumnIndexOrThrow(COL_FAV_EPISODE_CURRENT)),
                            cursor.getLong(cursor.getColumnIndexOrThrow(COL_FAV_CREATED_AT))
                    );
                    list.add(entry);
                } while (cursor.moveToNext());
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return list;
    }

    // HISTORY OPERATIONS
    public synchronized void saveHistory(WatchHistoryItem item) {
        if (item == null || item.getSlug() == null || item.getSlug().trim().isEmpty()) return;
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(COL_HIST_SLUG, item.getSlug());
        cv.put(COL_HIST_MOVIE_NAME, item.getMovieName());
        cv.put(COL_HIST_POSTER_URL, item.getPosterUrl());
        cv.put(COL_HIST_EPISODE_NAME, item.getEpisodeName());
        cv.put(COL_HIST_EPISODE_SLUG, item.getEpisodeSlug());
        cv.put(COL_HIST_M3U8_URL, item.getM3u8Url());
        cv.put(COL_HIST_POSITION_MS, item.getPositionMs());
        cv.put(COL_HIST_DURATION_MS, item.getDurationMs());
        cv.put(COL_HIST_UPDATED_AT, item.getUpdatedAt() > 0 ? item.getUpdatedAt() : System.currentTimeMillis());

        db.insertWithOnConflict(TABLE_HISTORY, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public synchronized WatchHistoryItem getHistoryBySlug(String slug) {
        if (slug == null || slug.trim().isEmpty()) return null;
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_HISTORY, null, COL_HIST_SLUG + "=?", new String[]{slug}, null, null, null);
        WatchHistoryItem item = null;
        try {
            if (cursor != null && cursor.moveToFirst()) {
                item = new WatchHistoryItem();
                item.setId(cursor.getLong(cursor.getColumnIndexOrThrow(COL_HIST_ID)));
                item.setSlug(cursor.getString(cursor.getColumnIndexOrThrow(COL_HIST_SLUG)));
                item.setMovieName(cursor.getString(cursor.getColumnIndexOrThrow(COL_HIST_MOVIE_NAME)));
                item.setPosterUrl(cursor.getString(cursor.getColumnIndexOrThrow(COL_HIST_POSTER_URL)));
                item.setEpisodeName(cursor.getString(cursor.getColumnIndexOrThrow(COL_HIST_EPISODE_NAME)));
                item.setEpisodeSlug(cursor.getString(cursor.getColumnIndexOrThrow(COL_HIST_EPISODE_SLUG)));
                item.setM3u8Url(cursor.getString(cursor.getColumnIndexOrThrow(COL_HIST_M3U8_URL)));
                item.setPositionMs(cursor.getLong(cursor.getColumnIndexOrThrow(COL_HIST_POSITION_MS)));
                item.setDurationMs(cursor.getLong(cursor.getColumnIndexOrThrow(COL_HIST_DURATION_MS)));
                item.setUpdatedAt(cursor.getLong(cursor.getColumnIndexOrThrow(COL_HIST_UPDATED_AT)));
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return item;
    }

    public synchronized List<WatchHistoryItem> getAllHistory() {
        List<WatchHistoryItem> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_HISTORY, null, null, null, null, null, COL_HIST_UPDATED_AT + " DESC");
        try {
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    WatchHistoryItem item = new WatchHistoryItem();
                    item.setId(cursor.getLong(cursor.getColumnIndexOrThrow(COL_HIST_ID)));
                    item.setSlug(cursor.getString(cursor.getColumnIndexOrThrow(COL_HIST_SLUG)));
                    item.setMovieName(cursor.getString(cursor.getColumnIndexOrThrow(COL_HIST_MOVIE_NAME)));
                    item.setPosterUrl(cursor.getString(cursor.getColumnIndexOrThrow(COL_HIST_POSTER_URL)));
                    item.setEpisodeName(cursor.getString(cursor.getColumnIndexOrThrow(COL_HIST_EPISODE_NAME)));
                    item.setEpisodeSlug(cursor.getString(cursor.getColumnIndexOrThrow(COL_HIST_EPISODE_SLUG)));
                    item.setM3u8Url(cursor.getString(cursor.getColumnIndexOrThrow(COL_HIST_M3U8_URL)));
                    item.setPositionMs(cursor.getLong(cursor.getColumnIndexOrThrow(COL_HIST_POSITION_MS)));
                    item.setDurationMs(cursor.getLong(cursor.getColumnIndexOrThrow(COL_HIST_DURATION_MS)));
                    item.setUpdatedAt(cursor.getLong(cursor.getColumnIndexOrThrow(COL_HIST_UPDATED_AT)));
                    list.add(item);
                } while (cursor.moveToNext());
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return list;
    }

    public synchronized void deleteHistory(String slug) {
        if (slug == null || slug.trim().isEmpty()) return;
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_HISTORY, COL_HIST_SLUG + "=?", new String[]{slug});
    }

    public synchronized void clearAllHistory() {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_HISTORY, null, null);
    }

    // WATCHED EPISODES OPERATIONS
    public synchronized void markEpisodeWatched(String movieSlug, String episodeSlug, long watchedAtMs) {
        if (movieSlug == null || movieSlug.trim().isEmpty()
                || episodeSlug == null || episodeSlug.trim().isEmpty()) {
            return;
        }
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(COL_WE_MOVIE_SLUG, movieSlug.trim());
        cv.put(COL_WE_EPISODE_SLUG, episodeSlug.trim());
        cv.put(COL_WE_WATCHED_AT, watchedAtMs > 0 ? watchedAtMs : System.currentTimeMillis());
        db.insertWithOnConflict(TABLE_WATCHED_EPISODES, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public synchronized Set<String> getWatchedEpisodeSlugs(String movieSlug) {
        Set<String> set = new LinkedHashSet<>();
        if (movieSlug == null || movieSlug.trim().isEmpty()) return set;
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_WATCHED_EPISODES,
                new String[]{COL_WE_EPISODE_SLUG},
                COL_WE_MOVIE_SLUG + "=?",
                new String[]{movieSlug.trim()},
                null, null, COL_WE_WATCHED_AT + " DESC");
        try {
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    String ep = cursor.getString(0);
                    if (ep != null && !ep.trim().isEmpty()) {
                        set.add(ep.trim());
                    }
                } while (cursor.moveToNext());
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return set;
    }

    public synchronized Map<String, List<String>> getAllWatchedEpisodesMap() {
        Map<String, List<String>> map = new LinkedHashMap<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_WATCHED_EPISODES,
                new String[]{COL_WE_MOVIE_SLUG, COL_WE_EPISODE_SLUG},
                null, null, null, null, COL_WE_WATCHED_AT + " DESC");
        try {
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    String mSlug = cursor.getString(0);
                    String eSlug = cursor.getString(1);
                    if (mSlug == null || mSlug.trim().isEmpty() || eSlug == null || eSlug.trim().isEmpty()) {
                        continue;
                    }
                    String mk = mSlug.trim();
                    List<String> list = map.get(mk);
                    if (list == null) {
                        list = new ArrayList<>();
                        map.put(mk, list);
                    }
                    if (!list.contains(eSlug.trim())) {
                        list.add(eSlug.trim());
                    }
                } while (cursor.moveToNext());
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return map;
    }

    // SEARCH HISTORY OPERATIONS
    public synchronized void saveSearchQuery(String query) {
        if (query == null) return;
        String trimmed = query.trim();
        if (trimmed.length() < 2) return;
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(COL_SH_QUERY, trimmed);
        cv.put(COL_SH_SEARCHED_AT, System.currentTimeMillis());
        db.insertWithOnConflict(TABLE_SEARCH_HISTORY, null, cv, SQLiteDatabase.CONFLICT_REPLACE);

        // Trim oldest entries beyond MAX_SEARCH_HISTORY
        db.execSQL("DELETE FROM " + TABLE_SEARCH_HISTORY + " WHERE " + COL_SH_ID + " NOT IN ("
                + "SELECT " + COL_SH_ID + " FROM " + TABLE_SEARCH_HISTORY
                + " ORDER BY " + COL_SH_SEARCHED_AT + " DESC LIMIT " + MAX_SEARCH_HISTORY + ");");
    }

    public synchronized List<String> getRecentSearchQueries(int limit) {
        List<String> list = new ArrayList<>();
        int safeLimit = Math.max(1, Math.min(limit, MAX_SEARCH_HISTORY));
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_SEARCH_HISTORY,
                new String[]{COL_SH_QUERY},
                null, null, null, null,
                COL_SH_SEARCHED_AT + " DESC",
                String.valueOf(safeLimit));
        try {
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    String q = cursor.getString(0);
                    if (q != null && !q.trim().isEmpty()) {
                        list.add(q.trim());
                    }
                } while (cursor.moveToNext());
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return list;
    }

    public synchronized void deleteSearchQuery(String query) {
        if (query == null || query.trim().isEmpty()) return;
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_SEARCH_HISTORY, COL_SH_QUERY + "=?", new String[]{query.trim()});
    }

    public synchronized void clearSearchHistory() {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_SEARCH_HISTORY, null, null);
    }

    /**
     * Atomically replaces local watch history, favorites, and watched episode markers with
     * a merged cloud snapshot, preserving original updatedAt/createdAt timestamps.
     */
    public synchronized void replaceWithMergedSnapshot(SyncSnapshot merged) {
        if (merged == null) return;
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(TABLE_HISTORY, null, null);
            if (merged.history != null) {
                for (WatchHistoryItem item : merged.history) {
                    if (item == null || item.getSlug() == null || item.getSlug().trim().isEmpty()) {
                        continue;
                    }
                    ContentValues cv = new ContentValues();
                    cv.put(COL_HIST_SLUG, item.getSlug());
                    cv.put(COL_HIST_MOVIE_NAME, item.getMovieName());
                    cv.put(COL_HIST_POSTER_URL, item.getPosterUrl());
                    cv.put(COL_HIST_EPISODE_NAME, item.getEpisodeName());
                    cv.put(COL_HIST_EPISODE_SLUG, item.getEpisodeSlug());
                    cv.put(COL_HIST_M3U8_URL, item.getM3u8Url());
                    cv.put(COL_HIST_POSITION_MS, item.getPositionMs());
                    cv.put(COL_HIST_DURATION_MS, item.getDurationMs());
                    cv.put(COL_HIST_UPDATED_AT, item.getUpdatedAt() > 0 ? item.getUpdatedAt() : System.currentTimeMillis());
                    db.insertWithOnConflict(TABLE_HISTORY, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                }
            }

            db.delete(TABLE_FAVORITES, null, null);
            if (merged.favorites != null) {
                for (SyncSnapshot.FavoriteEntry fav : merged.favorites) {
                    if (fav == null || fav.slug == null || fav.slug.trim().isEmpty()) {
                        continue;
                    }
                    ContentValues cv = new ContentValues();
                    cv.put(COL_FAV_SLUG, fav.slug);
                    cv.put(COL_FAV_NAME, fav.name);
                    cv.put(COL_FAV_ORIGIN_NAME, fav.originName);
                    cv.put(COL_FAV_POSTER_URL, fav.posterUrl);
                    cv.put(COL_FAV_YEAR, fav.year);
                    cv.put(COL_FAV_EPISODE_CURRENT, fav.episodeCurrent);
                    cv.put(COL_FAV_CREATED_AT, fav.createdAt > 0 ? fav.createdAt : System.currentTimeMillis());
                    db.insertWithOnConflict(TABLE_FAVORITES, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                }
            }

            if (merged.watchedEpisodes != null && !merged.watchedEpisodes.isEmpty()) {
                long now = System.currentTimeMillis();
                for (Map.Entry<String, List<String>> entry : merged.watchedEpisodes.entrySet()) {
                    String mSlug = entry.getKey();
                    List<String> eps = entry.getValue();
                    if (mSlug == null || mSlug.trim().isEmpty() || eps == null) continue;
                    for (String epSlug : eps) {
                        if (epSlug == null || epSlug.trim().isEmpty()) continue;
                        ContentValues cv = new ContentValues();
                        cv.put(COL_WE_MOVIE_SLUG, mSlug.trim());
                        cv.put(COL_WE_EPISODE_SLUG, epSlug.trim());
                        cv.put(COL_WE_WATCHED_AT, now);
                        db.insertWithOnConflict(TABLE_WATCHED_EPISODES, null, cv, SQLiteDatabase.CONFLICT_IGNORE);
                    }
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }
}
