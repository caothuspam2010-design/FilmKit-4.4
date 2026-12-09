package com.filmkit.android44.model;

import com.google.gson.annotations.SerializedName;
import java.io.Serializable;

public class EpisodeItem implements Serializable {
    @SerializedName("name")
    private String name;

    @SerializedName("slug")
    private String slug;

    @SerializedName("filename")
    private String filename;

    @SerializedName("link_embed")
    private String linkEmbed;

    @SerializedName("link_m3u8")
    private String linkM3u8;

    public EpisodeItem() {}

    public String getName() { return name != null ? name : ""; }
    public String getSlug() { return slug != null ? slug : ""; }
    public String getFilename() { return filename != null ? filename : ""; }
    public String getLinkEmbed() { return linkEmbed != null ? linkEmbed : ""; }
    public String getLinkM3u8() { return linkM3u8 != null ? linkM3u8 : ""; }

    public void setName(String name) { this.name = name; }
    public void setSlug(String slug) { this.slug = slug; }
    public void setFilename(String filename) { this.filename = filename; }
    public void setLinkM3u8(String linkM3u8) { this.linkM3u8 = linkM3u8; }
    public void setLinkEmbed(String linkEmbed) { this.linkEmbed = linkEmbed; }
}
