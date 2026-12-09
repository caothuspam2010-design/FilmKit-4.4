package com.filmkit.android44.model;

import com.google.gson.annotations.SerializedName;
import java.io.Serializable;

public class MovieItem implements Serializable {
    @SerializedName("_id")
    private String id;

    @SerializedName("name")
    private String name;

    @SerializedName("slug")
    private String slug;

    @SerializedName("origin_name")
    private String originName;

    @SerializedName("poster_url")
    private String posterUrl;

    @SerializedName("thumb_url")
    private String thumbUrl;

    @SerializedName("year")
    private int year;

    @SerializedName("episode_current")
    private String episodeCurrent;

    @SerializedName("quality")
    private String quality;

    @SerializedName("lang")
    private String lang;

    @SerializedName("type")
    private String type;

    @SerializedName("category")
    private java.util.List<Category> category;

    public MovieItem() {}

    public String getId() { return id != null ? id : slug; }
    public String getName() { return name != null ? name : ""; }
    public String getSlug() { return slug != null ? slug : ""; }
    public String getOriginName() { return originName != null ? originName : ""; }
    public int getYear() { return year; }
    public String getEpisodeCurrent() { return episodeCurrent != null ? episodeCurrent : ""; }
    public String getQuality() { return quality != null ? quality : "HD"; }
    public String getLang() { return lang != null ? lang : ""; }
    public String getType() { return type != null ? type : ""; }

    public String getPosterUrl() {
        return resolveImageUrl(posterUrl != null && !posterUrl.isEmpty() ? posterUrl : thumbUrl);
    }

    public String getThumbUrl() {
        return resolveImageUrl(thumbUrl != null && !thumbUrl.isEmpty() ? thumbUrl : posterUrl);
    }

    public static String resolveImageUrl(String url) {
        if (url == null || url.trim().isEmpty()) {
            return "";
        }
        url = url.trim();
        if (url.startsWith("//")) {
            return "https:" + url;
        }
        if (url.startsWith("http://") || url.startsWith("https://")) {
            return url;
        }
        if (url.startsWith("/")) {
            return "https://phimimg.com" + url;
        }
        return "https://phimimg.com/" + url;
    }

    public void setName(String name) { this.name = name; }
    public void setSlug(String slug) { this.slug = slug; }
    public void setOriginName(String originName) { this.originName = originName; }
    public void setPosterUrl(String posterUrl) { this.posterUrl = posterUrl; }
    public void setThumbUrl(String thumbUrl) { this.thumbUrl = thumbUrl; }
    public void setTime(String time) { }
    public void setYear(int year) { this.year = year; }
    public void setEpisodeCurrent(String episodeCurrent) { this.episodeCurrent = episodeCurrent; }
    public void setQuality(String quality) { this.quality = quality; }
    public void setLang(String lang) { this.lang = lang; }
    public void setType(String type) { this.type = type; }

    public java.util.List<Category> getCategory() {
        return category != null ? category : new java.util.ArrayList<Category>();
    }

    public void setCategory(java.util.List<Category> category) {
        this.category = category;
    }

    public boolean isAnimation() {
        if ("hoathinh".equalsIgnoreCase(type)) return true;
        if (category != null) {
            for (Category c : category) {
                if (c != null && c.getSlug() != null) {
                    String s = c.getSlug().toLowerCase();
                    if (s.contains("hoat-hinh") || s.contains("anime")) return true;
                }
            }
        }
        return false;
    }
}
