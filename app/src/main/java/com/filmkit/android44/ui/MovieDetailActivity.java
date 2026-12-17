package com.filmkit.android44.ui;

import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.filmkit.android44.R;
import com.filmkit.android44.adapter.EpisodeAdapter;
import com.filmkit.android44.adapter.ServerTabAdapter;
import com.filmkit.android44.db.DatabaseHelper;
import com.filmkit.android44.model.Category;
import com.filmkit.android44.model.Episode;
import com.filmkit.android44.model.EpisodeItem;
import com.filmkit.android44.model.MovieDetail;
import com.filmkit.android44.model.MovieDetailResponse;
import com.filmkit.android44.model.MovieItem;
import com.filmkit.android44.adapter.EpisodeRangeAdapter;
import com.filmkit.android44.model.EpisodeRange;
import com.filmkit.android44.model.VideoQuality;
import com.filmkit.android44.model.WatchHistoryItem;
import com.filmkit.android44.network.ApiClient;
import com.filmkit.android44.network.HHTMClient;
import com.filmkit.android44.network.HHKungFuClient;
import com.filmkit.android44.network.NguonCClient;
import com.filmkit.android44.network.PhimChillClient;
import com.filmkit.android44.network.PhimMoiClient;
import com.filmkit.android44.network.SourceUtils;
import com.filmkit.android44.network.TVHayClient;
import com.filmkit.android44.network.TramHH3DClient;
import com.filmkit.android44.network.TuTienClient;
import com.filmkit.android44.network.YanHH3DClient;
import com.filmkit.android44.sync.CloudSyncManager;
import com.filmkit.android44.util.AppErrorLogger;
import com.filmkit.android44.util.PlaybackDataHolder;

import java.util.ArrayList;
import java.util.List;

public class MovieDetailActivity extends AppCompatActivity {

    public static final String EXTRA_SLUG = "extra_slug";

    private String slug;
    private MovieDetail movieDetail;
    private List<Episode> episodeServers;
    private EpisodeAdapter episodeAdapter;
    private ServerTabAdapter serverTabAdapter;
    private int currentServerIndex = 0;
    private DatabaseHelper dbHelper;

    private ImageView ivBackdrop, ivPoster, btnBack, btnFavorite;
    private TextView tvMovieTitle, tvOriginTitle, tvQuality, tvLang, tvYear, tvTime, tvEpisodeStatus;
    private TextView tvSynopsis, tvGenres, tvCast, tvDirector, tvServerName;
    private Button btnWatchNow, btnQuickJumpEpisode;
    private View layoutServerTabs;
    private RecyclerView rvServerTabs, rvEpisodes;
    private View layoutEpisodeRanges;
    private TextView tvEpisodeRangeTitle;
    private RecyclerView rvEpisodeRanges;
    private EpisodeRangeAdapter episodeRangeAdapter;
    private List<EpisodeItem> currentServerEpisodes = new ArrayList<>();
    private static final int CHUNK_SIZE = 50;
    private ProgressBar pbLoading;

