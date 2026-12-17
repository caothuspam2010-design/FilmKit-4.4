package com.filmkit.android44.ui;

import android.app.ActivityManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.content.res.AppCompatResources;

import com.bumptech.glide.Glide;
import com.filmkit.android44.R;
import com.filmkit.android44.db.DatabaseHelper;
import com.filmkit.android44.model.Episode;
import com.filmkit.android44.model.EpisodeItem;
import com.filmkit.android44.model.VideoQuality;
import com.filmkit.android44.model.WatchHistoryItem;
import com.filmkit.android44.network.ApiClient;
import com.filmkit.android44.network.HHTMClient;
import com.filmkit.android44.network.HHKungFuClient;
import com.filmkit.android44.network.NguonCClient;
import com.filmkit.android44.network.OkHttpMediaDataSource;
import com.filmkit.android44.network.PhimChillClient;
import com.filmkit.android44.network.PhimMoiClient;
import com.filmkit.android44.network.PngTsDataSource;
import com.filmkit.android44.network.SourceUtils;
import com.filmkit.android44.network.TLSSocketFactory;
import com.filmkit.android44.network.TVHayClient;
import com.filmkit.android44.network.TramHH3DClient;
import com.filmkit.android44.network.TrustAllManager;
import com.filmkit.android44.network.TuTienClient;
import com.filmkit.android44.network.YanHH3DClient;
import com.filmkit.android44.sync.CloudSyncManager;
import com.filmkit.android44.util.AppErrorLogger;
import com.filmkit.android44.util.PlaybackDataHolder;
import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.DefaultLoadControl;
import com.google.android.exoplayer2.DefaultRenderersFactory;
import com.google.android.exoplayer2.ExoPlayer;
import com.google.android.exoplayer2.Format;
import com.google.android.exoplayer2.LoadControl;
import com.google.android.exoplayer2.MediaItem;
import com.google.android.exoplayer2.PlaybackException;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.audio.AudioAttributes;
import com.google.android.exoplayer2.source.MediaSource;
import com.google.android.exoplayer2.source.ProgressiveMediaSource;
import com.google.android.exoplayer2.source.TrackGroup;
import com.google.android.exoplayer2.source.TrackGroupArray;
import com.google.android.exoplayer2.source.UnrecognizedInputFormatException;
import com.google.android.exoplayer2.source.hls.HlsMediaSource;
import com.google.android.exoplayer2.trackselection.DefaultTrackSelector;
import com.google.android.exoplayer2.trackselection.MappingTrackSelector;
import com.google.android.exoplayer2.ui.AspectRatioFrameLayout;
import com.google.android.exoplayer2.ui.PlayerView;
import com.google.android.exoplayer2.upstream.DataSource;
import com.google.android.exoplayer2.upstream.DefaultAllocator;
import com.google.android.exoplayer2.upstream.DefaultLoadErrorHandlingPolicy;
import com.google.android.exoplayer2.upstream.HttpDataSource;
import com.google.android.exoplayer2.upstream.LoadErrorHandlingPolicy;

import java.util.ArrayList;
import java.util.Formatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.HttpsURLConnection;

public class PlayerActivity extends AppCompatActivity {

    public static final String EXTRA_SLUG = "extra_slug";
    public static final String EXTRA_MOVIE_NAME = "extra_movie_name";
    public static final String EXTRA_EPISODE_NAME = "extra_episode_name";
    public static final String EXTRA_EPISODE_SLUG = "extra_episode_slug";
    public static final String EXTRA_M3U8_URL = "extra_m3u8_url";
    public static final String EXTRA_EMBED_URL = "extra_embed_url";
    public static final String EXTRA_POSTER_URL = "extra_poster_url";
    public static final String EXTRA_START_POSITION = "extra_start_position";
    public static final String EXTRA_EPISODE_LIST = "extra_episode_list";
    public static final String EXTRA_SERVER_LIST = "extra_server_list";
    public static final String EXTRA_CURRENT_SERVER_INDEX = "extra_current_server_index";
    public static final String EXTRA_QUALITY_LIST = "extra_quality_list";
    public static final String EXTRA_CURRENT_QUALITY_INDEX = "extra_current_quality_index";

    private static final long HISTORY_SAVE_INTERVAL_MS = 10000L;

    private String slug;
    private String movieName;
    private String originMovieName;
    private String episodeName;
    private String episodeSlug;
    private String m3u8Url;
    private String embedUrl;
    private String posterUrl;
    private long startPosition = 0;
    private List<EpisodeItem> episodeList;
    private List<Episode> serverList;
    private int currentServerIndex = 0;
    private List<VideoQuality> qualityList;
    private int currentQualityIndex = 0;

    private PlayerView playerView;
    private WebView webViewPlayer;
    private ExoPlayer player;
    private DefaultTrackSelector trackSelector;
    private DatabaseHelper dbHelper;
    private ExecutorService dbExecutor;
    private long lastHistorySavedAtMs = 0L;
    private int playbackGeneration = 0;
    private boolean currentEpisodeMarkedWatched = false;
    private boolean isScreenLocked = false;
    private float currentPlaybackSpeed = 1.0f;
    private static final float[] SPEED_OPTIONS = {0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f};
    private static final long SKIP_INTRO_MS = 85_000L;
    private int autoNextRemainingSec = 0;
    private final StringBuilder remoteDigitBuffer = new StringBuilder();

    // Controls views
    private View controlsOverlay;
    private ImageView btnPlayerBack, btnAspectRatio;
    private Button btnServerAudio, btnQuality, btnAudioTracks, btnPlaybackSpeed, btnLockScreen, btnUnlockScreen;
    private Button btnSkipIntro, btnSelectEpisode, btnTopSelectEpisode, btnNextEpisode;
    private View layoutAutoNext;
    private TextView tvAutoNextTitle;
    private Button btnAutoNextPlayNow, btnAutoNextCancel;
    private TextView tvPlayerTitle, tvPlayerEpisode;
    private ImageView btnRewind, btnPlayPause, btnForward;
    private TextView tvCurrentTime, tvDuration;
    private SeekBar playerSeekBar;
    private ProgressBar miniProgressBar;
    private ProgressBar pbBuffering;
    private LinearLayout layoutError;
    private TextView tvErrorMessage;
    private Button btnRetry, btnFallbackAuto, btnErrorSelectEpisode, btnErrorViewLogs;

    // Gesture HUD
    private LinearLayout hudBrightness, hudVolume;
    private TextView tvBrightnessValue, tvVolumeValue;

    private AudioManager audioManager;
    private int maxVolume;
    private float currentBrightness = -1f;

    private boolean isUserSeeking = false;
    private final Set<Integer> triedQualityIndices = new HashSet<>();
    private final Set<Integer> triedServerIndices = new HashSet<>();
    private boolean preserveTriedServers = false;
    private String alternateStreamRetriedForUrl = null;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final StringBuilder formatBuilder = new StringBuilder();
    private final Formatter formatter = new Formatter(formatBuilder, Locale.getDefault());

    private int resizeModeIndex = 0;
    private static final int[] RESIZE_MODES = {
            AspectRatioFrameLayout.RESIZE_MODE_FIT,
            AspectRatioFrameLayout.RESIZE_MODE_FILL,
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
            AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
    };
    private static final String[] RESIZE_NAMES = {
            "Vừa màn hình (Fit)", "Tràn viền (Fill)", "Phóng to (Zoom)", "Cố định chiều rộng"
    };

    private final Runnable hideControlsRunnable = new Runnable() {
        @Override
        public void run() {
            hideControls();
        }
    };

    private final Runnable hideHudRunnable = new Runnable() {
        @Override
        public void run() {
            if (hudBrightness != null)
                hudBrightness.setVisibility(View.GONE);
            if (hudVolume != null)
                hudVolume.setVisibility(View.GONE);
        }
    };

