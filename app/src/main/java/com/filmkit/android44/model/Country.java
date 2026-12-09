package com.filmkit.android44.model;

import com.google.gson.annotations.SerializedName;
import java.io.Serializable;

public class Country implements Serializable {
    @SerializedName("id")
    private String id;

    @SerializedName("name")
    private String name;

    @SerializedName("slug")
    private String slug;

    public Country() {}

    public String getId() { return id; }
    public String getName() { return name; }
    public String getSlug() { return slug; }

    public void setId(String id) { this.id = id; }
    public void setName(String name) { this.name = name; }
    public void setSlug(String slug) { this.slug = slug; }
}
