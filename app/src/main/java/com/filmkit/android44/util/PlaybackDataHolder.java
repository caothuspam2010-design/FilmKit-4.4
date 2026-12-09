package com.filmkit.android44.util;

import com.filmkit.android44.model.Episode;
import com.filmkit.android44.model.EpisodeItem;

import java.util.ArrayList;
import java.util.List;

/**
 * Singleton in-memory cache to transfer episode lists and servers between
 * MovieDetailActivity and PlayerActivity without passing thousands of objects
 * through Android Intent Extras (which triggers TransactionTooLargeException
 * and crashes movies with 1000+ episodes like Conan, One Piece).
 */
public class PlaybackDataHolder {

    private static PlaybackDataHolder instance;

    private List<EpisodeItem> episodeList = new ArrayList<>();
    private List<Episode> serverList = new ArrayList<>();

    public static synchronized PlaybackDataHolder getInstance() {
        if (instance == null) {
            instance = new PlaybackDataHolder();
        }
        return instance;
    }

    public synchronized void setEpisodeData(List<EpisodeItem> episodes, List<Episode> servers) {
        this.episodeList = (episodes != null) ? new ArrayList<>(episodes) : new ArrayList<EpisodeItem>();
        this.serverList = (servers != null) ? new ArrayList<>(servers) : new ArrayList<Episode>();
    }

    public synchronized List<EpisodeItem> getEpisodeList() {
        return (episodeList != null) ? episodeList : new ArrayList<EpisodeItem>();
    }

    public synchronized List<Episode> getServerList() {
        return (serverList != null) ? serverList : new ArrayList<Episode>();
    }

    public synchronized void clear() {
        if (episodeList != null) episodeList.clear();
        if (serverList != null) serverList.clear();
    }
}