    private final Runnable autoNextTickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isActivitySafe() || layoutAutoNext == null || layoutAutoNext.getVisibility() != View.VISIBLE) {
                return;
            }
            if (autoNextRemainingSec <= 0) {
                cancelAutoNextCountdown();
                playNextEpisode();
                return;
            }
            if (tvAutoNextTitle != null) {
                tvAutoNextTitle.setText("Chuyển tập tiếp theo sau " + autoNextRemainingSec + "s...");
            }
            autoNextRemainingSec--;
            handler.postDelayed(this, 1000);
        }
    };

    private final Runnable commitRemoteDigitsRunnable = new Runnable() {
        @Override
        public void run() {
            String digits = remoteDigitBuffer.toString().trim();
            remoteDigitBuffer.setLength(0);
            if (digits.isEmpty() || !isActivitySafe() || episodeList == null || episodeList.isEmpty()) {
                return;
            }
            try {
                int targetNum = Integer.parseInt(digits);
                int targetIdx = -1;
                for (int i = 0; i < episodeList.size(); i++) {
                    EpisodeItem ep = episodeList.get(i);
                    int n = SourceUtils.extractEpisodeNumber(ep.getName(), ep.getSlug());
                    if (n == targetNum) {
                        targetIdx = i;
                        break;
                    }
                }
                if (targetIdx < 0 && targetNum >= 1 && targetNum <= episodeList.size()) {
                    targetIdx = targetNum - 1;
                }
                if (targetIdx >= 0) {
                    Toast.makeText(PlayerActivity.this, "Chuyển sang Tập " + targetNum, Toast.LENGTH_SHORT).show();
                    playEpisodeAtIndex(targetIdx);
                } else {
                    Toast.makeText(PlayerActivity.this, "Không có Tập " + targetNum, Toast.LENGTH_SHORT).show();
                }
            } catch (NumberFormatException ignored) {
            }
        }
    };

    private final Runnable updateProgressRunnable = new Runnable() {
        @Override
        public void run() {
            if (player != null && !isUserSeeking) {
                long pos = player.getCurrentPosition();
                long dur = player.getDuration();
                long buf = player.getBufferedPosition();

                if (dur > 0) {
                    int progress = (int) ((pos * 1000) / dur);
                    int secondaryProgress = (int) ((buf * 1000) / dur);

                    if (playerSeekBar != null) {
                        playerSeekBar.setProgress(progress);
                        playerSeekBar.setSecondaryProgress(secondaryProgress);
                    }
                    if (miniProgressBar != null) {
                        miniProgressBar.setProgress(progress);
                        miniProgressBar.setSecondaryProgress(secondaryProgress);
                    }

                    if (tvCurrentTime != null)
                        tvCurrentTime.setText(stringForTime(pos));
                    if (tvDuration != null)
                        tvDuration.setText(stringForTime(dur));
                }

                long now = System.currentTimeMillis();
                if (pos > 2000 && (now - lastHistorySavedAtMs) >= HISTORY_SAVE_INTERVAL_MS) {
                    lastHistorySavedAtMs = now;
                    saveWatchPositionAsync(pos, dur);
                }
                if (!currentEpisodeMarkedWatched && dur > 60_000L && pos >= (long) (dur * 0.65d)) {
                    markCurrentEpisodeWatchedAsync();
                }
            }
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                    WindowManager.LayoutParams.FLAG_FULLSCREEN);

            setContentView(R.layout.activity_player);

            dbHelper = DatabaseHelper.getInstance(this);
            dbExecutor = Executors.newSingleThreadExecutor();
            audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (audioManager != null) {
                maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            }

            extractIntentExtras();
            initViews();
            setupListeners();
            setupGestures();
            initializePlayer();
        } catch (Throwable t) {
            t.printStackTrace();
            AppErrorLogger.logError(this,
                    AppErrorLogger.CATEGORY_CRASH,
                    "Player Init Error",
                    t.getMessage() != null ? t.getMessage() : "Không thể phát video",
                    android.util.Log.getStackTraceString(t));
            Toast.makeText(this, "Không thể phát video: " + t.getMessage(), Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUi();
        if (player != null && !player.isPlaying()) {
            player.play();
        }
        if (webViewPlayer != null && webViewPlayer.getVisibility() == View.VISIBLE) {
            webViewPlayer.onResume();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (player != null) {
            long pos = player.getCurrentPosition();
            long dur = player.getDuration();
            player.pause();
            saveWatchPositionAsync(pos, dur, true);
        }
        if (webViewPlayer != null && webViewPlayer.getVisibility() == View.VISIBLE) {
            webViewPlayer.onPause();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        releasePlayer();
        destroyWebViewSafely();
        if (dbExecutor != null) {
            dbExecutor.shutdown();
            dbExecutor = null;
        }
    }

    private void destroyWebViewSafely() {
        if (webViewPlayer != null) {
            try {
                webViewPlayer.stopLoading();
                webViewPlayer.clearHistory();
                webViewPlayer.loadUrl("about:blank");
                ViewParent parent = webViewPlayer.getParent();
                if (parent instanceof ViewGroup) {
                    ((ViewGroup) parent).removeView(webViewPlayer);
                }
                webViewPlayer.removeAllViews();
                webViewPlayer.destroy();
            } catch (Throwable ignored) {
            }
            webViewPlayer = null;
        }
    }

    @SuppressWarnings("unchecked")
    private void extractIntentExtras() {
        slug = getIntent().getStringExtra(EXTRA_SLUG);
        movieName = getIntent().getStringExtra(EXTRA_MOVIE_NAME);
        originMovieName = getIntent().getStringExtra("EXTRA_ORIGIN_NAME");
        episodeName = getIntent().getStringExtra(EXTRA_EPISODE_NAME);
        episodeSlug = getIntent().getStringExtra(EXTRA_EPISODE_SLUG);
        m3u8Url = unwrapDirectM3u8(getIntent().getStringExtra(EXTRA_M3U8_URL));
        embedUrl = getIntent().getStringExtra(EXTRA_EMBED_URL);
        posterUrl = getIntent().getStringExtra(EXTRA_POSTER_URL);
        startPosition = getIntent().getLongExtra(EXTRA_START_POSITION, 0);

        try {
            episodeList = PlaybackDataHolder.getInstance().getEpisodeList();
            if (episodeList == null || episodeList.isEmpty()) {
                episodeList = (List<EpisodeItem>) getIntent().getSerializableExtra(EXTRA_EPISODE_LIST);
            }
        } catch (Exception ignored) {
            episodeList = new ArrayList<>();
        }

        try {
            serverList = PlaybackDataHolder.getInstance().getServerList();
            if (serverList == null || serverList.isEmpty()) {
                serverList = (List<Episode>) getIntent().getSerializableExtra(EXTRA_SERVER_LIST);
            }
            currentServerIndex = getIntent().getIntExtra(EXTRA_CURRENT_SERVER_INDEX, 0);
        } catch (Exception ignored) {
            serverList = new ArrayList<>();
            currentServerIndex = 0;
        }

        try {
            qualityList = (List<VideoQuality>) getIntent().getSerializableExtra(EXTRA_QUALITY_LIST);
            currentQualityIndex = getIntent().getIntExtra(EXTRA_CURRENT_QUALITY_INDEX, 0);
        } catch (Exception ignored) {
            qualityList = new ArrayList<>();
            currentQualityIndex = 0;
        }
    }

    private void initViews() {
        playerView = findViewById(R.id.playerView);
        webViewPlayer = findViewById(R.id.webViewPlayer);
        controlsOverlay = findViewById(R.id.controlsOverlay);
        miniProgressBar = findViewById(R.id.miniProgressBar);

        btnPlayerBack = findViewById(R.id.btnPlayerBack);
        btnAspectRatio = findViewById(R.id.btnAspectRatio);
        btnServerAudio = findViewById(R.id.btnServerAudio);
        btnQuality = findViewById(R.id.btnQuality);
        btnAudioTracks = findViewById(R.id.btnAudioTracks);
        btnPlaybackSpeed = findViewById(R.id.btnPlaybackSpeed);
        btnLockScreen = findViewById(R.id.btnLockScreen);
        btnUnlockScreen = findViewById(R.id.btnUnlockScreen);
        btnSkipIntro = findViewById(R.id.btnSkipIntro);
        btnTopSelectEpisode = findViewById(R.id.btnTopSelectEpisode);
        btnSelectEpisode = findViewById(R.id.btnSelectEpisode);
        btnNextEpisode = findViewById(R.id.btnNextEpisode);
        layoutAutoNext = findViewById(R.id.layoutAutoNext);
        tvAutoNextTitle = findViewById(R.id.tvAutoNextTitle);
        btnAutoNextPlayNow = findViewById(R.id.btnAutoNextPlayNow);
        btnAutoNextCancel = findViewById(R.id.btnAutoNextCancel);

        tvPlayerTitle = findViewById(R.id.tvPlayerTitle);
        tvPlayerEpisode = findViewById(R.id.tvPlayerEpisode);

        btnRewind = findViewById(R.id.btnRewind);
        btnPlayPause = findViewById(R.id.btnPlayPause);
        btnForward = findViewById(R.id.btnForward);

        tvCurrentTime = findViewById(R.id.tvCurrentTime);
        tvDuration = findViewById(R.id.tvDuration);
        playerSeekBar = findViewById(R.id.playerSeekBar);
        pbBuffering = findViewById(R.id.pbBuffering);

        layoutError = findViewById(R.id.layoutError);
        tvErrorMessage = findViewById(R.id.tvErrorMessage);
        btnRetry = findViewById(R.id.btnRetry);
        btnFallbackAuto = findViewById(R.id.btnFallbackAuto);
        btnErrorSelectEpisode = findViewById(R.id.btnErrorSelectEpisode);
        btnErrorViewLogs = findViewById(R.id.btnErrorViewLogs);

        hudBrightness = findViewById(R.id.hudBrightness);
        hudVolume = findViewById(R.id.hudVolume);
        tvBrightnessValue = findViewById(R.id.tvBrightnessValue);
        tvVolumeValue = findViewById(R.id.tvVolumeValue);

        if (tvPlayerTitle != null)
            tvPlayerTitle.setText(movieName != null ? movieName : "");
        if (tvPlayerEpisode != null)
            tvPlayerEpisode.setText(episodeName != null ? episodeName : "");

        updateNextButtonVisibility();
        updateEpisodeButtonsVisibility();
    }

    private void updateNextButtonVisibility() {
        if (btnNextEpisode != null) {
            btnNextEpisode.setVisibility(hasNextEpisode() ? View.VISIBLE : View.GONE);
        }
    }

    private void updateEpisodeButtonsVisibility() {
        boolean hasEpisodes = episodeList != null && episodeList.size() > 1;
        if (btnSelectEpisode != null) {
            btnSelectEpisode.setVisibility(hasEpisodes ? View.VISIBLE : View.GONE);
        }
        if (btnTopSelectEpisode != null) {
            btnTopSelectEpisode.setVisibility(hasEpisodes ? View.VISIBLE : View.GONE);
        }
    }

    private void seekRelative(long deltaMs) {
        if (player == null)
            return;
        long pos = player.getCurrentPosition();
        long dur = player.getDuration();
        long target = pos + deltaMs;
        if (target < 0) {
            target = 0;
        }
        if (dur > 0 && target > dur) {
            target = dur;
        }
        player.seekTo(target);
    }

    private void setupListeners() {
        btnPlayerBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        btnPlayPause.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePlayPause();
            }
        });

        btnRewind.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                seekRelative(-10000);
                resetHideControlsTimer();
            }
        });

        btnForward.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                seekRelative(10000);
                resetHideControlsTimer();
            }
        });

        if (btnSelectEpisode != null) {
            btnSelectEpisode.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showEpisodePickerDialog();
                }
            });
        }

        if (btnTopSelectEpisode != null) {
            btnTopSelectEpisode.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showEpisodePickerDialog();
                }
            });
        }

        if (btnErrorSelectEpisode != null) {
            btnErrorSelectEpisode.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showEpisodePickerDialog();
                }
            });
        }

        if (btnErrorViewLogs != null) {
            btnErrorViewLogs.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(PlayerActivity.this, ErrorLogActivity.class));
                }
            });
        }

        btnNextEpisode.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cancelAutoNextCountdown();
                playNextEpisode();
            }
        });

        if (btnSkipIntro != null) {
            btnSkipIntro.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    seekRelative(SKIP_INTRO_MS);
                    Toast.makeText(PlayerActivity.this, "Bỏ qua mở đầu (+85 giây)", Toast.LENGTH_SHORT).show();
                    resetHideControlsTimer();
                }
            });
        }

        if (btnPlaybackSpeed != null) {
            btnPlaybackSpeed.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showPlaybackSpeedDialog();
                }
            });
        }

        if (btnAudioTracks != null) {
            btnAudioTracks.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showAudioSubtitleTrackDialog();
                }
            });
        }

        if (btnLockScreen != null) {
            btnLockScreen.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    setScreenLocked(true);
                }
            });
        }

        if (btnUnlockScreen != null) {
            btnUnlockScreen.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    setScreenLocked(false);
                }
            });
        }

        if (btnAutoNextPlayNow != null) {
            btnAutoNextPlayNow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    cancelAutoNextCountdown();
                    playNextEpisode();
                }
            });
        }

        if (btnAutoNextCancel != null) {
            btnAutoNextCancel.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    cancelAutoNextCountdown();
                }
            });
        }

        btnAspectRatio.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleAspectRatio();
            }
        });

        setupServerAudioButton();
        setupQualityButton();

        btnRetry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                layoutError.setVisibility(View.GONE);
                alternateStreamRetriedForUrl = null;
                releasePlayer();
                initializePlayer();
            }
        });

        if (btnFallbackAuto != null) {
            btnFallbackAuto.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (serverList != null && serverList.size() > 1) {
                        showServerAudioDialog();
                    } else {
                        if (layoutError != null) {
                            layoutError.setVisibility(View.GONE);
                        }
                        alternateStreamRetriedForUrl = null;
                        releasePlayer();
                        initializePlayer();
                    }
                }
            });
        }

        playerSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && player != null && player.getDuration() > 0) {
                    long newPos = (player.getDuration() * progress) / 1000;
                    tvCurrentTime.setText(stringForTime(newPos));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                isUserSeeking = true;
                handler.removeCallbacks(hideControlsRunnable);
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                if (player != null && player.getDuration() > 0) {
                    long newPos = (player.getDuration() * seekBar.getProgress()) / 1000;
                    player.seekTo(newPos);
                }
                isUserSeeking = false;
                resetHideControlsTimer();
            }
        });
    }

    private void setupGestures() {
        final GestureDetector gestureDetector = new GestureDetector(this,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onSingleTapConfirmed(MotionEvent e) {
                        if (isScreenLocked) {
                            flashUnlockButton();
                            return true;
                        }
                        toggleControls();
                        return true;
                    }

                    @Override
                    public boolean onDoubleTap(MotionEvent e) {
                        if (isScreenLocked) {
                            flashUnlockButton();
                            return true;
                        }
                        int screenWidth = getResources().getDisplayMetrics().widthPixels;
                        if (e.getX() > (screenWidth * 2f / 3f)) {
                            if (player != null) {
                                seekRelative(10000);
                                Toast.makeText(PlayerActivity.this, "+10 giây", Toast.LENGTH_SHORT).show();
                            }
                        } else if (e.getX() < (screenWidth / 3f)) {
                            if (player != null) {
                                seekRelative(-10000);
                                Toast.makeText(PlayerActivity.this, "-10 giây", Toast.LENGTH_SHORT).show();
                            }
                        } else {
                            togglePlayPause();
                        }
                        return true;
                    }

                    @Override
                    public boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY) {
                        if (isScreenLocked || e1 == null || e2 == null)
                            return false;
                        int screenWidth = getResources().getDisplayMetrics().widthPixels;
                        int screenHeight = getResources().getDisplayMetrics().heightPixels;
                        if (screenWidth <= 0 || screenHeight <= 0)
                            return false;

                        float deltaY = (e1.getY() - e2.getY()) / screenHeight;

                        if (e1.getX() < screenWidth / 2f) {
                            adjustBrightness(deltaY);
                        } else {
                            adjustVolume(deltaY);
                        }
                        return true;
                    }
                });

        findViewById(R.id.playerRoot).setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                gestureDetector.onTouchEvent(event);
                return true;
            }
        });
    }

    private void adjustBrightness(float percent) {
        Window window = getWindow();
        WindowManager.LayoutParams lp = window.getAttributes();
        if (currentBrightness < 0) {
            currentBrightness = lp.screenBrightness >= 0 ? lp.screenBrightness : 0.5f;
        }

        currentBrightness = Math.max(0.01f, Math.min(1.0f, currentBrightness + percent * 0.05f));
        lp.screenBrightness = currentBrightness;
        window.setAttributes(lp);

        int displayValue = (int) (currentBrightness * 100);
        tvBrightnessValue.setText(displayValue + "%");
        hudBrightness.setVisibility(View.VISIBLE);
        hudVolume.setVisibility(View.GONE);

        handler.removeCallbacks(hideHudRunnable);
        handler.postDelayed(hideHudRunnable, 1500);
    }

    private void adjustVolume(float percent) {
        if (audioManager == null || maxVolume <= 0)
            return;
        int currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        int change = (int) (percent * maxVolume * 0.1f);
        int targetVol = Math.max(0, Math.min(maxVolume, currentVol + (change != 0 ? change : (percent > 0 ? 1 : -1))));

        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0);

        int percentVal = (int) (((float) targetVol / maxVolume) * 100);
        tvVolumeValue.setText(percentVal + "%");
        hudVolume.setVisibility(View.VISIBLE);
        hudBrightness.setVisibility(View.GONE);

        handler.removeCallbacks(hideHudRunnable);
        handler.postDelayed(hideHudRunnable, 1500);
    }

    public static String unwrapDirectM3u8(String url) {
        return SourceUtils.unwrapDirectM3u8(url);
    }

    /**
     * Chỉ coi là luồng phát thẳng cho ExoPlayer nếu URL thực sự là media/playlist;
     * mọi URL trang HTML player (kkphimplayer, player.phimapi.com, streamvsmov/video/..., streamrpt1 HTML) đều qua WebView.
     */
    private boolean isWebEmbed(String url) {
        if (url == null || url.trim().isEmpty())
            return false;
        String unwrapped = unwrapDirectM3u8(url);
        return !SourceUtils.isDirectPlayableStream(unwrapped);
    }

    private void setupWebViewPlayer(final String targetEmbedUrl) {
        if (!isActivitySafe()) {
            return;
        }
        if (SourceUtils.isBrokenPlaceholderUrl(targetEmbedUrl)) {
            tryNextSameSourceFallback("Nguồn phát nhúng không khả dụng");
            return;
        }
        if (qualityList != null && currentQualityIndex >= 0 && currentQualityIndex < qualityList.size()) {
            triedQualityIndices.add(currentQualityIndex);
        }
        final int gen = playbackGeneration;
        handler.removeCallbacks(updateProgressRunnable);
        releasePlayer();
        if (playerView != null)
            playerView.setVisibility(View.GONE);
        if (pbBuffering != null)
            pbBuffering.setVisibility(View.VISIBLE);
        if (layoutError != null)
            layoutError.setVisibility(View.GONE);

        if (webViewPlayer != null) {
            final boolean[] embedFailed = new boolean[]{false};
            final Uri targetUri = Uri.parse(targetEmbedUrl);
            final String targetHost = targetUri.getHost() != null ? targetUri.getHost().toLowerCase(Locale.US) : "";

            webViewPlayer.setBackgroundColor(android.graphics.Color.BLACK);
            webViewPlayer.setVisibility(View.VISIBLE);
            WebSettings webSettings = webViewPlayer.getSettings();
            webSettings.setJavaScriptEnabled(true);
            webSettings.setDomStorageEnabled(true);
            webSettings.setAllowFileAccess(true);
            webSettings.setUseWideViewPort(true);
            webSettings.setLoadWithOverviewMode(true);
            webSettings.setMediaPlaybackRequiresUserGesture(false);
            if (SourceUtils.requiresAndroidUserAgentForEmbed(targetEmbedUrl)) {
                webSettings.setUserAgentString(
                        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");
            } else {
                webSettings.setUserAgentString(
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
            }

            CookieManager cookieManager = CookieManager.getInstance();
            cookieManager.setAcceptCookie(true);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                cookieManager.setAcceptThirdPartyCookies(webViewPlayer, true);
            }

            webViewPlayer.setWebChromeClient(new WebChromeClient());
            webViewPlayer.setWebViewClient(new WebViewClient() {
                private void failWebEmbed(String reason) {
                    if (!isActivitySafe() || gen != playbackGeneration || embedFailed[0]) {
                        return;
                    }
                    embedFailed[0] = true;
                    if (pbBuffering != null) {
                        pbBuffering.setVisibility(View.GONE);
                    }
                    if (webViewPlayer != null) {
                        webViewPlayer.stopLoading();
                        webViewPlayer.loadUrl("about:blank");
                        webViewPlayer.setVisibility(View.GONE);
                    }
                    tryNextSameSourceFallback(reason);
                }

                @Override
                @SuppressWarnings("deprecation")
                public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                    super.onReceivedError(view, errorCode, description, failingUrl);
                    AppErrorLogger.logError(PlayerActivity.this,
                            AppErrorLogger.CATEGORY_PLAYBACK,
                            "WebView Embed Error (" + errorCode + ")",
                            description != null ? description : "Lỗi tải trình phát nhúng",
                            "Movie: " + movieName + "\nEpisode: " + episodeName + "\nURL: " + failingUrl);

                    String lowerFail = failingUrl != null ? failingUrl.toLowerCase(Locale.US) : "";
                    boolean matchesTarget = failingUrl == null
                            || failingUrl.equalsIgnoreCase(targetEmbedUrl)
                            || (!targetHost.isEmpty() && lowerFail.contains(targetHost));
                    if (matchesTarget) {
                        failWebEmbed("Lỗi tải trình phát web (" + errorCode + "): "
                                + (description != null ? description : "Không kết nối được"));
                    }
                }

                @Override
                @android.annotation.TargetApi(Build.VERSION_CODES.M)
                public void onReceivedHttpError(WebView view, WebResourceRequest request,
                        WebResourceResponse errorResponse) {
                    super.onReceivedHttpError(view, request, errorResponse);
                    if (errorResponse == null || errorResponse.getStatusCode() < 400) {
                        return;
                    }
                    String reqUrl = (request != null && request.getUrl() != null)
                            ? request.getUrl().toString()
                            : "";
                    String lowerReq = reqUrl.toLowerCase(Locale.US);
                    boolean isTargetEmbedDoc = (request != null && request.isForMainFrame())
                            || (!targetHost.isEmpty() && lowerReq.contains(targetHost)
                                    && (lowerReq.contains("/embed") || lowerReq.contains("/player")));
                    if (isTargetEmbedDoc) {
                        int code = errorResponse.getStatusCode();
                        AppErrorLogger.logError(PlayerActivity.this,
                                AppErrorLogger.CATEGORY_PLAYBACK,
                                "WebView HTTP " + code,
                                "Máy chủ nhúng từ chối truy cập",
                                "Movie: " + movieName + "\nEpisode: " + episodeName + "\nURL: " + reqUrl);
                        failWebEmbed("Máy chủ phát từ chối truy cập (HTTP " + code + ")");
                    }
                }

                @Override
                public void onPageFinished(final WebView view, String url) {
                    super.onPageFinished(view, url);
                    if (!isActivitySafe() || gen != playbackGeneration || embedFailed[0]) {
                        return;
                    }
                    if (pbBuffering != null) {
                        pbBuffering.setVisibility(View.GONE);
                    }
                    if (url != null && !"about:blank".equalsIgnoreCase(url)) {
                        handler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                if (!isActivitySafe() || gen != playbackGeneration || embedFailed[0]
                                        || webViewPlayer == null) {
                                    return;
                                }
                                webViewPlayer.evaluateJavascript(
                                        "(function(){try{var t=(document.body&&(document.body.innerText||document.body.textContent))||'';return t.substring(0,500);}catch(e){return '';}})();",
                                        new ValueCallback<String>() {
                                            @Override
                                            public void onReceiveValue(String value) {
                                                if (value == null || value.length() <= 2) {
                                                    return;
                                                }
                                                String lowerText = SourceUtils.stripAccents(value)
                                                        .toLowerCase(Locale.US);
                                                if (lowerText.contains("khong duoc phep truy cap")
                                                        || lowerText.contains("han che truy cap")
                                                        || lowerText.contains("chi co the phat trong iframe")
                                                        || lowerText.contains("da het han")
                                                        || lowerText.contains("website nay da bi chan")
                                                        || lowerText.contains("unable to access")
                                                        || lowerText.contains("access denied")) {
                                                    failWebEmbed("Trình phát web báo hạn chế truy cập hoặc hết hạn");
                                                }
                                            }
                                        });
                            }
                        }, 450);
                    }
                }

                @Override
                public void onReceivedSslError(WebView view, android.webkit.SslErrorHandler handler,
                        android.net.http.SslError error) {
                    handler.proceed();
                }

                @Override
                public boolean shouldOverrideUrlLoading(WebView view, String url) {
                    if (!isActivitySafe()) {
                        return false;
                    }
                    String unwrapped = unwrapDirectM3u8(url);
                    if (SourceUtils.isDirectPlayableStream(unwrapped)) {
                        m3u8Url = unwrapped;
                        webViewPlayer.stopLoading();
                        webViewPlayer.setVisibility(View.GONE);
                        releasePlayer();
                        initializePlayer();
                        return true;
                    }
                    return false;
                }
            });

            webViewPlayer.stopLoading();
            if (SourceUtils.requiresIframeWrapper(targetEmbedUrl)) {
                String baseReferer = SourceUtils.getPlayerRefererForUrl(targetEmbedUrl, slug);
                if (baseReferer.isEmpty()) {
                    baseReferer = targetEmbedUrl;
                }
                String iframeHtml = SourceUtils.buildIframeWrapperHtml(targetEmbedUrl);
                webViewPlayer.loadDataWithBaseURL(baseReferer, iframeHtml, "text/html", "utf-8", null);
            } else {
                Map<String, String> extraHeaders = getHeadersForUrl(targetEmbedUrl, slug);
                webViewPlayer.loadUrl(targetEmbedUrl, extraHeaders);
            }
        }
        resetHideControlsTimer();
    }

    public static Map<String, String> getHeadersForUrl(String url) {
        return getHeadersForUrl(url, null);
    }

    public static Map<String, String> getHeadersForUrl(String url, String movieSlug) {
        Map<String, String> headers = new HashMap<>();
        if (SourceUtils.requiresAndroidUserAgentForEmbed(url)) {
            headers.put("User-Agent",
                    "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");
        } else {
            headers.put("User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
        }

        String referer = SourceUtils.getPlayerRefererForUrl(url, movieSlug);
        String origin = SourceUtils.getPlayerOriginForUrl(url, movieSlug);
        if (!referer.isEmpty()) {
            headers.put("Referer", referer);
        }
        if (!origin.isEmpty()) {
            headers.put("Origin", origin);
        } else if (url != null && (url.toLowerCase(Locale.US).contains("streamvsmov")
                || url.toLowerCase(Locale.US).contains("p25.streamvsmov"))) {
            try {
                Uri u = Uri.parse(url);
                String host = u.getHost();
                if (host != null && !host.isEmpty()) {
                    headers.put("Referer", "https://" + host + "/");
                    headers.put("Origin", "https://" + host);
                }
            } catch (Exception ignored) {
            }
        }
        return headers;
    }

    private void initializePlayer() {
        m3u8Url = unwrapDirectM3u8(m3u8Url);
        if (m3u8Url == null || m3u8Url.trim().isEmpty() || SourceUtils.isBrokenPlaceholderUrl(m3u8Url)) {
            if (embedUrl != null && !embedUrl.trim().isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(embedUrl)) {
                setupWebViewPlayer(embedUrl);
                return;
            }
            tryNextSameSourceFallback("Không có đường dẫn phát hợp lệ");
            return;
        }
        if (qualityList != null && currentQualityIndex >= 0 && currentQualityIndex < qualityList.size()) {
            triedQualityIndices.add(currentQualityIndex);
        }

        if (isWebEmbed(m3u8Url)) {
            if (embedUrl == null || embedUrl.trim().isEmpty()) {
                embedUrl = m3u8Url;
            }
            setupWebViewPlayer(m3u8Url);
            return;
        }

        if (webViewPlayer != null) {
            webViewPlayer.stopLoading();
            webViewPlayer.setVisibility(View.GONE);
        }
        if (playerView != null)
            playerView.setVisibility(View.VISIBLE);
        if (pbBuffering != null)
            pbBuffering.setVisibility(View.VISIBLE);
        if (layoutError != null)
            layoutError.setVisibility(View.GONE);

        // Giải phóng cache ảnh Glide để nhường RAM cho bộ giải mã phần cứng trên KitKat
        try {
            Glide.get(getApplicationContext()).clearMemory();
        } catch (Throwable ignored) {
        }

        currentEpisodeMarkedWatched = false;
        cancelAutoNextCountdown();

        DefaultRenderersFactory renderersFactory = new DefaultRenderersFactory(this)
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
                .setEnableDecoderFallback(true);

        trackSelector = new DefaultTrackSelector(this);
        LoadControl loadControl = buildAdaptiveLoadControl();

        player = new ExoPlayer.Builder(this, renderersFactory)
                .setTrackSelector(trackSelector)
                .setLoadControl(loadControl)
                .build();
        player.setWakeMode(C.WAKE_MODE_NETWORK);
        if (currentPlaybackSpeed != 1.0f) {
            player.setPlaybackSpeed(currentPlaybackSpeed);
        }
        AudioAttributes audioAttributes = new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.CONTENT_TYPE_MOVIE)
                .build();
        player.setAudioAttributes(audioAttributes, true);
        playerView.setPlayer(player);

        final String activeStreamUrl = m3u8Url;
        Map<String, String> defaultRequestProperties = getHeadersForUrl(activeStreamUrl, slug);

        DataSource.Factory baseDataSourceFactory = new OkHttpMediaDataSource.Factory(
                ApiClient.getInstance().getStreamingOkHttpClient(),
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
                defaultRequestProperties);

        boolean defaultUseHls = SourceUtils.isHlsStreamUrl(activeStreamUrl);
        boolean retryAsAlternate = activeStreamUrl != null && activeStreamUrl.equals(alternateStreamRetriedForUrl);
        boolean useHls = retryAsAlternate ? !defaultUseHls : defaultUseHls;

        LoadErrorHandlingPolicy loadErrorHandlingPolicy = new DefaultLoadErrorHandlingPolicy(5);
        MediaSource mediaSource;
        Uri uri = Uri.parse(activeStreamUrl);
        if (useHls) {
            DataSource.Factory hlsDataSourceFactory = new PngTsDataSource.Factory(baseDataSourceFactory);
            mediaSource = new HlsMediaSource.Factory(hlsDataSourceFactory)
                    .setAllowChunklessPreparation(true)
                    .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                    .createMediaSource(MediaItem.fromUri(uri));
        } else {
            mediaSource = new ProgressiveMediaSource.Factory(baseDataSourceFactory)
                    .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                    .createMediaSource(MediaItem.fromUri(uri));
        }

        player.setMediaSource(mediaSource);
        player.prepare();

        if (startPosition > 0) {
            player.seekTo(startPosition);
        }

        player.setPlayWhenReady(true);

        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_BUFFERING) {
                    if (pbBuffering != null)
                        pbBuffering.setVisibility(View.VISIBLE);
                } else {
                    if (pbBuffering != null)
                        pbBuffering.setVisibility(View.GONE);
                }

                if (playbackState == Player.STATE_READY) {
                    updatePlayPauseButton(player.isPlaying());
                    if (btnQuality != null && ((qualityList != null && !qualityList.isEmpty())
                            || (m3u8Url != null && m3u8Url.contains(".m3u8")))) {
                        btnQuality.setVisibility(View.VISIBLE);
                    }
                    updateAudioTracksButtonVisibility();
                    if (miniProgressBar != null && controlsOverlay.getVisibility() != View.VISIBLE) {
                        miniProgressBar.setVisibility(View.VISIBLE);
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    markCurrentEpisodeWatchedAsync();
                    if (hasNextEpisode()) {
                        startAutoNextCountdown();
                    }
                }
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                updatePlayPauseButton(isPlaying);
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                if (pbBuffering != null)
                    pbBuffering.setVisibility(View.GONE);

                if (shouldRetryAlternateStreamType(error, activeStreamUrl)) {
                    alternateStreamRetriedForUrl = activeStreamUrl;
                    releasePlayer();
                    initializePlayer();
                    return;
                }

                String friendlyMsg = buildReadablePlaybackErrorMessage(error);
                String detail = "Movie: " + movieName + "\nEpisode: " + episodeName + "\nURL: " + activeStreamUrl;
                if (error != null && error.getCause() != null) {
                    detail += "\n\n" + android.util.Log.getStackTraceString(error.getCause());
                }
                AppErrorLogger.logError(PlayerActivity.this,
                        AppErrorLogger.CATEGORY_PLAYBACK,
                        "ExoPlayer Error" + (error != null ? " (" + error.getErrorCodeName() + ")" : ""),
                        friendlyMsg,
                        detail);

                tryNextSameSourceFallback(friendlyMsg);
            }
        });

        handler.removeCallbacks(updateProgressRunnable);
        handler.post(updateProgressRunnable);
        resetHideControlsTimer();
    }

    private boolean shouldRetryAlternateStreamType(PlaybackException error, String url) {
        if (error == null || url == null || url.equals(alternateStreamRetriedForUrl)) {
            return false;
        }
        Throwable cause = error.getCause();
        if (cause instanceof HttpDataSource.HttpDataSourceException) {
            return false;
        }
        String lower = url.toLowerCase(Locale.US);
        if (lower.contains(".mp4") || lower.contains(".mkv") || lower.contains(".webm")
                || lower.contains(".m3u8")) {
            return false;
        }
        return cause instanceof UnrecognizedInputFormatException
                || error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
                || error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
                || error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED
                || error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED
                || error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED;
    }

    private String buildReadablePlaybackErrorMessage(PlaybackException error) {
        if (error == null) {
            return "Không phát được luồng video từ nguồn đã chọn";
        }
        Throwable cause = error.getCause();
        if (cause instanceof HttpDataSource.InvalidResponseCodeException) {
            int code = ((HttpDataSource.InvalidResponseCodeException) cause).responseCode;
            return "Máy chủ video từ chối (HTTP " + code + ")";
        }
        if (error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT) {
            return "Hết thời gian kết nối máy chủ video";
        }
        if (error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED) {
            return "Không kết nối được máy chủ video (DNS/mạng)";
        }
        if (error.errorCode == PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED) {
            return "Luồng HTTP không được phép trên thiết bị";
        }
        if (error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
                || error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED) {
            return "Thiết bị không hỗ trợ giải mã độ phân giải này";
        }
        if (cause instanceof UnrecognizedInputFormatException
                || error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED) {
            return "Định dạng luồng video không được hỗ trợ";
        }
        return error.getMessage() != null ? error.getMessage() : "Không phát được luồng video từ nguồn đã chọn";
    }

    private void tryNextSameSourceFallback(String errorMsg) {
        if (!isActivitySafe()) {
            return;
        }
        // 1. Thử các chất lượng khác cùng tập trong nguồn hiện tại (ưu tiên link phát trực tiếp)
        if (qualityList != null && qualityList.size() > 1) {
            int nextDirectIdx = -1;
            int nextEmbedIdx = -1;
            for (int i = 0; i < qualityList.size(); i++) {
                if (triedQualityIndices.contains(i)) {
                    continue;
                }
                VideoQuality candidate = qualityList.get(i);
                if (candidate == null) {
                    continue;
                }
                String url = candidate.getUrl();
                String checkUrl = candidate.getCheckUrl();
                if (url != null && SourceUtils.isDirectPlayableStream(url)) {
                    nextDirectIdx = i;
                    break;
                }
                boolean hasValidUrl = url != null && !url.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(url);
                boolean hasCheckUrl = checkUrl != null && !checkUrl.isEmpty()
                        && !SourceUtils.isBrokenPlaceholderUrl(checkUrl);
                if (nextEmbedIdx < 0 && (hasValidUrl || hasCheckUrl)) {
                    nextEmbedIdx = i;
                }
            }
            int nextQuality = nextDirectIdx >= 0 ? nextDirectIdx : nextEmbedIdx;
            if (nextQuality >= 0) {
                triedQualityIndices.add(nextQuality);
                VideoQuality chosen = qualityList.get(nextQuality);
                Toast.makeText(this,
                        "Đang tự động chuyển sang chất lượng " + chosen.getName() + "...",
                        Toast.LENGTH_SHORT).show();
                switchToQuality(nextQuality);
                return;
            }
        }

        // 2. Thử server dự phòng khác CÙNG NHÓM ÂM THANH trong phim đang xem (không nhảy chéo web khác)
        int nextSameAudioSrv = findNextSameAudioServerIndex();
        if (nextSameAudioSrv >= 0) {
            Toast.makeText(this,
                    "Đang chuyển sang server dự phòng: " + serverList.get(nextSameAudioSrv).getServerName(),
                    Toast.LENGTH_SHORT).show();
            switchServerAudio(nextSameAudioSrv, true);
            return;
        }

        // 3. Mở trang nhúng gốc của tập nếu khác m3u8Url đã thử, ngược lại báo lỗi rõ ràng
        if (embedUrl != null && !embedUrl.trim().isEmpty()
                && !embedUrl.equals(m3u8Url)
                && !SourceUtils.isBrokenPlaceholderUrl(embedUrl)) {
            String target = embedUrl;
            embedUrl = "";
            releasePlayer();
            setupWebViewPlayer(target);
            return;
        }

        String displayMsg = (errorMsg != null && !errorMsg.trim().isEmpty())
                ? errorMsg
                : "Nguồn phát này hiện không khả dụng. Vui lòng thử lại hoặc đổi server/tập.";
        showError(displayMsg);
    }

    private int findNextSameAudioServerIndex() {
        if (serverList == null || serverList.size() <= 1 || currentServerIndex < 0
                || currentServerIndex >= serverList.size()) {
            return -1;
        }
        String currentName = serverList.get(currentServerIndex) != null
                ? serverList.get(currentServerIndex).getServerName()
                : "";
        int fallbackIdx = -1;
        for (int i = 0; i < serverList.size(); i++) {
            if (triedServerIndices.contains(i)) {
                continue;
            }
            Episode cand = serverList.get(i);
            if (cand == null || cand.getServerData() == null || cand.getServerData().isEmpty()) {
                continue;
            }
            if (!SourceUtils.isSameAudioCategory(currentName, cand.getServerName())) {
                continue;
            }
            if (SourceUtils.findMatchingEpisode(cand.getServerData(), episodeName, episodeSlug) == null) {
                continue;
            }
            if (!SourceUtils.isLikelyDeadServer(cand)) {
                return i;
            }
            if (fallbackIdx < 0) {
                fallbackIdx = i;
            }
        }
        return fallbackIdx;
    }

    private boolean isActivitySafe() {
        return !isFinishing() && !isDestroyed();
    }

    private void togglePlayPause() {
        if (player == null)
            return;
        if (player.isPlaying()) {
            player.pause();
        } else {
            player.play();
        }
        updatePlayPauseButton(player.isPlaying());
        resetHideControlsTimer();
    }

    private void updatePlayPauseButton(boolean isPlaying) {
        if (btnPlayPause != null) {
            if (isPlaying) {
                btnPlayPause.setImageDrawable(AppCompatResources.getDrawable(this, R.drawable.ic_pause));
            } else {
                btnPlayPause.setImageDrawable(AppCompatResources.getDrawable(this, R.drawable.ic_play));
            }
        }
    }

    private void toggleAspectRatio() {
        if (playerView == null)
            return;
        resizeModeIndex = (resizeModeIndex + 1) % RESIZE_MODES.length;
        playerView.setResizeMode(RESIZE_MODES[resizeModeIndex]);
        Toast.makeText(this, RESIZE_NAMES[resizeModeIndex], Toast.LENGTH_SHORT).show();
        resetHideControlsTimer();
    }

    private void setupServerAudioButton() {
        if (btnServerAudio == null)
            return;

        if (serverList != null && serverList.size() > 1) {
            btnServerAudio.setVisibility(View.VISIBLE);
            updateServerAudioButtonText();
            btnServerAudio.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showServerAudioDialog();
                }
            });
        } else {
            btnServerAudio.setVisibility(View.GONE);
        }
    }

    private void updateServerAudioButtonText() {
        if (btnServerAudio == null)
            return;
        if (serverList != null && currentServerIndex >= 0 && currentServerIndex < serverList.size()) {
            String name = serverList.get(currentServerIndex).getServerName();
            String lower = name.toLowerCase();
            if (lower.contains("thuyết minh") || lower.contains("thuyet minh")) {
                btnServerAudio.setText("🎙️ Thuyết minh");
            } else if (lower.contains("lồng tiếng") || lower.contains("long tieng")) {
                btnServerAudio.setText("🔊 Lồng tiếng");
            } else if (lower.contains("vietsub")) {
                btnServerAudio.setText("📝 Vietsub");
            } else {
                btnServerAudio.setText("🎬 " + name);
            }
        }
    }

    private void showServerAudioDialog() {
        if (!isActivitySafe() || serverList == null || serverList.isEmpty())
            return;
        final String[] serverNames = new String[serverList.size()];
        for (int i = 0; i < serverList.size(); i++) {
            String name = serverList.get(i).getServerName();
            String trimmed = name.trim();
            char first = trimmed.isEmpty() ? '\0' : trimmed.charAt(0);
            if (!trimmed.isEmpty() && (Character.isHighSurrogate(first) || (first >= 0x2600 && first <= 0x27BF))) {
                serverNames[i] = trimmed;
            } else {
                String lower = trimmed.toLowerCase();
                if (lower.contains("thuyết minh") || lower.contains("thuyet minh")) {
                    serverNames[i] = "🎙️ " + trimmed;
                } else if (lower.contains("lồng tiếng") || lower.contains("long tieng")) {
                    serverNames[i] = "🔊 " + trimmed;
                } else if (lower.contains("vietsub")) {
                    serverNames[i] = "📝 " + trimmed;
                } else {
                    serverNames[i] = "🎬 " + trimmed;
                }
            }
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Chọn Nguồn Âm Thanh / Server");
        builder.setSingleChoiceItems(serverNames, currentServerIndex, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                dialog.dismiss();
                if (which != currentServerIndex) {
                    switchServerAudio(which);
                }
            }
        });
        builder.setNegativeButton("Đóng", null);
        builder.show();
    }

    private void switchServerAudio(int newServerIndex) {
        switchServerAudio(newServerIndex, false);
    }

    private void switchServerAudio(int newServerIndex, boolean preserveTried) {
        if (serverList == null || newServerIndex < 0 || newServerIndex >= serverList.size())
            return;
        currentServerIndex = newServerIndex;
        updateServerAudioButtonText();

        Episode targetServer = serverList.get(newServerIndex);
        if (targetServer == null || targetServer.getServerData() == null || targetServer.getServerData().isEmpty())
            return;

        List<EpisodeItem> newEpisodes = targetServer.getServerData();
        episodeList = newEpisodes;
        updateEpisodeButtonsVisibility();

        // Đối chiếu chính xác theo số tập trước khi so chuỗi slug/tên để không nhảy về Tập 1
        int targetEpNum = SourceUtils.extractEpisodeNumber(episodeName, episodeSlug);
        int matchingIndex = -1;
        if (targetEpNum > 0) {
            for (int i = 0; i < newEpisodes.size(); i++) {
                EpisodeItem item = newEpisodes.get(i);
                if (item != null && SourceUtils.extractEpisodeNumber(item.getName(), item.getSlug()) == targetEpNum) {
                    matchingIndex = i;
                    break;
                }
            }
        }
        if (matchingIndex < 0 && episodeSlug != null) {
            for (int i = 0; i < newEpisodes.size(); i++) {
                EpisodeItem item = newEpisodes.get(i);
                if (item != null && episodeSlug.equalsIgnoreCase(item.getSlug())) {
                    matchingIndex = i;
                    break;
                }
            }
        }
        if (matchingIndex < 0 && episodeName != null) {
            for (int i = 0; i < newEpisodes.size(); i++) {
                EpisodeItem item = newEpisodes.get(i);
                if (item != null && episodeName.equalsIgnoreCase(item.getName())) {
                    matchingIndex = i;
                    break;
                }
            }
        }
        if (matchingIndex < 0) {
            matchingIndex = 0;
        }

        long currentPos = player != null ? player.getCurrentPosition() : 0;
        if (!preserveTried) {
            Toast.makeText(this, "Đã chuyển sang: " + targetServer.getServerName(), Toast.LENGTH_SHORT).show();
        }
        preserveTriedServers = preserveTried;
        playEpisodeAtIndex(matchingIndex, currentPos);
    }

    private void setupQualityButton() {
        if (btnQuality == null)
            return;

        if (qualityList != null && !qualityList.isEmpty()) {
            btnQuality.setVisibility(View.VISIBLE);
            updateQualityButtonText();
            btnQuality.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showQualityDialog();
                }
            });
            return;
        }

        btnQuality.setVisibility(View.GONE);
        btnQuality.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showExoTrackQualityDialog();
            }
        });
    }

    private void updateQualityButtonText() {
        if (btnQuality == null)
            return;
        if (qualityList != null && currentQualityIndex >= 0 && currentQualityIndex < qualityList.size()) {
            String qName = qualityList.get(currentQualityIndex).getName();
            btnQuality.setText("⚙️ " + qName);
        } else {
            btnQuality.setText("⚙️ Chất lượng");
        }
    }

    private void showQualityDialog() {
        if (!isActivitySafe())
            return;
        if (qualityList == null || qualityList.isEmpty()) {
            showExoTrackQualityDialog();
            return;
        }

        final String[] items = new String[qualityList.size()];
        for (int i = 0; i < qualityList.size(); i++) {
            VideoQuality q = qualityList.get(i);
            String name = q.getName();
            String upper = name.toUpperCase();
            if (upper.equals("4K")) {
                items[i] = "🌟 4K (Ultra HD)";
            } else if (upper.equals("2K")) {
                items[i] = "💎 2K (Quad HD)";
            } else if (upper.equals("1080+")) {
                items[i] = "📺 1080+ (Full HD+)";
            } else if (upper.equals("1080")) {
                items[i] = "📺 1080 (Full HD)";
            } else if (upper.equals("HD") || upper.equals("720")) {
                items[i] = "⚡ HD (720p)";
            } else {
                items[i] = "🎬 " + name;
            }
        }

        new AlertDialog.Builder(this)
                .setTitle("Chọn chất lượng video")
                .setSingleChoiceItems(items, currentQualityIndex, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        if (which != currentQualityIndex) {
                            switchToQuality(which);
                        }
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void switchToQuality(final int newIndex) {
        if (qualityList == null || newIndex < 0 || newIndex >= qualityList.size())
            return;
        currentQualityIndex = newIndex;
        updateQualityButtonText();

        final VideoQuality chosen = qualityList.get(newIndex);
        if (player != null) {
            startPosition = player.getCurrentPosition();
        }

        triedQualityIndices.add(newIndex);

        if (chosen.isResolved() && !chosen.getUrl().isEmpty()
                && !SourceUtils.isBrokenPlaceholderUrl(chosen.getUrl())) {
            m3u8Url = chosen.getUrl();
            Toast.makeText(this, "Chất lượng: " + chosen.getName(), Toast.LENGTH_SHORT).show();
            releasePlayer();
            initializePlayer();
            return;
        }

        final String checkUrl = chosen.getCheckUrl();
        if (checkUrl == null || checkUrl.trim().isEmpty()) {
            tryNextSameSourceFallback("Chất lượng " + chosen.getName() + " không khả dụng");
            return;
        }

        if (pbBuffering != null)
            pbBuffering.setVisibility(View.VISIBLE);
        Toast.makeText(this, "Đang kết nối chất lượng " + chosen.getName() + "...", Toast.LENGTH_SHORT).show();
        final int gen = ++playbackGeneration;

        ApiClient.ApiCallback<String> resolveCallback = new ApiClient.ApiCallback<String>() {
            @Override
            public void onSuccess(String resolvedUrl) {
                if (!isActivitySafe() || gen != playbackGeneration)
                    return;
                if (pbBuffering != null)
                    pbBuffering.setVisibility(View.GONE);
                if (SourceUtils.isDirectPlayableStream(resolvedUrl)) {
                    chosen.setUrl(resolvedUrl);
                    chosen.setResolved(true);
                    m3u8Url = resolvedUrl;
                    releasePlayer();
                    initializePlayer();
                } else if (!SourceUtils.isBrokenPlaceholderUrl(resolvedUrl)) {
                    embedUrl = resolvedUrl;
                    releasePlayer();
                    setupWebViewPlayer(resolvedUrl);
                } else {
                    tryNextSameSourceFallback("Chất lượng " + chosen.getName() + " bị hỏng");
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe() || gen != playbackGeneration)
                    return;
                if (pbBuffering != null)
                    pbBuffering.setVisibility(View.GONE);
                // Không gán trang HTML checkUrl vào m3u8Url của ExoPlayer
                if (SourceUtils.isDirectPlayableStream(checkUrl)) {
                    chosen.setUrl(checkUrl);
                    chosen.setResolved(true);
                    m3u8Url = checkUrl;
                    releasePlayer();
                    initializePlayer();
                } else {
                    tryNextSameSourceFallback("Lỗi giải mã " + chosen.getName() + ": " + errorMessage);
                }
            }
        };

        String hhtmTarget = HHTMClient.isManagedWatchUrl(checkUrl)
                ? checkUrl
                : (HHTMClient.isManagedWatchUrl(episodeSlug) ? episodeSlug : slug);
        HHTMClient targetHhtm = HHTMClient.forSlugOrUrl(hhtmTarget);
        if (HHTMClient.isManagedWatchUrl(checkUrl)) {
            targetHhtm.resolveStreamUrl(checkUrl, resolveCallback);
        } else {
            targetHhtm.fetchAndDecodePlainM3U8(checkUrl, resolveCallback);
        }
    }

    private void showExoTrackQualityDialog() {
        if (!isActivitySafe() || player == null)
            return;
        final String[] options = {
                "🔄 Tự động (Khuyên dùng)",
                "🌟 Siêu nét (Full HD 1080p)",
                "📺 Nét cao (HD 720p)",
                "⚡ Tiết kiệm dữ liệu (480p)"
        };

        new AlertDialog.Builder(this)
                .setTitle("Chọn chất lượng phát")
                .setItems(options, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (player == null)
                            return;
                        if (which == 0) {
                            player.setTrackSelectionParameters(
                                    player.getTrackSelectionParameters().buildUpon().clearVideoSizeConstraints()
                                            .build());
                            btnQuality.setText("⚙️ Tự động");
                            Toast.makeText(PlayerActivity.this, "Đã chọn: Tự động", Toast.LENGTH_SHORT).show();
                        } else if (which == 1) {
                            player.setTrackSelectionParameters(
                                    player.getTrackSelectionParameters().buildUpon()
                                            .setMaxVideoSize(1920, 1080)
                                            .setMinVideoSize(1280, 720)
                                            .build());
                            btnQuality.setText("⚙️ 1080p");
                            Toast.makeText(PlayerActivity.this, "Đã chọn: 1080p", Toast.LENGTH_SHORT).show();
                        } else if (which == 2) {
                            player.setTrackSelectionParameters(
                                    player.getTrackSelectionParameters().buildUpon()
                                            .setMaxVideoSize(1280, 720)
                                            .setMinVideoSize(854, 480)
                                            .build());
                            btnQuality.setText("⚙️ 720p");
                            Toast.makeText(PlayerActivity.this, "Đã chọn: 720p", Toast.LENGTH_SHORT).show();
                        } else if (which == 3) {
                            player.setTrackSelectionParameters(
                                    player.getTrackSelectionParameters().buildUpon()
                                            .setMaxVideoSize(854, 480)
                                            .setMinVideoSize(0, 0)
                                            .build());
                            btnQuality.setText("⚙️ 480p");
                            Toast.makeText(PlayerActivity.this, "Đã chọn: 480p", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void showEpisodePickerDialog() {
        if (!isActivitySafe())
            return;
        if (episodeList == null || episodeList.isEmpty()) {
            Toast.makeText(this, "Không có danh sách tập phim", Toast.LENGTH_SHORT).show();
            return;
        }

        if (episodeList.size() > 50) {
            showLargeEpisodePickerDialog();
            return;
        }

        showNormalEpisodePickerDialog(0, episodeList.size() - 1);
    }

    private void showLargeEpisodePickerDialog() {
        if (!isActivitySafe() || episodeList == null || episodeList.isEmpty())
            return;
        final int chunkSize = 50;
        final int total = episodeList.size();
        final int numRanges = (total + chunkSize - 1) / chunkSize;
        final String[] rangeLabels = new String[numRanges];

        int currentPlayingRange = 0;
        for (int r = 0; r < numRanges; r++) {
            int start = r * chunkSize;
            int end = Math.min(start + chunkSize - 1, total - 1);
            rangeLabels[r] = "Tập " + (start + 1) + " - " + (end + 1);

            if (episodeSlug != null) {
                for (int i = start; i <= end; i++) {
                    if (episodeSlug.equalsIgnoreCase(episodeList.get(i).getSlug())) {
                        currentPlayingRange = r;
                        rangeLabels[r] += " (Đang phát)";
                        break;
                    }
                }
            }
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Chọn phân đoạn tập (" + total + " tập)");
        builder.setSingleChoiceItems(rangeLabels, currentPlayingRange, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                dialog.dismiss();
                int start = which * chunkSize;
                int end = Math.min(start + chunkSize - 1, total - 1);
                showNormalEpisodePickerDialog(start, end);
            }
        });
        builder.setNegativeButton("Đóng", null);
        builder.show();
    }

    private void showNormalEpisodePickerDialog(final int startIndex, final int endIndex) {
        if (!isActivitySafe() || episodeList == null || startIndex < 0 || endIndex >= episodeList.size()
                || endIndex < startIndex) {
            return;
        }
        int count = endIndex - startIndex + 1;
        final String[] episodeNames = new String[count];
        int activeChoice = -1;

        for (int i = 0; i < count; i++) {
            int actualIndex = startIndex + i;
            EpisodeItem item = episodeList.get(actualIndex);
            String name = item.getName();
            if (episodeSlug != null && episodeSlug.equalsIgnoreCase(item.getSlug())) {
                activeChoice = i;
                episodeNames[i] = "▶ " + name + " (Đang xem)";
            } else if (episodeName != null && episodeName.equalsIgnoreCase(item.getName())) {
                activeChoice = i;
                episodeNames[i] = "▶ " + name + " (Đang xem)";
            } else {
                episodeNames[i] = name;
            }
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Chọn tập phim (Tập " + (startIndex + 1) + " - " + (endIndex + 1) + ")");
        builder.setSingleChoiceItems(episodeNames, activeChoice, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                dialog.dismiss();
                playEpisodeAtIndex(startIndex + which);
            }
        });
        builder.setNegativeButton("Đóng", null);
        builder.show();
    }

    private int findCurrentEpisodeIndex() {
        if (episodeList == null || episodeList.isEmpty())
            return -1;
        if (episodeSlug != null && !episodeSlug.isEmpty()) {
            for (int i = 0; i < episodeList.size(); i++) {
                if (episodeSlug.equalsIgnoreCase(episodeList.get(i).getSlug())) {
                    return i;
                }
            }
        }
        if (episodeName != null && !episodeName.isEmpty()) {
            for (int i = 0; i < episodeList.size(); i++) {
                if (episodeName.equalsIgnoreCase(episodeList.get(i).getName())) {
                    return i;
                }
            }
        }
        return -1;
    }

    private boolean hasNextEpisode() {
        int cur = findCurrentEpisodeIndex();
        return cur >= 0 && cur + 1 < episodeList.size();
    }

    private void playNextEpisode() {
        if (episodeList == null || episodeList.isEmpty()) {
            Toast.makeText(this, "Không có danh sách tập phim", Toast.LENGTH_SHORT).show();
            return;
        }
        int cur = findCurrentEpisodeIndex();
        int nextIndex = cur >= 0 ? cur + 1 : -1;

        if (nextIndex >= 0 && nextIndex < episodeList.size()) {
            playEpisodeAtIndex(nextIndex);
        } else {
            Toast.makeText(this, "Đã là tập phim cuối cùng", Toast.LENGTH_SHORT).show();
        }
    }

    private ApiClient.ApiCallback<List<VideoQuality>> createPlayerQualitiesCallback(
            final long preservePosition, final int gen) {
        return new ApiClient.ApiCallback<List<VideoQuality>>() {
            @Override
            public void onSuccess(List<VideoQuality> qualities) {
                if (!isActivitySafe() || gen != playbackGeneration)
                    return;
                if (pbBuffering != null)
                    pbBuffering.setVisibility(View.GONE);
                if (qualities != null && !qualities.isEmpty()) {
                    qualityList = qualities;
                    triedQualityIndices.clear();
                    currentQualityIndex = SourceUtils.selectPreferredQualityIndex(qualities);
                    triedQualityIndices.add(currentQualityIndex);
                    startPosition = preservePosition;
                    m3u8Url = qualities.get(currentQualityIndex).getUrl();
                    if (m3u8Url != null && !m3u8Url.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(m3u8Url)) {
                        setupQualityButton();
                        releasePlayer();
                        initializePlayer();
                    } else {
                        tryNextSameSourceFallback("Không có luồng phát khả dụng cho tập này");
                    }
                } else {
                    tryNextSameSourceFallback("Không có chất lượng phát khả dụng");
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe() || gen != playbackGeneration)
                    return;
                if (pbBuffering != null)
                    pbBuffering.setVisibility(View.GONE);
                tryNextSameSourceFallback(errorMessage);
            }
        };
    }

    private void playEpisodeAtIndex(int index) {
        playEpisodeAtIndex(index, 0);
    }

    private void playEpisodeAtIndex(int index, final long preservePosition) {
        if (episodeList == null || index < 0 || index >= episodeList.size())
            return;

        final EpisodeItem targetEpisode = episodeList.get(index);
        if (targetEpisode == null)
            return;

        final int gen = ++playbackGeneration;
        if (!preserveTriedServers) {
            triedServerIndices.clear();
        }
        preserveTriedServers = false;
        triedServerIndices.add(currentServerIndex);
        triedQualityIndices.clear();
        alternateStreamRetriedForUrl = null;
        this.episodeName = targetEpisode.getName();
        this.episodeSlug = targetEpisode.getSlug();
        this.embedUrl = targetEpisode.getLinkEmbed();
        this.startPosition = preservePosition;
        this.qualityList = null;
        this.currentQualityIndex = 0;
        setupQualityButton();

        String safeEpName = this.episodeName != null ? this.episodeName : "";
        if (serverList != null && serverList.size() > 1 && currentServerIndex >= 0
                && currentServerIndex < serverList.size()) {
            String srvName = serverList.get(currentServerIndex).getServerName();
            if (tvPlayerEpisode != null) {
                tvPlayerEpisode.setText(
                        safeEpName + (srvName != null && !srvName.isEmpty() ? " • " + srvName : ""));
            }
        } else if (tvPlayerEpisode != null) {
            tvPlayerEpisode.setText(safeEpName);
        }
        updateNextButtonVisibility();

        // 0. Ưu tiên phát trực tiếp link M3U8/MP4 tốc độ cao nếu đã có sẵn
        String preloadedM3u8 = unwrapDirectM3u8(targetEpisode.getLinkM3u8());
        if (SourceUtils.isDirectPlayableStream(preloadedM3u8)) {
            m3u8Url = preloadedM3u8;
            saveWatchPositionAsync(preservePosition, 0);
            releasePlayer();
            initializePlayer();
            return;
        }

        // 1. Nguồn HHTM / HH3DHay / YanHH3D.you
        if (HHTMClient.isManagedSlug(slug)) {
            if (pbBuffering != null)
                pbBuffering.setVisibility(View.VISIBLE);
            HHTMClient.forSlugOrUrl(slug).resolveStreamQualities(targetEpisode.getSlug(),
                    createPlayerQualitiesCallback(preservePosition, gen));
            return;
        }

        // 2. Nguồn YanHH3D (hỗ trợ tập đã chuyển sang YanHH3D.you / HHTM)
        if (slug != null && slug.startsWith(YanHH3DClient.PREFIX_SLUG)) {
            if (HHTMClient.isManagedWatchUrl(targetEpisode.getSlug())) {
                if (pbBuffering != null)
                    pbBuffering.setVisibility(View.VISIBLE);
                HHTMClient.forSlugOrUrl(targetEpisode.getSlug()).resolveStreamQualities(targetEpisode.getSlug(),
                        createPlayerQualitiesCallback(preservePosition, gen));
                return;
            }
            if (pbBuffering != null)
                pbBuffering.setVisibility(View.VISIBLE);
            int postId = 0;
            try {
                String fn = targetEpisode.getFilename();
                if (fn != null && fn.contains(":")) {
                    postId = Integer.parseInt(fn.split(":")[0]);
                } else if (fn != null) {
                    postId = Integer.parseInt(fn);
                }
            } catch (Exception ignored) {
            }

            String movieTitle = movieName != null ? movieName : "";
            YanHH3DClient.getInstance().resolveStreamQualities(movieTitle, postId, targetEpisode.getSlug(),
                    targetEpisode.getName(), targetEpisode.getSlug(),
                    createPlayerQualitiesCallback(preservePosition, gen));
            return;
        }

        // 3. Nguồn PhimChill
        if (slug != null && slug.startsWith(PhimChillClient.PREFIX_SLUG)) {
            if (pbBuffering != null)
                pbBuffering.setVisibility(View.VISIBLE);
            PhimChillClient.getInstance().resolveStreamUrl(targetEpisode,
                    new ApiClient.ApiCallback<String>() {
                        @Override
                        public void onSuccess(String streamUrl) {
                            if (!isActivitySafe() || gen != playbackGeneration)
                                return;
                            if (pbBuffering != null)
                                pbBuffering.setVisibility(View.GONE);
                            startPosition = preservePosition;
                            m3u8Url = unwrapDirectM3u8(streamUrl);
                            releasePlayer();
                            initializePlayer();
                        }

                        @Override
                        public void onError(String errorMessage) {
                            if (!isActivitySafe() || gen != playbackGeneration)
                                return;
                            if (pbBuffering != null)
                                pbBuffering.setVisibility(View.GONE);
                            tryNextSameSourceFallback("PhimChill: " + errorMessage);
                        }
                    });
            return;
        }

        // 4. Nguồn PhimMoi
        if (slug != null && slug.startsWith(PhimMoiClient.PREFIX_SLUG)) {
            if (pbBuffering != null)
                pbBuffering.setVisibility(View.VISIBLE);
            PhimMoiClient.getInstance().resolveStreamUrl(targetEpisode, new ApiClient.ApiCallback<String>() {
                @Override
                public void onSuccess(String streamUrl) {
                    if (!isActivitySafe() || gen != playbackGeneration)
                        return;
                    if (pbBuffering != null)
                        pbBuffering.setVisibility(View.GONE);
                    startPosition = preservePosition;
                    m3u8Url = unwrapDirectM3u8(streamUrl);
                    releasePlayer();
                    initializePlayer();
                }

                @Override
                public void onError(String errorMessage) {
                    if (!isActivitySafe() || gen != playbackGeneration)
                        return;
                    if (pbBuffering != null)
                        pbBuffering.setVisibility(View.GONE);
                    String fallbackEmbed = unwrapDirectM3u8(targetEpisode.getLinkEmbed());
                    if (!fallbackEmbed.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(fallbackEmbed)) {
                        embedUrl = fallbackEmbed;
                        m3u8Url = "";
                        releasePlayer();
                        setupWebViewPlayer(fallbackEmbed);
                    } else {
                        tryNextSameSourceFallback("PhimMoi: " + errorMessage);
                    }
                }
            });
            return;
        }

        // 5. Nguồn TVHay
        if (slug != null && slug.startsWith(TVHayClient.PREFIX_SLUG)) {
            if (pbBuffering != null)
                pbBuffering.setVisibility(View.VISIBLE);
            TVHayClient.getInstance().resolveStreamUrl(targetEpisode, new ApiClient.ApiCallback<String>() {
                @Override
                public void onSuccess(String streamUrl) {
                    if (!isActivitySafe() || gen != playbackGeneration)
                        return;
                    if (pbBuffering != null)
                        pbBuffering.setVisibility(View.GONE);
                    startPosition = preservePosition;
                    m3u8Url = unwrapDirectM3u8(streamUrl);
                    releasePlayer();
                    initializePlayer();
                }

                @Override
                public void onError(String errorMessage) {
                    if (!isActivitySafe() || gen != playbackGeneration)
                        return;
                    if (pbBuffering != null)
                        pbBuffering.setVisibility(View.GONE);
                    String fallbackEmbed = unwrapDirectM3u8(targetEpisode.getLinkEmbed());
                    if (!fallbackEmbed.isEmpty() && !SourceUtils.isBrokenPlaceholderUrl(fallbackEmbed)) {
                        embedUrl = fallbackEmbed;
                        m3u8Url = "";
                        releasePlayer();
                        setupWebViewPlayer(fallbackEmbed);
                    } else {
                        tryNextSameSourceFallback("TVHay: " + errorMessage);
                    }
                }
            });
            return;
        }

        // 6. Nguồn HHKungFu / Hoạt Hình 3D (hoathinh3d.ee)
        if (HHKungFuClient.isManagedSlug(slug)) {
            if (pbBuffering != null)
                pbBuffering.setVisibility(View.VISIBLE);
            String title = movieName != null ? movieName : "";
            HHKungFuClient.forSlug(slug).resolveStreamQualities(title, targetEpisode,
                    createPlayerQualitiesCallback(preservePosition, gen));
            return;
        }

        // 6b. Nguồn Tu Tiên TV (tutien.com.vn)
        if (slug != null && slug.startsWith(TuTienClient.PREFIX_SLUG)) {
            if (pbBuffering != null)
                pbBuffering.setVisibility(View.VISIBLE);
            TuTienClient.getInstance().resolveStreamQualities(targetEpisode,
                    createPlayerQualitiesCallback(preservePosition, gen));
            return;
        }

        // 6c. Nguồn Trạm HH3D (tramhh3d.biz)
        if (slug != null && slug.startsWith(TramHH3DClient.PREFIX_SLUG)) {
            if (pbBuffering != null)
                pbBuffering.setVisibility(View.VISIBLE);
            TramHH3DClient.getInstance().resolveStreamQualities(targetEpisode,
                    createPlayerQualitiesCallback(preservePosition, gen));
            return;
        }

        // 7. Nguồn PhimAPI / KKPhim / Nguồn C mặc định
        final String unwrappedEmbed = unwrapDirectM3u8(targetEpisode.getLinkEmbed());
        if (SourceUtils.isDirectPlayableStream(unwrappedEmbed)) {
            m3u8Url = unwrappedEmbed;
            releasePlayer();
            initializePlayer();
        } else if (unwrappedEmbed != null && !unwrappedEmbed.isEmpty()
                && unwrappedEmbed.contains("streamvsmov")) {
            if (pbBuffering != null)
                pbBuffering.setVisibility(View.VISIBLE);
            PhimMoiClient.getInstance().resolveStreamUrl(targetEpisode, new ApiClient.ApiCallback<String>() {
                @Override
                public void onSuccess(String streamUrl) {
                    if (!isActivitySafe() || gen != playbackGeneration)
                        return;
                    if (pbBuffering != null)
                        pbBuffering.setVisibility(View.GONE);
                    startPosition = preservePosition;
                    m3u8Url = unwrapDirectM3u8(streamUrl);
                    releasePlayer();
                    initializePlayer();
                }

                @Override
                public void onError(String errorMessage) {
                    if (!isActivitySafe() || gen != playbackGeneration)
                        return;
                    if (pbBuffering != null)
                        pbBuffering.setVisibility(View.GONE);
                    embedUrl = unwrappedEmbed;
                    m3u8Url = "";
                    releasePlayer();
                    setupWebViewPlayer(unwrappedEmbed);
                }
            });
        } else if (unwrappedEmbed != null && !unwrappedEmbed.isEmpty()
                && !SourceUtils.isBrokenPlaceholderUrl(unwrappedEmbed)) {
            embedUrl = unwrappedEmbed;
            m3u8Url = "";
            releasePlayer();
            setupWebViewPlayer(unwrappedEmbed);
        } else {
            tryNextSameSourceFallback("Tập phim không có đường dẫn phát hợp lệ");
        }
    }

    private void toggleControls() {
        if (controlsOverlay.getVisibility() == View.VISIBLE) {
            hideControls();
        } else {
            showControls();
        }
    }

    private void showControls() {
        if (layoutError != null && layoutError.getVisibility() == View.VISIBLE) {
            return;
        }
        controlsOverlay.setVisibility(View.VISIBLE);
        if (miniProgressBar != null) {
            miniProgressBar.setVisibility(View.GONE);
        }
        if (btnPlayPause != null) {
            btnPlayPause.requestFocus();
        }
        resetHideControlsTimer();
        hideSystemUi();
    }

    private void hideControls() {
        controlsOverlay.setVisibility(View.GONE);
        if (miniProgressBar != null && player != null && player.getPlaybackState() != Player.STATE_IDLE) {
            miniProgressBar.setVisibility(View.VISIBLE);
        }
        hideSystemUi();
    }

    private void resetHideControlsTimer() {
        handler.removeCallbacks(hideControlsRunnable);
        handler.postDelayed(hideControlsRunnable, 4000);
    }

    private void hideSystemUi() {
        View decorView = getWindow().getDecorView();
        decorView.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private void saveWatchPositionAsync(final long positionMs, final long durationMs) {
        saveWatchPositionAsync(positionMs, durationMs, false);
    }

    private void saveWatchPositionAsync(final long positionMs, final long durationMs, final boolean flushCloudNow) {
        if (slug == null || slug.trim().isEmpty())
            return;
        // Chỉ lưu URL stream trực tiếp vào lịch sử, tránh lưu trang web embed
        final String safeStreamUrl = SourceUtils.isDirectPlayableStream(m3u8Url) ? m3u8Url : "";
        final WatchHistoryItem item = new WatchHistoryItem(
                slug, movieName, posterUrl,
                episodeName, episodeSlug, safeStreamUrl,
                Math.max(0L, positionMs), Math.max(0L, durationMs));
        if (dbExecutor != null && !dbExecutor.isShutdown()) {
            dbExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        dbHelper.saveHistory(item);
                        CloudSyncManager syncManager = CloudSyncManager.getInstance(PlayerActivity.this);
                        syncManager.notifyHistorySavedLocally(slug);
                        if (flushCloudNow) {
                            syncManager.flushSyncNowAsync();
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        }
    }

    private void showError(String msg) {
        if (!isActivitySafe()) {
            return;
        }
        AppErrorLogger.logError(this,
                AppErrorLogger.CATEGORY_PLAYBACK,
                "Player UI Error",
                msg != null ? msg : "Lỗi phát video",
                "URL: " + m3u8Url);
        if (pbBuffering != null)
            pbBuffering.setVisibility(View.GONE);
        if (controlsOverlay != null)
            controlsOverlay.setVisibility(View.GONE);
        if (layoutError != null) {
            layoutError.setVisibility(View.VISIBLE);
            if (tvErrorMessage != null) {
                tvErrorMessage.setText(msg != null ? msg : "Lỗi phát video");
            }
            if (btnFallbackAuto != null) {
                btnFallbackAuto.setVisibility(serverList != null && serverList.size() > 1 ? View.VISIBLE : View.GONE);
            }
            if (btnRetry != null)
                btnRetry.requestFocus();
        }
    }

    private void releasePlayer() {
        cancelAutoNextCountdown();
        handler.removeCallbacks(commitRemoteDigitsRunnable);
        if (player != null) {
            try {
                player.stop();
                player.release();
            } catch (Throwable ignored) {
            }
            player = null;
        }
        trackSelector = null;
    }

    private LoadControl buildAdaptiveLoadControl() {
        boolean isLowRam = Build.VERSION.SDK_INT <= Build.VERSION_CODES.KITKAT;
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT && am.isLowRamDevice()) {
                isLowRam = true;
            }
        } catch (Throwable ignored) {
        }
        DefaultAllocator allocator = new DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE);
        if (isLowRam) {
            // Compact buffer profile for 1GB Android 4.4 KitKat TV boxes to prevent OOM & stutter
            return new DefaultLoadControl.Builder()
                    .setAllocator(allocator)
                    .setBufferDurationsMs(10_000, 22_000, 2_000, 4_000)
                    .setTargetBufferBytes(12 * 1024 * 1024)
                    .setPrioritizeTimeOverSizeThresholds(false)
                    .build();
        }
        return new DefaultLoadControl.Builder()
                .setAllocator(allocator)
                .setBufferDurationsMs(15_000, 45_000, 2_500, 5_000)
                .build();
    }

    private void showPlaybackSpeedDialog() {
        if (!isActivitySafe()) return;
        final String[] labels = new String[SPEED_OPTIONS.length];
        int checked = 1;
        for (int i = 0; i < SPEED_OPTIONS.length; i++) {
            labels[i] = String.format(Locale.US, "%.2gx", SPEED_OPTIONS[i])
                    + (SPEED_OPTIONS[i] == 1.0f ? " (Bình thường)" : "");
            if (Math.abs(SPEED_OPTIONS[i] - currentPlaybackSpeed) < 0.01f) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("⏩ Tốc độ phát video")
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        currentPlaybackSpeed = SPEED_OPTIONS[which];
                        if (player != null) {
                            player.setPlaybackSpeed(currentPlaybackSpeed);
                        }
                        if (btnPlaybackSpeed != null) {
                            btnPlaybackSpeed.setText(String.format(Locale.US, "⏩ %.2gx", currentPlaybackSpeed));
                        }
                        Toast.makeText(PlayerActivity.this,
                                "Tốc độ phát: " + String.format(Locale.US, "%.2gx", currentPlaybackSpeed),
                                Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void updateAudioTracksButtonVisibility() {
        if (btnAudioTracks == null || trackSelector == null) return;
        MappingTrackSelector.MappedTrackInfo info = trackSelector.getCurrentMappedTrackInfo();
        if (info == null) {
            btnAudioTracks.setVisibility(View.GONE);
            return;
        }
        int audioTracks = 0;
        int textTracks = 0;
        for (int i = 0; i < info.getRendererCount(); i++) {
            int type = info.getRendererType(i);
            TrackGroupArray groups = info.getTrackGroups(i);
            if (type == C.TRACK_TYPE_AUDIO) {
                audioTracks += groups.length;
            } else if (type == C.TRACK_TYPE_TEXT) {
                textTracks += groups.length;
            }
        }
        btnAudioTracks.setVisibility((audioTracks > 1 || textTracks > 0) ? View.VISIBLE : View.GONE);
    }

    private void showAudioSubtitleTrackDialog() {
        if (!isActivitySafe() || trackSelector == null || player == null) return;
        final MappingTrackSelector.MappedTrackInfo info = trackSelector.getCurrentMappedTrackInfo();
        if (info == null) {
            Toast.makeText(this, "Luồng này không có thêm kênh âm thanh hoặc phụ đề", Toast.LENGTH_SHORT).show();
            return;
        }
        final List<String> labels = new ArrayList<>();
        final List<int[]> actions = new ArrayList<>(); // [rendererIdx, groupIdx, trackIdx, trackType]

        for (int r = 0; r < info.getRendererCount(); r++) {
            int type = info.getRendererType(r);
            if (type != C.TRACK_TYPE_AUDIO && type != C.TRACK_TYPE_TEXT) continue;
            TrackGroupArray groups = info.getTrackGroups(r);
            for (int g = 0; g < groups.length; g++) {
                TrackGroup tg = groups.get(g);
                for (int t = 0; t < tg.length; t++) {
                    Format fmt = tg.getFormat(t);
                    String name = (fmt.label != null && !fmt.label.trim().isEmpty())
                            ? fmt.label.trim()
                            : (fmt.language != null && !fmt.language.trim().isEmpty()
                            ? fmt.language.toUpperCase(Locale.US)
                            : ("Kênh #" + (g + 1)));
                    String prefix = type == C.TRACK_TYPE_AUDIO ? "🔊 Âm thanh: " : "💬 Phụ đề: ";
                    labels.add(prefix + name);
                    actions.add(new int[]{r, g, t, type});
                }
            }
        }
        if (labels.isEmpty()) {
            Toast.makeText(this, "Luồng này chỉ có 1 kênh âm thanh mặc định", Toast.LENGTH_SHORT).show();
            return;
        }
        labels.add("🚫 Tắt phụ đề");
        actions.add(new int[]{-1, -1, -1, C.TRACK_TYPE_TEXT});

        new AlertDialog.Builder(this)
                .setTitle("🔊 Chọn kênh Âm thanh / Phụ đề")
                .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (trackSelector == null) return;
                        int[] act = actions.get(which);
                        DefaultTrackSelector.ParametersBuilder pb = trackSelector.buildUponParameters();
                        if (act[0] < 0) {
                            for (int r = 0; r < info.getRendererCount(); r++) {
                                if (info.getRendererType(r) == C.TRACK_TYPE_TEXT) {
                                    pb.setRendererDisabled(r, true);
                                }
                            }
                            trackSelector.setParameters(pb);
                            Toast.makeText(PlayerActivity.this, "Đã tắt phụ đề", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        int rIdx = act[0];
                        int gIdx = act[1];
                        int tIdx = act[2];
                        pb.setRendererDisabled(rIdx, false);
                        pb.setSelectionOverride(rIdx, info.getTrackGroups(rIdx),
                                new DefaultTrackSelector.SelectionOverride(gIdx, tIdx));
                        trackSelector.setParameters(pb);
                        Toast.makeText(PlayerActivity.this, "Đã chọn: " + labels.get(which), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void setScreenLocked(boolean locked) {
        isScreenLocked = locked;
        if (locked) {
            hideControls();
            flashUnlockButton();
            Toast.makeText(this, "Đã khóa cảm ứng màn hình", Toast.LENGTH_SHORT).show();
        } else {
            if (btnUnlockScreen != null) {
                btnUnlockScreen.setVisibility(View.GONE);
            }
            showControls();
            Toast.makeText(this, "Đã mở khóa màn hình", Toast.LENGTH_SHORT).show();
        }
    }

    private void flashUnlockButton() {
        if (btnUnlockScreen == null) return;
        btnUnlockScreen.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideUnlockButtonRunnable);
        handler.postDelayed(hideUnlockButtonRunnable, 3000);
    }

    private final Runnable hideUnlockButtonRunnable = new Runnable() {
        @Override
        public void run() {
            if (btnUnlockScreen != null) {
                btnUnlockScreen.setVisibility(View.GONE);
            }
        }
    };

    private void startAutoNextCountdown() {
        if (!isActivitySafe() || layoutAutoNext == null) {
            playNextEpisode();
            return;
        }
        cancelAutoNextCountdown();
        autoNextRemainingSec = 5;
        layoutAutoNext.setVisibility(View.VISIBLE);
        if (btnAutoNextPlayNow != null) {
            btnAutoNextPlayNow.requestFocus();
        }
        handler.post(autoNextTickRunnable);
    }

    private void cancelAutoNextCountdown() {
        handler.removeCallbacks(autoNextTickRunnable);
        if (layoutAutoNext != null) {
            layoutAutoNext.setVisibility(View.GONE);
        }
    }

    private void markCurrentEpisodeWatchedAsync() {
        if (currentEpisodeMarkedWatched || slug == null || slug.trim().isEmpty()
                || episodeSlug == null || episodeSlug.trim().isEmpty()) {
            return;
        }
        currentEpisodeMarkedWatched = true;
        final String mSlug = slug;
        final String eSlug = episodeSlug;
        if (dbExecutor != null && !dbExecutor.isShutdown()) {
            dbExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        CloudSyncManager.getInstance(PlayerActivity.this)
                                .notifyEpisodeWatchedLocally(mSlug, eSlug);
                    } catch (Throwable ignored) {
                    }
                }
            });
        }
    }

    private void playPreviousEpisode() {
        if (episodeList == null || episodeList.isEmpty()) return;
        int cur = findCurrentEpisodeIndex();
        if (cur > 0) {
            playEpisodeAtIndex(cur - 1);
        } else {
            Toast.makeText(this, "Đang ở tập đầu tiên", Toast.LENGTH_SHORT).show();
        }
    }

    private void showQuickPlayerMenuDialog() {
        if (!isActivitySafe()) return;
        final String[] items = {
                "📑 Chọn tập phim",
                "⏩ Tốc độ phát (" + String.format(Locale.US, "%.2gx", currentPlaybackSpeed) + ")",
                "⏭️ Bỏ qua mở đầu (+85 giây)",
                "🎙️ Đổi Server / Nguồn âm thanh",
                "⚙️ Chọn chất lượng video",
                "🔊 Kênh âm thanh / Phụ đề HLS",
                "📐 Đổi tỷ lệ khung hình"
        };
        new AlertDialog.Builder(this)
                .setTitle("🎛️ Menu Nhanh Trình Phát")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) showEpisodePickerDialog();
                        else if (which == 1) showPlaybackSpeedDialog();
                        else if (which == 2) {
                            seekRelative(SKIP_INTRO_MS);
                            Toast.makeText(PlayerActivity.this, "+85 giây", Toast.LENGTH_SHORT).show();
                        } else if (which == 3) showServerAudioDialog();
                        else if (which == 4) showQualityDialog();
                        else if (which == 5) showAudioSubtitleTrackDialog();
                        else if (which == 6) toggleAspectRatio();
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private String stringForTime(long timeMs) {
        if (timeMs <= 0 || timeMs >= 24 * 60 * 60 * 1000) {
            return "00:00";
        }
        long totalSeconds = (timeMs + 500) / 1000;
        long seconds = totalSeconds % 60;
        long minutes = (totalSeconds / 60) % 60;
        long hours = totalSeconds / 3600;

        formatBuilder.setLength(0);
        if (hours > 0) {
            return formatter.format("%d:%02d:%02d", hours, minutes, seconds).toString();
        } else {
            return formatter.format("%02d:%02d", minutes, seconds).toString();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int keyCode = event.getKeyCode();
            boolean isErrorShowing = layoutError != null && layoutError.getVisibility() == View.VISIBLE;
            if (isErrorShowing) {
                return super.dispatchKeyEvent(event);
            }
            boolean isAutoNextShowing = layoutAutoNext != null && layoutAutoNext.getVisibility() == View.VISIBLE;
            if (isAutoNextShowing) {
                if (keyCode == KeyEvent.KEYCODE_BACK) {
                    cancelAutoNextCountdown();
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }

            // TV Remote numeric keys 0-9: jump directly to episode number
            if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9
                    && episodeList != null && episodeList.size() > 1) {
                int digit = keyCode - KeyEvent.KEYCODE_0;
                if (remoteDigitBuffer.length() < 4) {
                    remoteDigitBuffer.append(digit);
                    Toast.makeText(this, "Nhảy tới tập: " + remoteDigitBuffer.toString() + "...", Toast.LENGTH_SHORT).show();
                    handler.removeCallbacks(commitRemoteDigitsRunnable);
                    handler.postDelayed(commitRemoteDigitsRunnable, 1600);
                }
                return true;
            }

            switch (keyCode) {
                case KeyEvent.KEYCODE_CHANNEL_UP:
                case KeyEvent.KEYCODE_MEDIA_NEXT:
                    if (hasNextEpisode()) {
                        playNextEpisode();
                        return true;
                    }
                    break;

                case KeyEvent.KEYCODE_CHANNEL_DOWN:
                case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                    playPreviousEpisode();
                    return true;

                case KeyEvent.KEYCODE_MENU:
                case KeyEvent.KEYCODE_INFO:
                    showQuickPlayerMenuDialog();
                    return true;

                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                    if (controlsOverlay != null && controlsOverlay.getVisibility() != View.VISIBLE) {
                        showControls();
                        return true;
                    }
                    View currentFocused = getCurrentFocus();
                    if (currentFocused != null && !(currentFocused instanceof PlayerView)
                            && currentFocused.getId() != R.id.playerRoot) {
                        return super.dispatchKeyEvent(event);
                    }
                    togglePlayPause();
                    return true;

                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_MEDIA_REWIND:
                    if (controlsOverlay != null && controlsOverlay.getVisibility() == View.VISIBLE) {
                        View focused = getCurrentFocus();
                        if (focused != null && !(focused instanceof PlayerView) && focused.getId() != R.id.playerRoot
                                && focused != playerSeekBar) {
                            resetHideControlsTimer();
                            return super.dispatchKeyEvent(event);
                        }
                    }
                    if (player != null) {
                        seekRelative(-10000);
                        Toast.makeText(this, "-10 giây", Toast.LENGTH_SHORT).show();
                        showControls();
                        return true;
                    }
                    break;

                case KeyEvent.KEYCODE_DPAD_RIGHT:
                case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                    if (controlsOverlay != null && controlsOverlay.getVisibility() == View.VISIBLE) {
                        View focused = getCurrentFocus();
                        if (focused != null && !(focused instanceof PlayerView) && focused.getId() != R.id.playerRoot
                                && focused != playerSeekBar) {
                            resetHideControlsTimer();
                            return super.dispatchKeyEvent(event);
                        }
                    }
                    if (player != null) {
                        seekRelative(10000);
                        Toast.makeText(this, "+10 giây", Toast.LENGTH_SHORT).show();
                        showControls();
                        return true;
                    }
                    break;

                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (controlsOverlay != null && controlsOverlay.getVisibility() != View.VISIBLE) {
                        showControls();
                        return true;
                    }
                    resetHideControlsTimer();
                    break;

                case KeyEvent.KEYCODE_BACK:
                    if (controlsOverlay != null && controlsOverlay.getVisibility() == View.VISIBLE) {
                        hideControls();
                        return true;
                    }
                    break;
            }
        }
        return super.dispatchKeyEvent(event);
    }
}
