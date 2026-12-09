package com.filmkit.android44.model;

import java.io.Serializable;

/**
 * Represents an episode segment/range chunk (e.g. "Tập 1 - 50", "Tập 51 - 100")
 * for long-running series like Conan or One Piece.
 */
public class EpisodeRange implements Serializable {

    private final String label;
    private final int startIndex;
    private final int endIndex;

    public EpisodeRange(String label, int startIndex, int endIndex) {
        this.label = label;
        this.startIndex = startIndex;
        this.endIndex = endIndex;
    }

    public String getLabel() {
        return label;
    }

    public int getStartIndex() {
        return startIndex;
    }

    public int getEndIndex() {
        return endIndex;
    }
}

