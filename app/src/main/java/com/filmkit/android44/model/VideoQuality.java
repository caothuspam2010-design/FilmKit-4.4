package com.filmkit.android44.model;

import java.io.Serializable;

public class VideoQuality implements Serializable {
    private String name;        // e.g. "4K", "2K", "1080+", "1080", "HD", "Tự động"
    private String url;         // Direct M3U8 stream URL
    private String checkUrl;    // Web player check URL to decode pU
    private boolean isResolved; // Whether direct URL is already resolved

    public VideoQuality() {
        this.isResolved = false;
    }

    public VideoQuality(String name, String url) {
        this.name = name;
        this.url = url;
        this.isResolved = true;
    }

    public VideoQuality(String name, String url, String checkUrl, boolean isResolved) {
        this.name = name;
        this.url = url;
        this.checkUrl = checkUrl;
        this.isResolved = isResolved;
    }

    public String getName() {
        return name != null ? name : "Tự động";
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getUrl() {
        return url != null ? url : "";
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getCheckUrl() {
        return checkUrl != null ? checkUrl : "";
    }

    public void setCheckUrl(String checkUrl) {
        this.checkUrl = checkUrl;
    }

    public boolean isResolved() {
        return isResolved;
    }

    public void setResolved(boolean resolved) {
        isResolved = resolved;
    }

    @Override
    public String toString() {
        return getName();
    }
}
