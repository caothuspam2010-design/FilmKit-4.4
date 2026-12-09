package com.filmkit.android44.model;

import com.google.gson.annotations.SerializedName;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class MovieDetailResponse implements Serializable {
    @SerializedName("status")
    private Object status;

    @SerializedName("msg")
    private String msg;

    @SerializedName("movie")
    private MovieDetail movie;

    @SerializedName("episodes")
    private List<Episode> episodes;

    public MovieDetailResponse() {
        episodes = new ArrayList<>();
    }

    public MovieDetail getMovie() { return movie; }
    public void setMovie(MovieDetail movie) { this.movie = movie; }
    public List<Episode> getEpisodes() { return episodes != null ? episodes : new ArrayList<Episode>(); }
    public void setEpisodes(List<Episode> episodes) { this.episodes = episodes; }
}
