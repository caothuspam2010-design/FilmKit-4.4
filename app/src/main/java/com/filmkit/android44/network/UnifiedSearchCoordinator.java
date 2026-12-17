package com.filmkit.android44.network;

import android.os.Handler;
import android.os.Looper;

import com.filmkit.android44.model.MovieItem;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Searches all 8 active live FilmKit sources in parallel, tags each movie with its source badge,
 * ranks exact/prefix matches first, and deduplicates by slug while respecting a per-search timeout.
 */
public final class UnifiedSearchCoordinator {
    private static final long SEARCH_DEADLINE_MS = 7500L;
    private static final int TOTAL_SOURCES = 8;

    public static final class SearchBatchResult {
        public final List<MovieItem> movies;
        public final int completedSources;
        public final int totalSources;
        public final boolean finished;
        public final String summary;

        public SearchBatchResult(List<MovieItem> movies, int completedSources, int totalSources,
                                 boolean finished, String summary) {
            this.movies = movies;
            this.completedSources = completedSources;
            this.totalSources = totalSources;
            this.finished = finished;
            this.summary = summary;
        }
    }

    public interface Callback {
        void onUpdate(SearchBatchResult result);
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicInteger generationCounter = new AtomicInteger(0);

    public void cancel() {
        generationCounter.incrementAndGet();
    }

    public void searchAllSources(final String rawQuery, final Callback callback) {
        final String query = rawQuery != null ? rawQuery.trim() : "";
        final int gen = generationCounter.incrementAndGet();
        if (query.isEmpty() || callback == null) {
            return;
        }

        final Object lock = new Object();
        final Map<String, List<MovieItem>> resultsBySource = new LinkedHashMap<>();
        final AtomicInteger completed = new AtomicInteger(0);
        final boolean[] deliveredFinal = {false};

        final Runnable finalizeRunnable = new Runnable() {
            @Override
            public void run() {
                if (gen != generationCounter.get()) return;
                SearchBatchResult batch;
                synchronized (lock) {
                    if (deliveredFinal[0]) return;
                    deliveredFinal[0] = true;
                    batch = buildBatchResult(query, resultsBySource, completed.get(), TOTAL_SOURCES, true);
                }
                callback.onUpdate(batch);
            }
        };
        mainHandler.postDelayed(finalizeRunnable, SEARCH_DEADLINE_MS);

        ApiClient.getInstance().searchMovies(query, 1,
                createSourceCallback(gen, "PhimAPI", query, lock, resultsBySource, completed, deliveredFinal, finalizeRunnable, callback));
        HHTMClient.getInstance().searchMovies(query,
                createSourceCallback(gen, "HHTM", query, lock, resultsBySource, completed, deliveredFinal, finalizeRunnable, callback));
        HHTMClient.getHh3dHayInstance().searchMovies(query,
                createSourceCallback(gen, "HH3DHay", query, lock, resultsBySource, completed, deliveredFinal, finalizeRunnable, callback));
        HHTMClient.getYanHh3dYouInstance().searchMovies(query,
                createSourceCallback(gen, "YanHH3D", query, lock, resultsBySource, completed, deliveredFinal, finalizeRunnable, callback));
        TuTienClient.getInstance().searchMovies(query,
                createSourceCallback(gen, "TuTiên", query, lock, resultsBySource, completed, deliveredFinal, finalizeRunnable, callback));
        TramHH3DClient.getInstance().searchMovies(query,
                createSourceCallback(gen, "TrạmHH3D", query, lock, resultsBySource, completed, deliveredFinal, finalizeRunnable, callback));
        PhimMoiClient.getInstance().searchMovies(query, 1,
                createSourceCallback(gen, "PhimMoi", query, lock, resultsBySource, completed, deliveredFinal, finalizeRunnable, callback));
        TVHayClient.getInstance().searchMovies(query,
                createSourceCallback(gen, "TVHay", query, lock, resultsBySource, completed, deliveredFinal, finalizeRunnable, callback));
    }

    private ApiClient.ApiCallback<List<MovieItem>> createSourceCallback(
            final int gen,
            final String sourceLabel,
            final String query,
            final Object lock,
            final Map<String, List<MovieItem>> resultsBySource,
            final AtomicInteger completed,
            final boolean[] deliveredFinal,
            final Runnable finalizeRunnable,
            final Callback callback) {
        return new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                handleSourceDone(gen, sourceLabel, query, result, lock, resultsBySource,
                        completed, deliveredFinal, finalizeRunnable, callback);
            }

