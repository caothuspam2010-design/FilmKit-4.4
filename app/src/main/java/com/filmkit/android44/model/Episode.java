package com.filmkit.android44.model;

import com.google.gson.annotations.SerializedName;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class Episode implements Serializable {
    @SerializedName("server_name")
    private String serverName;

    @SerializedName("server_data")
    private List<EpisodeItem> serverData;

    public Episode() {
        serverData = new ArrayList<>();
    }

    public String getServerName() {
        return serverName != null ? serverName : "Server";
    }

    public void setServerName(String serverName) {
        this.serverName = serverName;
    }

    public List<EpisodeItem> getServerData() {
        return serverData != null ? serverData : new ArrayList<EpisodeItem>();
    }

    public void setServerData(List<EpisodeItem> serverData) {
        this.serverData = serverData;
    }
}