    private boolean isFavorite = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_movie_detail);

            slug = getIntent().getStringExtra(EXTRA_SLUG);
            if (slug == null || slug.isEmpty()) {
                Toast.makeText(this, "Không tìm thấy thông tin phim", Toast.LENGTH_SHORT).show();
                finish();
                return;
            }

            dbHelper = DatabaseHelper.getInstance(this);

            initViews();
            setupListeners();
            loadMovieDetail();
        } catch (Throwable t) {
            t.printStackTrace();
            Toast.makeText(this, "Lỗi mở chi tiết phim: " + t.getMessage(), Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            updateFavoriteButton();
            updateResumeButtonStatus();
            if (episodeServers != null && !episodeServers.isEmpty()) {
                selectServer(currentServerIndex);
            }
        } catch (Throwable ignored) {}
    }

    private void initViews() {
        ivBackdrop = findViewById(R.id.ivBackdrop);
        ivPoster = findViewById(R.id.ivPoster);
        btnBack = findViewById(R.id.btnBack);
        btnFavorite = findViewById(R.id.btnFavorite);

        tvMovieTitle = findViewById(R.id.tvMovieTitle);
        tvOriginTitle = findViewById(R.id.tvOriginTitle);
        tvQuality = findViewById(R.id.tvQuality);
        tvLang = findViewById(R.id.tvLang);
        tvYear = findViewById(R.id.tvYear);
        tvTime = findViewById(R.id.tvTime);
        tvEpisodeStatus = findViewById(R.id.tvEpisodeStatus);

        tvSynopsis = findViewById(R.id.tvSynopsis);
        tvGenres = findViewById(R.id.tvGenres);
        tvCast = findViewById(R.id.tvCast);
        tvDirector = findViewById(R.id.tvDirector);
        tvServerName = findViewById(R.id.tvServerName);

        btnWatchNow = findViewById(R.id.btnWatchNow);
        btnQuickJumpEpisode = findViewById(R.id.btnQuickJumpEpisode);
        if (btnWatchNow != null) {
            try {
                android.graphics.drawable.Drawable playIcon = AppCompatResources.getDrawable(this, R.drawable.ic_play);
                if (playIcon != null) {
                    btnWatchNow.setCompoundDrawablesWithIntrinsicBounds(playIcon, null, null, null);
                    btnWatchNow.setCompoundDrawablePadding(16);
                }
            } catch (Throwable ignored) {}
        }

        layoutServerTabs = findViewById(R.id.layoutServerTabs);
        rvServerTabs = findViewById(R.id.rvServerTabs);
        layoutEpisodeRanges = findViewById(R.id.layoutEpisodeRanges);
        tvEpisodeRangeTitle = findViewById(R.id.tvEpisodeRangeTitle);
        rvEpisodeRanges = findViewById(R.id.rvEpisodeRanges);
        rvEpisodes = findViewById(R.id.rvEpisodes);
        pbLoading = findViewById(R.id.pbLoading);

        // Server selection tabs
        if (rvServerTabs != null) {
            rvServerTabs.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
            serverTabAdapter = new ServerTabAdapter(this, new ArrayList<Episode>(), new ServerTabAdapter.OnServerClickListener() {
                @Override
                public void onServerClick(Episode server, int position) {
                    selectServer(position);
                }
            });
            rvServerTabs.setAdapter(serverTabAdapter);
        }

        // Episode Range Segments (e.g. Tập 1 - 50, Tập 51 - 100...) for 1000+ episode series
        if (rvEpisodeRanges != null) {
            rvEpisodeRanges.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
            episodeRangeAdapter = new EpisodeRangeAdapter(this, new ArrayList<EpisodeRange>(), new EpisodeRangeAdapter.OnRangeClickListener() {
                @Override
                public void onRangeClick(EpisodeRange range, int position) {
                    displayChunkEpisodes(range);
                }
            });
            rvEpisodeRanges.setAdapter(episodeRangeAdapter);
        }

        // Adaptive Episode Grid (4 cols portrait phone, 7 cols TV / landscape)
        if (rvEpisodes != null) {
            int epCols = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE ? 7 : 4;
            rvEpisodes.setLayoutManager(new GridLayoutManager(this, epCols));
            rvEpisodes.setNestedScrollingEnabled(false);
            episodeAdapter = new EpisodeAdapter(this, new EpisodeAdapter.OnEpisodeClickListener() {
                @Override
                public void onEpisodeClick(EpisodeItem episode, int index) {
                    playEpisode(episode, 0);
                }
            });
            rvEpisodes.setAdapter(episodeAdapter);
        }
    }

    private void displayChunkEpisodes(EpisodeRange range) {
        if (range == null || currentServerEpisodes == null || currentServerEpisodes.isEmpty()) return;
        try {
            int start = Math.max(0, range.getStartIndex());
            int end = Math.min(currentServerEpisodes.size(), range.getEndIndex() + 1);
            if (start < end) {
                List<EpisodeItem> sub = currentServerEpisodes.subList(start, end);
                if (episodeAdapter != null) {
                    episodeAdapter.setEpisodes(new ArrayList<>(sub));
                }
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private void setupListeners() {
        if (btnBack != null) {
            btnBack.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
        }

        if (btnFavorite != null) {
            btnFavorite.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    toggleFavorite();
                }
            });
        }

        if (btnWatchNow != null) {
            btnWatchNow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startWatching();
                }
            });
        }

        if (btnQuickJumpEpisode != null) {
            btnQuickJumpEpisode.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showQuickJumpEpisodeDialog();
                }
            });
        }
    }

    private void updateFavoriteButton() {
        if (btnFavorite == null || dbHelper == null || slug == null) return;
        try {
            isFavorite = dbHelper.isFavorite(slug);
            if (isFavorite) {
                btnFavorite.setImageDrawable(AppCompatResources.getDrawable(this, R.drawable.ic_favorite));
            } else {
                btnFavorite.setImageDrawable(AppCompatResources.getDrawable(this, R.drawable.ic_favorite_border));
            }
        } catch (Throwable ignored) {}
    }

    private void toggleFavorite() {
        if (movieDetail == null || dbHelper == null || slug == null) return;
        try {
            isFavorite = !isFavorite;
            if (isFavorite) {
                MovieItem item = movieDetail.toMovieItem();
                dbHelper.addFavorite(item);
                CloudSyncManager.getInstance(this).notifyFavoriteAddedLocally(slug);
                Toast.makeText(this, "Đã thêm vào Phim Yêu Thích", Toast.LENGTH_SHORT).show();
            } else {
                dbHelper.removeFavorite(slug);
                CloudSyncManager.getInstance(this).notifyFavoriteRemovedLocally(slug);
                Toast.makeText(this, "Đã bỏ khỏi Phim Yêu Thích", Toast.LENGTH_SHORT).show();
            }
            updateFavoriteButton();
        } catch (Throwable ignored) {}
    }

    private void updateResumeButtonStatus() {
        if (btnWatchNow == null || dbHelper == null || slug == null) return;
        try {
            WatchHistoryItem history = dbHelper.getHistoryBySlug(slug);
            if (history != null && history.getPositionMs() > 5000) {
                String epName = history.getEpisodeName() != null ? history.getEpisodeName() : "";
                btnWatchNow.setText("Tiếp tục xem (" + epName + ")");
            } else {
                btnWatchNow.setText(R.string.watch_now);
            }
        } catch (Throwable ignored) {}
    }

    private boolean isActivitySafe() {
        return !isFinishing() && !isDestroyed();
    }

    private ApiClient.ApiCallback<MovieDetailResponse> createDetailCallback(final String sourceName) {
        return new ApiClient.ApiCallback<MovieDetailResponse>() {
            @Override
            public void onSuccess(MovieDetailResponse result) {
                if (!isActivitySafe()) return;
                pbLoading.setVisibility(View.GONE);
                if (result == null || result.getMovie() == null) {
                    AppErrorLogger.logError(MovieDetailActivity.this,
                            AppErrorLogger.CATEGORY_SOURCE,
                            "Detail Load Empty (" + sourceName + ")",
                            "Không tải được dữ liệu phim từ " + sourceName,
                            "Source: " + sourceName);
                    Toast.makeText(MovieDetailActivity.this, "Không tải được dữ liệu phim từ " + sourceName, Toast.LENGTH_LONG).show();
                    return;
                }
                movieDetail = result.getMovie();
                episodeServers = result.getEpisodes();

                displayMovieInfo();
                displayEpisodes();
                updateFavoriteButton();
                updateResumeButtonStatus();
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe()) return;
                pbLoading.setVisibility(View.GONE);
                AppErrorLogger.logError(MovieDetailActivity.this,
                        AppErrorLogger.CATEGORY_SOURCE,
                        "Detail API Error (" + sourceName + ")",
                        errorMessage != null ? errorMessage : "Lỗi tải thông tin phim",
                        "Source: " + sourceName + "\nError: " + errorMessage);
                Toast.makeText(MovieDetailActivity.this, "Lỗi tải thông tin từ " + sourceName + ": " + errorMessage, Toast.LENGTH_LONG).show();
            }
        };
    }

    private void loadMovieDetail() {
        pbLoading.setVisibility(View.VISIBLE);

        if (HHTMClient.isManagedSlug(slug)) {
            String name = slug.startsWith(HHTMClient.PREFIX_HH3DHAY) ? "HH3DHay"
                    : (slug.startsWith(HHTMClient.PREFIX_YANHH3D_YOU) ? "YanHH3D.you" : "HHTM");
            HHTMClient.forSlugOrUrl(slug).getMovieDetail(slug, createDetailCallback(name));
        } else if (slug != null && slug.startsWith(YanHH3DClient.PREFIX_SLUG)) {
            // Chuyển tiếp mượt các mục yêu thích/lịch sử cũ từ YanHH3D.ee sang YanHH3D.you (HLS trực tiếp)
            String rawYanSlug = slug.substring(YanHH3DClient.PREFIX_SLUG.length());
            String extractedSlug = YanHH3DClient.extractSlugFromUrl(rawYanSlug);
            if (!extractedSlug.isEmpty()) {
                final ApiClient.ApiCallback<MovieDetailResponse> primaryCb = createDetailCallback("YanHH3D.you");
                HHTMClient.getYanHh3dYouInstance().getMovieDetail(
                        HHTMClient.PREFIX_YANHH3D_YOU + extractedSlug,
                        new ApiClient.ApiCallback<MovieDetailResponse>() {
                            @Override
                            public void onSuccess(MovieDetailResponse result) {
                                if (result != null && result.getMovie() != null) {
                                    result.getMovie().setSlug(slug);
                                }
                                primaryCb.onSuccess(result);
                            }

                            @Override
                            public void onError(String errorMessage) {
                                if (!isActivitySafe()) return;
                                YanHH3DClient.getInstance().getMovieDetail(slug, createDetailCallback("YanHH3D"));
                            }
                        });
            } else {
                YanHH3DClient.getInstance().getMovieDetail(slug, createDetailCallback("YanHH3D"));
            }
        } else if (slug != null && slug.startsWith(NguonCClient.PREFIX_SLUG)) {
            NguonCClient.getInstance().getMovieDetail(slug, createDetailCallback("Nguồn C"));
        } else if (slug != null && slug.startsWith(PhimMoiClient.PREFIX_SLUG)) {
            PhimMoiClient.getInstance().getMovieDetail(slug, createDetailCallback("PhimMoi"));
        } else if (slug != null && slug.startsWith(PhimChillClient.PREFIX_SLUG)) {
            PhimChillClient.getInstance().getMovieDetail(slug, createDetailCallback("PhimChill"));
        } else if (slug != null && slug.startsWith(TVHayClient.PREFIX_SLUG)) {
            TVHayClient.getInstance().getMovieDetail(slug, createDetailCallback("TVHay"));
        } else if (HHKungFuClient.isManagedSlug(slug)) {
            String name = slug.startsWith(HHKungFuClient.HOATHINH3D_PREFIX_SLUG) ? "Hoạt Hình 3D" : "HHKungFu";
            HHKungFuClient.forSlug(slug).getMovieDetail(slug, createDetailCallback(name));
        } else if (slug != null && slug.startsWith(TuTienClient.PREFIX_SLUG)) {
            TuTienClient.getInstance().getMovieDetail(slug, createDetailCallback("Tu Tiên TV"));
        } else if (slug != null && slug.startsWith(TramHH3DClient.PREFIX_SLUG)) {
            TramHH3DClient.getInstance().getMovieDetail(slug, createDetailCallback("Trạm HH3D"));
        } else {
            ApiClient.getInstance().getMovieDetail(slug, createDetailCallback("PhimAPI"));
        }
    }

    private void displayMovieInfo() {
        if (movieDetail == null) return;

        try {
            if (tvMovieTitle != null) {
                tvMovieTitle.setText(movieDetail.getName() != null ? movieDetail.getName() : "");
            }
            if (tvOriginTitle != null) {
                tvOriginTitle.setText(movieDetail.getOriginName() != null ? movieDetail.getOriginName() : "");
            }

            if (tvQuality != null) {
                tvQuality.setText(movieDetail.getQuality() != null ? movieDetail.getQuality() : "HD");
            }
            if (tvLang != null) {
                tvLang.setText(movieDetail.getLang() != null ? movieDetail.getLang() : "Vietsub");
            }
            if (tvYear != null) {
                tvYear.setText(String.valueOf(movieDetail.getYear()));
            }

            if (tvTime != null) {
                String time = movieDetail.getTime();
                if (time != null && !time.trim().isEmpty()) {
                    tvTime.setText(time);
                    tvTime.setVisibility(View.VISIBLE);
                } else {
                    tvTime.setVisibility(View.GONE);
                }
            }

            if (tvEpisodeStatus != null) {
                String epStatus = movieDetail.getEpisodeCurrent();
                if (epStatus != null && !epStatus.trim().isEmpty()) {
                    tvEpisodeStatus.setText("Trạng thái: " + epStatus);
                    tvEpisodeStatus.setVisibility(View.VISIBLE);
                } else {
                    tvEpisodeStatus.setVisibility(View.GONE);
                }
            }

            if (tvSynopsis != null) {
                String content = movieDetail.getContent();
                tvSynopsis.setText(content != null && !content.trim().isEmpty()
                        ? content : "Chưa có tóm tắt nội dung cho phim này.");
            }

            // Genres
            if (tvGenres != null) {
                List<String> genreNames = new ArrayList<>();
                if (movieDetail.getCategory() != null) {
                    for (Category cat : movieDetail.getCategory()) {
                        if (cat != null && cat.getName() != null) {
                            genreNames.add(cat.getName());
                        }
                    }
                }
                tvGenres.setText("Thể loại: " + (genreNames.isEmpty() ? "Đang cập nhật" : TextUtils.join(", ", genreNames)));
            }

            // Cast
            if (tvCast != null) {
                List<String> actors = movieDetail.getActor();
                tvCast.setText("Diễn viên: " + (actors != null && !actors.isEmpty() ? TextUtils.join(", ", actors) : "Đang cập nhật"));
            }

            // Director
            if (tvDirector != null) {
                List<String> directors = movieDetail.getDirector();
                tvDirector.setText("Đạo diễn: " + (directors != null && !directors.isEmpty() ? TextUtils.join(", ", directors) : "Đang cập nhật"));
            }

            // Images
            try {
                if (ivPoster != null && movieDetail.getPosterUrl() != null && !movieDetail.getPosterUrl().isEmpty()) {
                    Glide.with(getApplicationContext())
                            .load(movieDetail.getPosterUrl())
                            .placeholder(R.drawable.bg_card_corner)
                            .centerCrop()
                            .into(ivPoster);
                }

                if (ivBackdrop != null && movieDetail.getThumbUrl() != null && !movieDetail.getThumbUrl().isEmpty()) {
                    Glide.with(getApplicationContext())
                            .load(movieDetail.getThumbUrl())
                            .placeholder(R.drawable.bg_card_corner)
                            .centerCrop()
                            .into(ivBackdrop);
                }
            } catch (Throwable ignored) {}
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private void displayEpisodes() {
        try {
            if (episodeServers == null || episodeServers.isEmpty()) {
                if (tvServerName != null) tvServerName.setText("Chưa có nguồn phát");
                if (layoutServerTabs != null) layoutServerTabs.setVisibility(View.GONE);
                return;
            }

            // Tự động chọn server Thuyết Minh / Lồng Tiếng hoạt động ổn định nhất
            currentServerIndex = SourceUtils.selectPreferredServerIndex(episodeServers);

            if (episodeServers.size() > 1 && layoutServerTabs != null) {
                layoutServerTabs.setVisibility(View.VISIBLE);
                if (serverTabAdapter != null) {
                    serverTabAdapter.setServers(episodeServers);
                    serverTabAdapter.setSelectedPosition(currentServerIndex);
                }
            } else if (layoutServerTabs != null) {
                layoutServerTabs.setVisibility(View.GONE);
            }

            selectServer(currentServerIndex);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private void selectServer(int serverIndex) {
        if (episodeServers == null || serverIndex < 0 || serverIndex >= episodeServers.size()) return;
        try {
            currentServerIndex = serverIndex;
            if (serverTabAdapter != null) {
                serverTabAdapter.setSelectedPosition(serverIndex);
            }

            Episode selectedServer = episodeServers.get(serverIndex);
            if (selectedServer != null) {
                if (tvServerName != null) {
                    tvServerName.setText(selectedServer.getServerName() != null ? selectedServer.getServerName() : "Nguồn phát");
                }

                currentServerEpisodes = selectedServer.getServerData();
                if (currentServerEpisodes == null) currentServerEpisodes = new ArrayList<>();
                if (btnQuickJumpEpisode != null) {
                    btnQuickJumpEpisode.setVisibility(currentServerEpisodes.size() > 10 ? View.VISIBLE : View.GONE);
                }
                if (episodeAdapter != null && dbHelper != null && slug != null) {
                    episodeAdapter.setWatchedEpisodeSlugs(dbHelper.getWatchedEpisodeSlugs(slug));
                }

                // Check if series has many episodes (> CHUNK_SIZE = 50)
                if (currentServerEpisodes.size() > CHUNK_SIZE) {
                    if (layoutEpisodeRanges != null) layoutEpisodeRanges.setVisibility(View.VISIBLE);

                    List<EpisodeRange> ranges = new ArrayList<>();
                    int total = currentServerEpisodes.size();
                    for (int start = 0; start < total; start += CHUNK_SIZE) {
                        int end = Math.min(start + CHUNK_SIZE - 1, total - 1);
                        String label = "Tập " + (start + 1) + " - " + (end + 1);
                        ranges.add(new EpisodeRange(label, start, end));
                    }

                    // Check if there was previously watched episode to auto-select range
                    int initialRangeIndex = 0;
                    WatchHistoryItem history = (dbHelper != null && slug != null) ? dbHelper.getHistoryBySlug(slug) : null;
                    if (history != null && history.getEpisodeSlug() != null) {
                        for (int i = 0; i < currentServerEpisodes.size(); i++) {
                            if (history.getEpisodeSlug().equalsIgnoreCase(currentServerEpisodes.get(i).getSlug())) {
                                initialRangeIndex = i / CHUNK_SIZE;
                                break;
                            }
                        }
                    }

                    if (initialRangeIndex >= ranges.size()) initialRangeIndex = 0;
                    if (episodeRangeAdapter != null) {
                        episodeRangeAdapter.setRanges(ranges);
                        episodeRangeAdapter.setSelectedPosition(initialRangeIndex);
                    }

                    displayChunkEpisodes(ranges.get(initialRangeIndex));

                    if (history != null && history.getEpisodeSlug() != null && episodeAdapter != null) {
                        episodeAdapter.setSelectedEpisodeSlug(history.getEpisodeSlug());
                    }
                } else {
                    if (layoutEpisodeRanges != null) layoutEpisodeRanges.setVisibility(View.GONE);
                    if (episodeAdapter != null) {
                        episodeAdapter.setEpisodes(new ArrayList<>(currentServerEpisodes));
                    }
                    if (dbHelper != null && slug != null) {
                        WatchHistoryItem history = dbHelper.getHistoryBySlug(slug);
                        if (history != null && history.getEpisodeSlug() != null && episodeAdapter != null) {
                            episodeAdapter.setSelectedEpisodeSlug(history.getEpisodeSlug());
                        }
                    }
                }
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private void showQuickJumpEpisodeDialog() {
        if (!isActivitySafe() || currentServerEpisodes == null || currentServerEpisodes.isEmpty()) {
            return;
        }
        final EditText etNum = new EditText(this);
        etNum.setInputType(InputType.TYPE_CLASS_NUMBER);
        etNum.setSingleLine(true);
        etNum.setHint("Nhập số tập (1 - " + currentServerEpisodes.size() + ")");
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        etNum.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(this)
                .setTitle("🔢 Nhảy nhanh tới tập")
                .setView(etNum)
                .setPositiveButton("Phát ngay", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String raw = etNum.getText().toString().trim();
                        if (raw.isEmpty()) return;
                        try {
                            int targetNum = Integer.parseInt(raw);
                            EpisodeItem match = null;
                            for (EpisodeItem ep : currentServerEpisodes) {
                                int epNum = SourceUtils.extractEpisodeNumber(ep.getName(), ep.getSlug());
                                if (epNum == targetNum) {
                                    match = ep;
                                    break;
                                }
                            }
                            if (match == null && targetNum >= 1 && targetNum <= currentServerEpisodes.size()) {
                                match = currentServerEpisodes.get(targetNum - 1);
                            }
                            if (match != null) {
                                playEpisode(match, 0);
                            } else {
                                Toast.makeText(MovieDetailActivity.this,
                                        "Không tìm thấy tập " + targetNum, Toast.LENGTH_SHORT).show();
                            }
                        } catch (NumberFormatException e) {
                            Toast.makeText(MovieDetailActivity.this, "Số tập không hợp lệ", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void startWatching() {
        if (episodeServers == null || episodeServers.isEmpty() || currentServerIndex >= episodeServers.size()) {
            Toast.makeText(this, "Chưa có tập phim nào để phát", Toast.LENGTH_SHORT).show();
            return;
        }

        WatchHistoryItem history = dbHelper.getHistoryBySlug(slug);
        EpisodeItem targetEpisode = null;
        long startPos = 0;

        if (history != null && (history.getEpisodeSlug() != null || history.getEpisodeName() != null)) {
            // 1. Tìm đúng tập trong server đang chọn
            List<EpisodeItem> list = episodeServers.get(currentServerIndex).getServerData();
            targetEpisode = SourceUtils.findMatchingEpisode(list, history.getEpisodeName(), history.getEpisodeSlug());
            if (targetEpisode != null) {
                startPos = history.getPositionMs();
            } else {
                // 2. Nếu đồng bộ từ thiết bị khác đang xem server khác (VD: Vietsub/Thuyết Minh), tự chuyển server khớp tập
                for (int i = 0; i < episodeServers.size(); i++) {
                    if (i == currentServerIndex || episodeServers.get(i) == null) continue;
                    EpisodeItem match = SourceUtils.findMatchingEpisode(
                            episodeServers.get(i).getServerData(),
                            history.getEpisodeName(),
                            history.getEpisodeSlug());
                    if (match != null) {
                        currentServerIndex = i;
                        targetEpisode = match;
                        startPos = history.getPositionMs();
                        break;
                    }
                }
            }
        }

        if (targetEpisode == null) {
            targetEpisode = episodeAdapter.getSelectedEpisode();
            if (targetEpisode == null && !episodeServers.get(currentServerIndex).getServerData().isEmpty()) {
                targetEpisode = episodeServers.get(currentServerIndex).getServerData().get(0);
            }
        }

        if (targetEpisode != null) {
            playEpisode(targetEpisode, startPos);
        } else {
            Toast.makeText(this, "Không tìm thấy đường dẫn video", Toast.LENGTH_SHORT).show();
        }
    }

    private void handleSourceStreamFailure(EpisodeItem episode, long startPosition, String errorMsg) {
        if (!isActivitySafe()) return;
        String fallbackEmbed = episode != null ? SourceUtils.unwrapDirectM3u8(episode.getLinkEmbed()) : "";
        if (!fallbackEmbed.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(fallbackEmbed)) {
            launchPlayer(episode, fallbackEmbed, startPosition);
            return;
        }
        String finalMsg = (errorMsg != null && !errorMsg.trim().isEmpty())
                ? errorMsg
                : "Nguồn phát này hiện không khả dụng cho tập đã chọn";
        AppErrorLogger.logError(this,
                AppErrorLogger.CATEGORY_PLAYBACK,
                "Source Playback Unavailable",
                finalMsg,
                "Slug: " + slug + "\nEpisode: " + (episode != null ? episode.getName() : ""));
        Toast.makeText(this, finalMsg, Toast.LENGTH_SHORT).show();
    }

    private ApiClient.ApiCallback<List<VideoQuality>> createQualitiesCallback(
            final EpisodeItem episode, final long startPosition, final String emptyError) {
        return new ApiClient.ApiCallback<List<VideoQuality>>() {
            @Override
            public void onSuccess(List<VideoQuality> qualities) {
                if (!isActivitySafe()) return;
                pbLoading.setVisibility(View.GONE);
                if (qualities != null && !qualities.isEmpty()) {
                    int defaultIdx = SourceUtils.selectPreferredQualityIndex(qualities);
                    String directUrl = qualities.get(defaultIdx).getUrl();
                    if (directUrl != null && !directUrl.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(directUrl)) {
                        launchPlayer(episode, directUrl, startPosition, new ArrayList<>(qualities), defaultIdx);
                    } else {
                        handleSourceStreamFailure(episode, startPosition, emptyError);
                    }
                } else {
                    handleSourceStreamFailure(episode, startPosition, emptyError);
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe()) return;
                pbLoading.setVisibility(View.GONE);
                handleSourceStreamFailure(episode, startPosition, errorMessage);
            }
        };
    }

    private void playEpisode(final EpisodeItem episode, final long startPosition) {
        if (episode == null) return;
        // Ưu tiên phát trực tiếp link M3U8 tốc độ cao nếu có sẵn
        String directM3u8 = episode.getLinkM3u8();
        if (directM3u8 != null && !directM3u8.trim().isEmpty()
                && !SourceUtils.isBrokenPlaceholderUrl(directM3u8)
                && !SourceUtils.isEmbedOnlyUrl(directM3u8)
                && !directM3u8.contains("player.phimapi.com")
                && !directM3u8.contains("/player/")) {
            launchPlayer(episode, directM3u8, startPosition);
            return;
        }

        if (HHTMClient.isManagedSlug(slug)) {
            pbLoading.setVisibility(View.VISIBLE);
            HHTMClient.forSlugOrUrl(slug).resolveStreamQualities(episode.getSlug(),
                    createQualitiesCallback(episode, startPosition, "Không tìm thấy luồng phát hợp lệ"));
            return;
        }

        if (slug != null && slug.startsWith(YanHH3DClient.PREFIX_SLUG)) {
            // Nếu tập phim thuộc server URL kiểu HHTM (hhtm.shop / hh3dhay / yanhh3d.you)
            if (HHTMClient.isManagedWatchUrl(episode.getSlug())) {
                pbLoading.setVisibility(View.VISIBLE);
                HHTMClient.forSlugOrUrl(episode.getSlug()).resolveStreamQualities(episode.getSlug(),
                        createQualitiesCallback(episode, startPosition, "Không tìm thấy luồng phát HHTM"));
                return;
            }

            pbLoading.setVisibility(View.VISIBLE);
            int postId = 0;
            try {
                String fn = episode.getFilename();
                if (fn != null && fn.contains(":")) {
                    postId = Integer.parseInt(fn.split(":")[0]);
                } else if (fn != null) {
                    postId = Integer.parseInt(fn);
                }
            } catch (Exception ignored) {}

            String movieTitle = movieDetail != null ? movieDetail.getName() : "";
            String watchUrl = episode.getSlug();

            YanHH3DClient.getInstance().resolveStreamQualities(movieTitle, postId, episode.getSlug(), episode.getName(), watchUrl,
                    createQualitiesCallback(episode, startPosition, "Không tìm thấy luồng phát YanHH3D tương thích"));
            return;
        }

        if (slug != null && slug.startsWith(PhimMoiClient.PREFIX_SLUG)) {
            pbLoading.setVisibility(View.VISIBLE);
            PhimMoiClient.getInstance().resolveStreamUrl(episode, new ApiClient.ApiCallback<String>() {
                @Override
                public void onSuccess(String streamUrl) {
                    if (!isActivitySafe()) return;
                    pbLoading.setVisibility(View.GONE);
                    launchPlayer(episode, streamUrl, startPosition);
                }

                @Override
                public void onError(String errorMessage) {
                    if (!isActivitySafe()) return;
                    pbLoading.setVisibility(View.GONE);
                    handleSourceStreamFailure(episode, startPosition, errorMessage);
                }
            });
            return;
        }

        if (slug != null && slug.startsWith(PhimChillClient.PREFIX_SLUG)) {
            pbLoading.setVisibility(View.VISIBLE);
            PhimChillClient.getInstance().resolveStreamUrl(episode, new ApiClient.ApiCallback<String>() {
                @Override
                public void onSuccess(String streamUrl) {
                    if (!isActivitySafe()) return;
                    pbLoading.setVisibility(View.GONE);
                    launchPlayer(episode, streamUrl, startPosition);
                }

                @Override
                public void onError(String errorMessage) {
                    if (!isActivitySafe()) return;
                    pbLoading.setVisibility(View.GONE);
                    handleSourceStreamFailure(episode, startPosition, "PhimChill: " + errorMessage);
                }
            });
            return;
        }

        if (slug != null && slug.startsWith(TVHayClient.PREFIX_SLUG)) {
            pbLoading.setVisibility(View.VISIBLE);
            TVHayClient.getInstance().resolveStreamUrl(episode, new ApiClient.ApiCallback<String>() {
                @Override
                public void onSuccess(String streamUrl) {
                    if (!isActivitySafe()) return;
                    pbLoading.setVisibility(View.GONE);
                    String unwrapped = TVHayClient.unwrapDirectM3u8(streamUrl);
                    launchPlayer(episode, unwrapped, startPosition);
                }

                @Override
                public void onError(String errorMessage) {
                    if (!isActivitySafe()) return;
                    pbLoading.setVisibility(View.GONE);
                    String unwrapped = TVHayClient.unwrapDirectM3u8(episode.getLinkEmbed());
                    if (unwrapped != null && !unwrapped.isEmpty()
                            && !SourceUtils.isBrokenPlaceholderUrl(unwrapped)) {
                        launchPlayer(episode, unwrapped, startPosition);
                    } else {
                        handleSourceStreamFailure(episode, startPosition, "TVHay: " + errorMessage);
                    }
                }
            });
            return;
        }

        if (HHKungFuClient.isManagedSlug(slug)) {
            pbLoading.setVisibility(View.VISIBLE);
            String movieTitle = movieDetail != null ? movieDetail.getName() : "";
            HHKungFuClient.forSlug(slug).resolveStreamQualities(movieTitle, episode,
                    createQualitiesCallback(episode, startPosition, "Không tìm thấy luồng phát tương thích"));
            return;
        }

        if (slug != null && slug.startsWith(TuTienClient.PREFIX_SLUG)) {
            pbLoading.setVisibility(View.VISIBLE);
            TuTienClient.getInstance().resolveStreamQualities(episode,
                    createQualitiesCallback(episode, startPosition, "Không tìm thấy luồng phát Tu Tiên TV"));
            return;
        }

        if (slug != null && slug.startsWith(TramHH3DClient.PREFIX_SLUG)) {
            pbLoading.setVisibility(View.VISIBLE);
            TramHH3DClient.getInstance().resolveStreamQualities(episode,
                    createQualitiesCallback(episode, startPosition, "Không tìm thấy luồng phát Trạm HH3D"));
            return;
        }

        if (slug != null && slug.startsWith(NguonCClient.PREFIX_SLUG)) {
            if (directM3u8 != null && !directM3u8.isEmpty() && !directM3u8.contains("embed.php")) {
                launchPlayer(episode, directM3u8, startPosition);
            } else {
                String nguonCEmbed = episode.getLinkEmbed();
                if (nguonCEmbed != null && !nguonCEmbed.trim().isEmpty()
                        && !SourceUtils.isBrokenPlaceholderUrl(nguonCEmbed)) {
                    launchPlayer(episode, nguonCEmbed.trim(), startPosition);
                } else {
                    handleSourceStreamFailure(episode, startPosition, "Nguồn C chưa có luồng phát cho tập này");
                }
            }
            return;
        }

        String videoUrl = episode.getLinkM3u8();
        if (videoUrl == null || videoUrl.isEmpty()) {
            videoUrl = episode.getLinkEmbed();
        }

        if (videoUrl == null || videoUrl.isEmpty()) {
            Toast.makeText(this, "Đường dẫn tập phim này bị lỗi hoặc chưa hỗ trợ", Toast.LENGTH_SHORT).show();
            return;
        }

        launchPlayer(episode, videoUrl, startPosition);
    }

    private void launchPlayer(EpisodeItem episode, String videoUrl, long startPosition) {
        launchPlayer(episode, videoUrl, startPosition, null, 0);
    }

    private void launchPlayer(EpisodeItem episode, String videoUrl, long startPosition, ArrayList<VideoQuality> qualities, int currentQualityIndex) {
        // Save episode and server lists to memory holder to eliminate TransactionTooLargeException
        try {
            List<EpisodeItem> activeList = (episodeServers != null && currentServerIndex < episodeServers.size())
                    ? episodeServers.get(currentServerIndex).getServerData() : null;
            PlaybackDataHolder.getInstance().setEpisodeData(activeList, episodeServers);
        } catch (Throwable ignored) {}

        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra(PlayerActivity.EXTRA_SLUG, slug);
        intent.putExtra(PlayerActivity.EXTRA_MOVIE_NAME, movieDetail != null ? movieDetail.getName() : "");
        intent.putExtra("EXTRA_ORIGIN_NAME", movieDetail != null ? movieDetail.getOriginName() : "");
        intent.putExtra(PlayerActivity.EXTRA_EPISODE_NAME, episode.getName());
        intent.putExtra(PlayerActivity.EXTRA_EPISODE_SLUG, episode.getSlug());
        intent.putExtra(PlayerActivity.EXTRA_M3U8_URL, videoUrl);
        intent.putExtra(PlayerActivity.EXTRA_EMBED_URL, episode.getLinkEmbed());
        intent.putExtra(PlayerActivity.EXTRA_POSTER_URL, movieDetail != null ? movieDetail.getPosterUrl() : "");
        intent.putExtra(PlayerActivity.EXTRA_START_POSITION, startPosition);
        intent.putExtra(PlayerActivity.EXTRA_CURRENT_SERVER_INDEX, currentServerIndex);

        if (qualities != null && !qualities.isEmpty()) {
            intent.putExtra(PlayerActivity.EXTRA_QUALITY_LIST, qualities);
            intent.putExtra(PlayerActivity.EXTRA_CURRENT_QUALITY_INDEX, currentQualityIndex);
        }

        // Only pass small lists cleanly across Binder to avoid TransactionTooLargeException
        if (episodeServers != null && !episodeServers.isEmpty()) {
            int totalEps = 0;
            for (Episode srv : episodeServers) {
                if (srv != null && srv.getServerData() != null) {
                    totalEps += srv.getServerData().size();
                }
            }
            if (totalEps <= 60) {
                intent.putExtra(PlayerActivity.EXTRA_SERVER_LIST, new ArrayList<>(episodeServers));
            }
        }
        if (episodeServers != null && currentServerIndex < episodeServers.size()) {
            List<EpisodeItem> list = episodeServers.get(currentServerIndex).getServerData();
            if (list != null && list.size() <= CHUNK_SIZE) {
                intent.putExtra(PlayerActivity.EXTRA_EPISODE_LIST, new ArrayList<>(list));
            }
        }

        try {
            startActivity(intent);
        } catch (Throwable t) {
            t.printStackTrace();
            AppErrorLogger.logError(this,
                    AppErrorLogger.CATEGORY_PLAYBACK,
                    "Launch Player Failed",
                    t.getMessage() != null ? t.getMessage() : "Không thể mở trình phát",
                    android.util.Log.getStackTraceString(t));
            Toast.makeText(this, "Không thể mở trình phát: " + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }
}