            @Override
            public void onError(String errorMessage) {
                handleSourceDone(gen, sourceLabel, query, Collections.<MovieItem>emptyList(), lock,
                        resultsBySource, completed, deliveredFinal, finalizeRunnable, callback);
            }
        };
    }

    private void handleSourceDone(
            final int gen,
            final String sourceLabel,
            final String query,
            final List<MovieItem> items,
            final Object lock,
            final Map<String, List<MovieItem>> resultsBySource,
            final AtomicInteger completed,
            final boolean[] deliveredFinal,
            final Runnable finalizeRunnable,
            final Callback callback) {
        if (gen != generationCounter.get()) return;
        final SearchBatchResult batch;
        final boolean doneNow;
        synchronized (lock) {
            if (deliveredFinal[0]) return;
            List<MovieItem> tagged = tagSourceItems(items, sourceLabel);
            if (!tagged.isEmpty()) {
                resultsBySource.put(sourceLabel, tagged);
            }
            int doneCount = completed.incrementAndGet();
            doneNow = doneCount >= TOTAL_SOURCES;
            if (doneNow) {
                deliveredFinal[0] = true;
            }
            batch = buildBatchResult(query, resultsBySource, doneCount, TOTAL_SOURCES, doneNow);
        }
        if (doneNow) {
            mainHandler.removeCallbacks(finalizeRunnable);
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (gen == generationCounter.get()) {
                    callback.onUpdate(batch);
                }
            }
        });
    }

    static List<MovieItem> tagSourceItems(List<MovieItem> items, String sourceLabel) {
        List<MovieItem> out = new ArrayList<>();
        if (items == null) return out;
        for (MovieItem item : items) {
            if (item == null || item.getSlug() == null || item.getSlug().trim().isEmpty()) {
                continue;
            }
            MovieItem copy = new MovieItem();
            copy.setName(item.getName());
            copy.setSlug(item.getSlug());
            copy.setOriginName(item.getOriginName());
            copy.setPosterUrl(item.getPosterUrl());
            copy.setThumbUrl(item.getThumbUrl());
            copy.setYear(item.getYear());
            copy.setEpisodeCurrent(item.getEpisodeCurrent());
            copy.setLang(item.getLang());
            copy.setType(item.getType());
            String baseQuality = (item.getQuality() != null && !item.getQuality().trim().isEmpty())
                    ? item.getQuality().trim()
                    : "HD";
            if (!baseQuality.contains(sourceLabel)) {
                copy.setQuality(sourceLabel + " • " + baseQuality);
            } else {
                copy.setQuality(baseQuality);
            }
            out.add(copy);
        }
        return out;
    }

    static SearchBatchResult buildBatchResult(String query,
                                              Map<String, List<MovieItem>> resultsBySource,
                                              int completedSources,
                                              int totalSources,
                                              boolean finished) {
        Map<String, MovieItem> dedupBySlug = new LinkedHashMap<>();
        StringBuilder sourceSummary = new StringBuilder();
        for (Map.Entry<String, List<MovieItem>> entry : resultsBySource.entrySet()) {
            List<MovieItem> srcList = entry.getValue();
            if (srcList == null || srcList.isEmpty()) continue;
            if (sourceSummary.length() > 0) sourceSummary.append(", ");
            sourceSummary.append(entry.getKey()).append(" (").append(srcList.size()).append(")");
            for (MovieItem item : srcList) {
                String key = item.getSlug().trim().toLowerCase(Locale.US);
                if (!dedupBySlug.containsKey(key)) {
                    dedupBySlug.put(key, item);
                }
            }
        }

        List<MovieItem> ranked = new ArrayList<>(dedupBySlug.values());
        final String normQuery = normalizeForMatch(query);
        Collections.sort(ranked, new Comparator<MovieItem>() {
            @Override
            public int compare(MovieItem a, MovieItem b) {
                int sa = scoreMatch(a, normQuery);
                int sb = scoreMatch(b, normQuery);
                if (sa != sb) return Integer.compare(sb, sa);
                return Integer.compare(b.getYear(), a.getYear());
            }
        });

        String summary;
        if (ranked.isEmpty()) {
            summary = finished
                    ? ("Không tìm thấy kết quả cho \"" + query + "\" trên 8 nguồn")
                    : ("Đang tìm \"" + query + "\" trên 8 nguồn (" + completedSources + "/" + totalSources + ")...");
        } else {
            summary = "Tìm thấy " + ranked.size() + " phim"
                    + (finished ? "" : (" (" + completedSources + "/" + totalSources + " nguồn)"))
                    + (sourceSummary.length() > 0 ? (" • " + sourceSummary.toString()) : "");
        }
        return new SearchBatchResult(ranked, completedSources, totalSources, finished, summary);
    }

    static int scoreMatch(MovieItem item, String normQuery) {
        if (item == null || normQuery == null || normQuery.isEmpty()) return 0;
        String name = normalizeForMatch(item.getName());
        String origin = normalizeForMatch(item.getOriginName());
        if (name.equals(normQuery) || origin.equals(normQuery)) return 100;
        if (name.startsWith(normQuery) || origin.startsWith(normQuery)) return 75;
        if (name.contains(normQuery) || origin.contains(normQuery)) return 50;
        String[] tokens = normQuery.split("\\s+");
        int hits = 0;
        for (String tok : tokens) {
            if (tok.length() >= 2 && (name.contains(tok) || origin.contains(tok))) {
                hits++;
            }
        }
        return hits * 10;
    }

    static String normalizeForMatch(String input) {
        if (input == null) return "";
        String nfd = Normalizer.normalize(input.trim().toLowerCase(Locale.US), Normalizer.Form.NFD);
        String noAccent = nfd.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace('đ', 'd');
        return noAccent.replaceAll("[^a-z0-9\\s]", " ").replaceAll("\\s+", " ").trim();
    }
}
