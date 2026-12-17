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
import java.util.List;

public class DatabaseHelper extends SQLiteOpenHelper {
    private static final String DATABASE_NAME = "filmkit.db";
    private static final int DATABASE_VERSION = 1;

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
        String createFavoritesTable = "CREATE TABLE " + TABLE_FAVORITES + " ("
                + COL_FAV_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_FAV_SLUG + " TEXT UNIQUE, "
                + COL_FAV_NAME + " TEXT, "
                + COL_FAV_ORIGIN_NAME + " TEXT, "
                + COL_FAV_POSTER_URL + " TEXT, "
                + COL_FAV_YEAR + " INTEGER, "
                + COL_FAV_EPISODE_CURRENT + " TEXT, "
                + COL_FAV_CREATED_AT + " INTEGER);";

        String createHistoryTable = "CREATE TABLE " + TABLE_HISTORY + " ("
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
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_FAVORITES);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_HISTORY);
        onCreate(db);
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

    /**
     * Atomically replaces local watch history and favorites with a merged cloud snapshot,
     * preserving original updatedAt/createdAt timestamps for future multi-device merges.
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
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }
}
