package com.filmkit.android44.model;

import com.google.gson.annotations.SerializedName;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class MovieDetail implements Serializable {
    @SerializedName("_id")
    private String id;

    @SerializedName("name")
    private String name;

    @SerializedName("slug")
    private String slug;

    @SerializedName("origin_name")
    private String originName;

    @SerializedName("content")
    private String content;

    @SerializedName("poster_url")
    private String posterUrl;

    @SerializedName("thumb_url")
    private String thumbUrl;

    @SerializedName("time")
    private String time;

    @SerializedName("episode_current")
    private String episodeCurrent;

    @SerializedName("episode_total")
    private String episodeTotal;

    @SerializedName("quality")
    private String quality;

    @SerializedName("lang")
    private String lang;

    @SerializedName("year")
    private int year;

    @SerializedName("trailer_url")
    private String trailerUrl;

    @SerializedName("actor")
    private List<String> actor;

    @SerializedName("director")
    private List<String> director;

    @SerializedName("category")
    private List<Category> category;

    @SerializedName("country")
    private List<Country> country;

    public MovieDetail() {}

    public String getId() { return id != null ? id : slug; }
    public String getName() { return name != null ? name : ""; }
    public String getSlug() { return slug != null ? slug : ""; }
    public String getOriginName() { return originName != null ? originName : ""; }
    public String getContent() {
        if (content == null) return "";
        return content.replaceAll("<[^>]*>", "").trim();
    }
    public String getTime() { return time != null ? time : ""; }
    public String getEpisodeCurrent() { return episodeCurrent != null ? episodeCurrent : ""; }
    public String getEpisodeTotal() { return episodeTotal != null ? episodeTotal : ""; }
    public String getQuality() { return quality != null ? quality : "HD"; }
    public String getLang() { return lang != null ? lang : ""; }
    public int getYear() { return year; }
    public String getTrailerUrl() { return trailerUrl != null ? trailerUrl : ""; }

    public String getPosterUrl() {
        return MovieItem.resolveImageUrl(posterUrl != null && !posterUrl.isEmpty() ? posterUrl : thumbUrl);
    }

    public String getThumbUrl() {
        return MovieItem.resolveImageUrl(thumbUrl != null && !thumbUrl.isEmpty() ? thumbUrl : posterUrl);
    }

    public List<String> getActor() { return actor != null ? actor : new ArrayList<String>(); }
    public List<String> getDirector() { return director != null ? director : new ArrayList<String>(); }
    public List<Category> getCategory() { return category != null ? category : new ArrayList<Category>(); }
    public List<Country> getCountry() { return country != null ? country : new ArrayList<Country>(); }

    public void setName(String name) { this.name = name; }
    public void setSlug(String slug) { this.slug = slug; }
    public void setOriginName(String originName) { this.originName = originName; }
    public void setContent(String content) { this.content = content; }
    public void setPosterUrl(String posterUrl) { this.posterUrl = posterUrl; }
    public void setThumbUrl(String thumbUrl) { this.thumbUrl = thumbUrl; }
    public void setTime(String time) { this.time = time; }
    public void setEpisodeTotal(String episodeTotal) { this.episodeTotal = episodeTotal; }
    public void setActor(List<String> actor) { this.actor = actor; }
    public void setDirector(List<String> director) { this.director = director; }
    public void setYear(int year) { this.year = year; }
    public void setEpisodeCurrent(String episodeCurrent) { this.episodeCurrent = episodeCurrent; }
    public void setQuality(String quality) { this.quality = quality; }
    public void setLang(String lang) { this.lang = lang; }
    public void setCategory(List<Category> category) { this.category = category; }
    public void setCountry(List<Country> country) { this.country = country; }

    public MovieItem toMovieItem() {
        MovieItem item = new MovieItem();
        item.setName(this.name);
        item.setSlug(this.slug);
        item.setOriginName(this.originName);
        item.setPosterUrl(this.getPosterUrl());
        item.setYear(this.year);
        item.setEpisodeCurrent(this.episodeCurrent);
        return item;
    }
}
