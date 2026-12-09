package com.filmkit.android44.model;

import java.io.Serializable;

public class WatchHistoryItem implements Serializable {
    private long id;
    private String slug;
    private String movieName;
    private String posterUrl;
    private String episodeName;
    private String episodeSlug;
    private String m3u8Url;
    private long positionMs;
    private long durationMs;
    private long updatedAt;

    public WatchHistoryItem() {}

    public WatchHistoryItem(String slug, String movieName, String posterUrl,
                            String episodeName, String episodeSlug, String m3u8Url,
                            long positionMs, long durationMs) {
        this.slug = slug;
        this.movieName = movieName;
        this.posterUrl = posterUrl;
        this.episodeName = episodeName;
        this.episodeSlug = episodeSlug;
        this.m3u8Url = m3u8Url;
        this.positionMs = positionMs;
        this.durationMs = durationMs;
        this.updatedAt = System.currentTimeMillis();
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }

    public String getMovieName() { return movieName; }
    public void setMovieName(String movieName) { this.movieName = movieName; }

    public String getPosterUrl() { return posterUrl; }
    public void setPosterUrl(String posterUrl) { this.posterUrl = posterUrl; }

    public String getEpisodeName() { return episodeName; }
    public void setEpisodeName(String episodeName) { this.episodeName = episodeName; }

    public String getEpisodeSlug() { return episodeSlug; }
    public void setEpisodeSlug(String episodeSlug) { this.episodeSlug = episodeSlug; }

    public String getM3u8Url() { return m3u8Url; }
    public void setM3u8Url(String m3u8Url) { this.m3u8Url = m3u8Url; }

    public long getPositionMs() { return positionMs; }
    public void setPositionMs(long positionMs) { this.positionMs = positionMs; }

    public long getDurationMs() { return durationMs; }
    public void setDurationMs(long durationMs) { this.durationMs = durationMs; }

    public long getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(long updatedAt) { this.updatedAt = updatedAt; }

    public int getProgressPercent() {
        if (durationMs <= 0) return 0;
        return (int) Math.min(100, Math.max(0, (positionMs * 100) / durationMs));
    }

    public String getProgressFormatted() {
        int percent = getProgressPercent();
        if (percent > 0) {
            return "Đã xem " + percent + "%";
        }
        if (positionMs > 0) {
            long sec = positionMs / 1000;
            long min = sec / 60;
            if (min > 0) {
                return "Đã xem " + min + " phút";
            }
            return "Đã xem " + sec + "s";
        }
        return "Đang xem dở";
    }

    public String getResumeDisplayText() {
        String ep = (episodeName != null && !episodeName.trim().isEmpty()) ? episodeName.trim() : "Đang xem dở";
        int percent = getProgressPercent();
        if (percent > 0) {
            return ep + " • " + percent + "%";
        }
        return ep;
    }
}
