package com.filmkit.android44.ui;

import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.bumptech.glide.Glide;
import com.filmkit.android44.BuildConfig;
import com.filmkit.android44.R;
import com.filmkit.android44.adapter.ContinueWatchingAdapter;
import com.filmkit.android44.adapter.CategoryChipAdapter;
import com.filmkit.android44.adapter.HistoryAdapter;
import com.filmkit.android44.adapter.MovieAdapter;
import com.filmkit.android44.db.DatabaseHelper;
import com.filmkit.android44.model.MovieItem;
import com.filmkit.android44.model.WatchHistoryItem;
import com.filmkit.android44.network.ApiClient;
import com.filmkit.android44.network.HHTMClient;
import com.filmkit.android44.network.HHKungFuClient;
import com.filmkit.android44.network.NguonCClient;
import com.filmkit.android44.network.PhimChillClient;
import com.filmkit.android44.network.PhimMoiClient;
import com.filmkit.android44.network.SourceHealthChecker;
import com.filmkit.android44.network.SourceUtils;
import com.filmkit.android44.network.TVHayClient;
import com.filmkit.android44.network.TramHH3DClient;
import com.filmkit.android44.network.TuTienClient;
import com.filmkit.android44.network.UnifiedSearchCoordinator;
import com.filmkit.android44.network.YanHH3DClient;
import com.filmkit.android44.sync.CloudSyncManager;
import com.filmkit.android44.sync.SyncPrefs;
import com.filmkit.android44.update.AppUpdatePrefs;
import com.filmkit.android44.update.AppUpdater;
import com.filmkit.android44.util.AppErrorLogger;
import com.filmkit.android44.util.PlaybackDataHolder;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    public static final int SERVER_PHIMAPI = 0; // 🎬 Phim Tổng Hợp
    public static final int SERVER_KKPHIM = 1; // ⚡ KKPhim (Kho Phim Cập Nhật Nhanh Nhất)
    public static final int SERVER_NGUONC = 2; // 🌐 Nguồn C (Phim Cực Nhanh - phim.nguonc.com)
    public static final int SERVER_PHIMCHILL = 3; // 🍿 PhimChill (Phim Chiếu Rạp & Phim Bộ - phimchill.org)
    public static final int SERVER_HHTM = 4; // ⛩️ HHTM.shop (Hoạt Hình Thuyết Minh & Vietsub 4K)
    public static final int SERVER_YANHH3D = 5; // 🐉 YanHH3D.ee (Hoạt Hình 3D Trung Quốc Gốc - Tối Ưu M3U8)
    public static final int SERVER_3D_ANIMATION = 6; // 🐉 Tuyển Chọn Hoạt Hình 3D & Tu Tiên
    public static final int SERVER_THUYETMINH = 7; // 🎙️ Kho Phim Thuyết Minh Tuyển Chọn
    public static final int SERVER_LONGTIENG = 8; // 🔊 Kho Phim Lồng Tiếng Tuyển Chọn
    public static final int SERVER_PHIMMOI = 9; // 🍿 PhimMoi (vsmov.com)
    public static final int SERVER_TVHAY = 10; // 📺 TVHay (tvhay.buzz / tvhayd.pro)
    public static final int SERVER_HHKUNGFU = 11; // ⚡ HHKungFu (hhkungfu.ee)
    public static final int SERVER_HH3DHAY = 12; // ⛩️ HH3DHay (hh3dhay.shop)
    public static final int SERVER_YANHH3D_YOU = 13; // 🐉 YanHH3D.you (yanhh3d.you)
    public static final int SERVER_HOATHINH3D = 14; // 🏯 Hoạt Hình 3D (hoathinh3d.ee)
    public static final int SERVER_TUTIEN = 15; // 🗡️ Tu Tiên TV (tutien.com.vn)
    public static final int SERVER_TRAMHH3D = 16; // 🔥 Trạm HH3D (tramhh3d.biz)

    public static final int TAB_HOME = 0;
    public static final int TAB_SEARCH = 1;
    public static final int TAB_LIBRARY = 2;

    private int currentServer = SERVER_PHIMAPI;
    private int currentTab = TAB_HOME;

    private SwipeRefreshLayout swipeRefresh;
    private View viewHome;
    private View viewSearch;
    private View viewLibrary;
    private ProgressBar pbLoading;

    // Top action bar
    private Button btnServerSelect;
    private Button btnTopUpdate;
    private TextView tvVersionTag;
    private ImageView btnTopHistory;
    private ImageView btnTopSearch;
    private ImageView btnTopLibrary;
    private ImageView btnTopAccount;
    private TextView tvSyncAccountTitle;
    private TextView tvSyncAccountStatus;
    private Button btnSyncNow;
    private Button btnAccountAction;
    private Button btnCheckUpdate;
    private Button btnCheckSources;
    private Button btnViewErrorLogs;
    private TextView tvAppInfoVersion;

    // Responsive TV Left Navigation Rail
    private View tvNavRail;
    private View bottomNavBar;
    private LinearLayout railHome, railSearch, railLibrary, railAccount;
    private ImageView ivRailHome, ivRailSearch, ivRailLibrary, ivRailAccount;
    private TextView tvRailHome, tvRailSearch, tvRailLibrary;
    private Button btnRailHealth;

    // Continue Watching Section
    private View layoutSectionContinue;
    private RecyclerView rvContinueWatching;
    private TextView tvSectionContinue, btnViewAllHistory;
    private ContinueWatchingAdapter continueWatchingAdapter;

    // Section Titles & Layouts
    private TextView tvSectionLatest, tvSectionThuyetMinh, tvSectionLongTieng, tvSectionSingle, tvSectionSeries,
            tvSectionAnime;
    private TextView tvSectionAnimeTM, tvSectionAnimeLT;
    private View layoutSectionThuyetMinh, layoutSectionLongTieng, layoutSectionAnimeTM, layoutSectionAnimeLT;

    // Bottom Navigation
    private LinearLayout navHome, navSearch, navLibrary;
    private ImageView ivNavHome, ivNavSearch, ivNavLibrary;
    private TextView tvNavHome, tvNavSearch, tvNavLibrary;

    // Home Tab
    private FrameLayout cardFeatured;
    private ImageView ivFeaturedBanner;
    private TextView tvFeaturedTitle, tvFeaturedBadge, tvFeaturedSub;
    private Button btnFeaturedWatch;
    private MovieItem featuredMovie;

    private MovieAdapter latestAdapter;
    private MovieAdapter thuyetMinhAdapter;
    private MovieAdapter longTiengAdapter;
    private MovieAdapter singleAdapter;
    private MovieAdapter seriesAdapter;
    private MovieAdapter animeAdapter;
    private MovieAdapter animeTMAdapter;
    private MovieAdapter animeLTAdapter;

    // Search Tab
    private EditText etSearch;
    private ImageView btnClearSearch;
    private Button btnSearchScope;
    private View layoutSearchHistory;
    private RecyclerView rvSearchHistory;
    private Button btnClearSearchHistory;
    private CategoryChipAdapter searchHistoryAdapter;
    private RecyclerView rvCategoryChips;
    private CategoryChipAdapter categoryChipAdapter;
    private TextView tvSearchStatus;
    private RecyclerView rvSearchResults;
    private Button btnLoadMoreSearch;
    private MovieAdapter searchAdapter;
    private boolean unifiedSearchAllSources = true;
    private String lastSearchQuery = "";
    private int currentSearchPage = 1;
    private final UnifiedSearchCoordinator unifiedSearchCoordinator = new UnifiedSearchCoordinator();
    private final SourceHealthChecker sourceHealthChecker = new SourceHealthChecker();

    // Library Tab
    private Button btnTabFavorites, btnTabHistory, btnClearHistory;
    private LinearLayout layoutFavorites, layoutHistory;
    private TextView tvEmptyFavorites, tvEmptyHistory;
    private RecyclerView rvFavorites, rvHistory;
    private MovieAdapter favoritesAdapter;
    private HistoryAdapter historyAdapter;

    private DatabaseHelper dbHelper;
    private CloudSyncManager cloudSyncManager;
    private AccountSyncDialogHelper accountSyncDialogHelper;
    private final CloudSyncManager.SyncStateListener cloudSyncListener = new CloudSyncManager.SyncStateListener() {
        @Override
        public void onSyncStateChanged() {
            if (!isActivitySafe()) {
                return;
            }
            updateCloudSyncUi();
            refreshContinueWatching();
            if (currentTab == TAB_LIBRARY) {
                refreshLibraryData();
            }
        }
    };
    private AppUpdatePrefs updatePrefs;
    private AppUpdater appUpdater;
    private AlertDialog updateProgressDialog;
    private File pendingInstallApk;
    private boolean isCheckingUpdate = false;
    private boolean isDownloadingUpdate = false;
    private int homeLoadGeneration = 0;

    private static final List<String> PHIMAPI_CATEGORIES = Arrays.asList(
            "Tất cả", "🐉 HH 3D Thuyết Minh", "🎙️ Hoạt Hình TM", "🔊 Hoạt Hình LT",
            "🎙️ Phim Thuyết Minh", "🔊 Phim Lồng Tiếng", "🌸 Anime Vietsub",
            "Phim Lẻ", "Phim Bộ", "Hành Động", "Cổ Trang", "Kiếm Hiệp", "Chiếu Rạp");

    private static final List<String> YANHH3D_CATEGORIES = Arrays.asList(
            "Tất cả 3D", "Tu Tiên", "Kiếm Hiệp", "Tiên Hiệp", "Trùng Sinh",
            "Cổ Trang", "Đô Thị", "Hài Hước", "Xuyên Không");

    private static final List<String> HHTM_CATEGORIES = Arrays.asList(
            "Mới Cập Nhật", "Hoạt Hình 3D", "Hoạt Hình 2D", "Huyền Huyễn", "Tiên Hiệp",
            "Kiếm Hiệp", "Trùng Sinh", "Xuyên Không", "Cổ Trang", "Hài Hước");

    private static final List<String> NGUONC_CATEGORIES = Arrays.asList(
            "Phim Mới", "Phim Lẻ", "Phim Bộ", "Hoạt Hình", "Hành Động", "Tình Cảm", "Cổ Trang", "Kinh Dị", "Hài Hước");

    private static final List<String> PHIMCHILL_CATEGORIES = Arrays.asList(
            "Phim Mới", "Phim Lẻ", "Phim Bộ", "Chiếu Rạp", "Hoạt Hình", "Hành Động", "Tình Cảm", "Cổ Trang", "Kinh Dị");

    private static final List<String> PHIMMOI_CATEGORIES = Arrays.asList(
            "Tất cả", "Phim Lẻ", "Phim Bộ", "Hoạt Hình", "Hành Động",
            "Cổ Trang", "Tình Cảm", "Kinh Dị", "Viễn Tưởng", "Võ Thuật", "Hài Hước");

    private static final List<String> TVHAY_CATEGORIES = Arrays.asList(
            "Phim Mới", "Phim Bộ", "Phim Lẻ", "Hành Động", "Cổ Trang",
            "Võ Thuật", "Viễn Tưởng", "Tình Cảm", "Hài Hước", "Kinh Dị", "Thần Thoại");

    private static final List<String> HHKUNGFU_CATEGORIES = Arrays.asList(
            "Mới Cập Nhật", "Hoạt Hình 3D", "Tu Tiên", "Huyền Huyễn", "Tiên Hiệp",
            "Kiếm Hiệp", "Trùng Sinh", "Xuyên Không", "Cổ Trang");

    private static final List<String> TUTIEN_CATEGORIES = Arrays.asList(
            "Tất cả", "Tiên Hiệp", "Huyền Huyễn", "Kiếm Hiệp", "Cổ Trang",
            "Trùng Sinh", "Xuyên Không", "Hài Hước", "Hiện Đại", "Xem Nhiều", "Đánh Giá Cao");

    private static final List<String> TRAMHH3D_CATEGORIES = Arrays.asList(
            "Mới Cập Nhật", "Hoạt Hình 3D", "Phim OVA", "Hoàn Thành");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        dbHelper = DatabaseHelper.getInstance(this);
        cloudSyncManager = CloudSyncManager.getInstance(this);
        cloudSyncManager.addListener(cloudSyncListener);
        accountSyncDialogHelper = new AccountSyncDialogHelper(this, cloudSyncManager);
        updatePrefs = new AppUpdatePrefs(this);
        appUpdater = new AppUpdater();

        initViews();
        setupServerSelector();
        setupBottomNav();
        setupAdapters();
        setupContinueWatching();
        setupSearch();
        setupLibrary();
        setupSwipeRefresh();
        setupUpdateFeature();
        setupAccountSyncFeature();

        updateServerUi();
        updateCloudSyncUi();
        updateErrorLogButton();
        applyResponsiveLayoutMode();
        loadHomeData();

        if (updatePrefs.isAutoUpdateEnabled()) {
            checkForAppUpdate(true);
        }
        cloudSyncManager.syncOnAppStartOrResume(true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshContinueWatching();
        updateCloudSyncUi();
        updateErrorLogButton();
        if (currentTab == 2) {
            refreshLibraryData();
        }
        if (cloudSyncManager != null) {
            cloudSyncManager.syncOnAppStartOrResume(false);
        }
        if (pendingInstallApk != null && pendingInstallApk.exists()) {
            File apkToInstall = pendingInstallApk;
            pendingInstallApk = null;
            try {
                AppUpdater.installApk(this, apkToInstall);
            } catch (Throwable t) {
                Toast.makeText(this, "Không mở được trình cài đặt: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyResponsiveLayoutMode();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        unifiedSearchCoordinator.cancel();
        dismissUpdateProgressDialog();
        if (accountSyncDialogHelper != null) {
            accountSyncDialogHelper.destroy();
            accountSyncDialogHelper = null;
        }
        if (cloudSyncManager != null) {
            cloudSyncManager.removeListener(cloudSyncListener);
        }
        if (appUpdater != null) {
            appUpdater.shutdown();
            appUpdater = null;
        }
    }

    private void initViews() {
        swipeRefresh = findViewById(R.id.swipeRefresh);
        viewHome = findViewById(R.id.viewHome);
        viewSearch = findViewById(R.id.viewSearch);
        viewLibrary = findViewById(R.id.viewLibrary);
        pbLoading = findViewById(R.id.pbLoading);

        btnServerSelect = findViewById(R.id.btnServerSelect);
        btnTopUpdate = findViewById(R.id.btnTopUpdate);
        tvVersionTag = findViewById(R.id.tvVersionTag);
        btnTopHistory = findViewById(R.id.btnTopHistory);
        btnTopSearch = findViewById(R.id.btnTopSearch);
        btnTopLibrary = findViewById(R.id.btnTopLibrary);
        btnTopAccount = findViewById(R.id.btnTopAccount);
        tvSyncAccountTitle = findViewById(R.id.tvSyncAccountTitle);
        tvSyncAccountStatus = findViewById(R.id.tvSyncAccountStatus);
        btnSyncNow = findViewById(R.id.btnSyncNow);
        btnAccountAction = findViewById(R.id.btnAccountAction);
        btnCheckUpdate = findViewById(R.id.btnCheckUpdate);
        btnCheckSources = findViewById(R.id.btnCheckSources);
        btnViewErrorLogs = findViewById(R.id.btnViewErrorLogs);
        tvAppInfoVersion = findViewById(R.id.tvAppInfoVersion);
        if (tvAppInfoVersion != null) {
            tvAppInfoVersion.setText("FilmKit v" + BuildConfig.VERSION_NAME + " • Android 4.4 KitKat");
        }

        tvNavRail = findViewById(R.id.tvNavRail);
        bottomNavBar = findViewById(R.id.bottomNav);
        railHome = findViewById(R.id.railHome);
        railSearch = findViewById(R.id.railSearch);
        railLibrary = findViewById(R.id.railLibrary);
        railAccount = findViewById(R.id.railAccount);
        ivRailHome = findViewById(R.id.ivRailHome);
        ivRailSearch = findViewById(R.id.ivRailSearch);
        ivRailLibrary = findViewById(R.id.ivRailLibrary);
        ivRailAccount = findViewById(R.id.ivRailAccount);
        tvRailHome = findViewById(R.id.tvRailHome);
        tvRailSearch = findViewById(R.id.tvRailSearch);
        tvRailLibrary = findViewById(R.id.tvRailLibrary);
        btnRailHealth = findViewById(R.id.btnRailHealth);

        // Continue Watching Views
        layoutSectionContinue = findViewById(R.id.layoutSectionContinue);
        rvContinueWatching = findViewById(R.id.rvContinueWatching);
        tvSectionContinue = findViewById(R.id.tvSectionContinue);
        btnViewAllHistory = findViewById(R.id.btnViewAllHistory);

        tvSectionLatest = findViewById(R.id.tvSectionLatest);
        tvSectionThuyetMinh = findViewById(R.id.tvSectionThuyetMinh);
        tvSectionLongTieng = findViewById(R.id.tvSectionLongTieng);
        layoutSectionThuyetMinh = findViewById(R.id.layoutSectionThuyetMinh);
        layoutSectionLongTieng = findViewById(R.id.layoutSectionLongTieng);
        tvSectionSingle = findViewById(R.id.tvSectionSingle);
        tvSectionSeries = findViewById(R.id.tvSectionSeries);
        tvSectionAnime = findViewById(R.id.tvSectionAnime);
        tvSectionAnimeTM = findViewById(R.id.tvSectionAnimeTM);
        tvSectionAnimeLT = findViewById(R.id.tvSectionAnimeLT);
        layoutSectionAnimeTM = findViewById(R.id.layoutSectionAnimeTM);
        layoutSectionAnimeLT = findViewById(R.id.layoutSectionAnimeLT);

        navHome = findViewById(R.id.navHome);
        navSearch = findViewById(R.id.navSearch);
        navLibrary = findViewById(R.id.navLibrary);
        ivNavHome = findViewById(R.id.ivNavHome);
        ivNavSearch = findViewById(R.id.ivNavSearch);
        ivNavLibrary = findViewById(R.id.ivNavLibrary);
        tvNavHome = findViewById(R.id.tvNavHome);
        tvNavSearch = findViewById(R.id.tvNavSearch);
        tvNavLibrary = findViewById(R.id.tvNavLibrary);

        // Featured banner
        cardFeatured = findViewById(R.id.cardFeatured);
        ivFeaturedBanner = findViewById(R.id.ivFeaturedBanner);
        tvFeaturedTitle = findViewById(R.id.tvFeaturedTitle);
        tvFeaturedBadge = findViewById(R.id.tvFeaturedBadge);
        tvFeaturedSub = findViewById(R.id.tvFeaturedSub);
        btnFeaturedWatch = findViewById(R.id.btnFeaturedWatch);

        // Search views
        etSearch = findViewById(R.id.etSearch);
        btnClearSearch = findViewById(R.id.btnClearSearch);
        btnSearchScope = findViewById(R.id.btnSearchScope);
        layoutSearchHistory = findViewById(R.id.layoutSearchHistory);
        rvSearchHistory = findViewById(R.id.rvSearchHistory);
        btnClearSearchHistory = findViewById(R.id.btnClearSearchHistory);
        rvCategoryChips = findViewById(R.id.rvCategoryChips);
        tvSearchStatus = findViewById(R.id.tvSearchStatus);
        rvSearchResults = findViewById(R.id.rvSearchResults);
        btnLoadMoreSearch = findViewById(R.id.btnLoadMoreSearch);

        // Library views
        btnTabFavorites = findViewById(R.id.btnTabFavorites);
        btnTabHistory = findViewById(R.id.btnTabHistory);
        btnClearHistory = findViewById(R.id.btnClearHistory);
        layoutFavorites = findViewById(R.id.layoutFavorites);
        layoutHistory = findViewById(R.id.layoutHistory);
        tvEmptyFavorites = findViewById(R.id.tvEmptyFavorites);
        tvEmptyHistory = findViewById(R.id.tvEmptyHistory);
        rvFavorites = findViewById(R.id.rvFavorites);
        rvHistory = findViewById(R.id.rvHistory);
    }

    private void setupServerSelector() {
        btnServerSelect.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showServerSelectionDialog();
            }
        });
    }

    private void setupUpdateFeature() {
        View.OnClickListener updateListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checkForAppUpdate(false);
            }
        };

        if (btnTopUpdate != null)
            btnTopUpdate.setOnClickListener(updateListener);
        if (tvVersionTag != null)
            tvVersionTag.setOnClickListener(updateListener);
        if (btnCheckUpdate != null)
            btnCheckUpdate.setOnClickListener(updateListener);
        if (btnViewErrorLogs != null) {
            btnViewErrorLogs.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(MainActivity.this, ErrorLogActivity.class));
                }
            });
        }
    }

    private void setupAccountSyncFeature() {
        View.OnClickListener accountClick = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (accountSyncDialogHelper != null) {
                    accountSyncDialogHelper.showAccountEntryDialog();
                }
            }
        };
        if (btnTopAccount != null) {
            btnTopAccount.setOnClickListener(accountClick);
        }
        if (railAccount != null) {
            railAccount.setOnClickListener(accountClick);
        }
        if (btnAccountAction != null) {
            btnAccountAction.setOnClickListener(accountClick);
        }
        View.OnClickListener healthClick = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                runSourceHealthCheckDialog();
            }
        };
        if (btnCheckSources != null) {
            btnCheckSources.setOnClickListener(healthClick);
        }
        if (btnRailHealth != null) {
            btnRailHealth.setOnClickListener(healthClick);
        }
        if (btnSyncNow != null) {
            btnSyncNow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (accountSyncDialogHelper != null) {
                        accountSyncDialogHelper.triggerManualSync();
                    }
                }
            });
        }
    }

    private void updateCloudSyncUi() {
        if (!isActivitySafe() || cloudSyncManager == null) {
            return;
        }
        boolean loggedIn = cloudSyncManager.isLoggedIn();
        SyncPrefs prefs = cloudSyncManager.getPrefs();
        if (btnTopAccount != null) {
            if (loggedIn) {
                btnTopAccount.setColorFilter(ContextCompat.getColor(this, R.color.badge_episode));
            } else {
                btnTopAccount.clearColorFilter();
            }
        }
        if (ivRailAccount != null) {
            if (loggedIn) {
                ivRailAccount.setColorFilter(ContextCompat.getColor(this, R.color.badge_episode));
            } else {
                ivRailAccount.clearColorFilter();
            }
        }
        if (tvSyncAccountTitle != null) {
            if (loggedIn) {
                String profile = prefs.getProfileName();
                tvSyncAccountTitle.setText("☁️ @" + prefs.getUsername()
                        + ("default".equals(profile) ? "" : " • " + profile));
            } else {
                tvSyncAccountTitle.setText("☁️ Chưa đăng nhập sao lưu");
            }
        }
        if (tvSyncAccountStatus != null) {
            if (loggedIn) {
                String st = prefs.getLastSyncStatus();
                String time = cloudSyncManager.getFormattedLastSyncTime();
                tvSyncAccountStatus.setText(!st.isEmpty() ? (st + " (" + time + ")") : ("Đồng bộ: " + time));
            } else {
                tvSyncAccountStatus.setText("Đăng nhập để đồng bộ phim đang xem & yêu thích giữa nhiều TV/điện thoại");
            }
        }
        if (btnSyncNow != null) {
            btnSyncNow.setVisibility(loggedIn ? View.VISIBLE : View.GONE);
        }
        if (btnAccountAction != null) {
            btnAccountAction.setText(loggedIn ? "⚙️ Tài khoản" : "👤 Đăng nhập");
        }
    }

    private void updateErrorLogButton() {
        if (btnViewErrorLogs == null) {
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                final int count = AppErrorLogger.getInstance(MainActivity.this).getEntryCount();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!isActivitySafe() || btnViewErrorLogs == null) {
                            return;
                        }
                        btnViewErrorLogs.setText("📋 Nhật ký lỗi (" + count + ")");
                    }
                });
            }
        }).start();
    }

    private void checkForAppUpdate(final boolean silent) {
        if (!isActivitySafe() || appUpdater == null || updatePrefs == null) {
            return;
        }
        if (isDownloadingUpdate) {
            if (!silent) {
                Toast.makeText(this, "Đang tải bản cập nhật...", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (isCheckingUpdate) {
            if (!silent) {
                Toast.makeText(this, "Đang kiểm tra bản cập nhật...", Toast.LENGTH_SHORT).show();
            }
            return;
        }

        final String updateUrl = updatePrefs.getUpdateUrl();
        if (!AppUpdater.isValidHttpUrl(updateUrl)) {
            if (!silent) {
                showSetUpdateUrlDialog(true);
            }
            return;
        }

        isCheckingUpdate = true;
        if (!silent) {
            Toast.makeText(this, "Đang kiểm tra cập nhật từ GitHub...", Toast.LENGTH_SHORT).show();
        }

        appUpdater.checkForUpdate(updateUrl, new AppUpdater.CheckCallback() {
            @Override
            public void onResult(AppUpdater.UpdateInfo info) {
                isCheckingUpdate = false;
                if (!isActivitySafe()) {
                    return;
                }
                if (info.isNewerThan(BuildConfig.VERSION_CODE)) {
                    if (updatePrefs.isAutoUpdateEnabled()) {
                        Toast.makeText(MainActivity.this,
                                "Phát hiện bản mới v" + info.versionName + ", đang tự động tải về cài đặt...",
                                Toast.LENGTH_LONG).show();
                        startApkDownloadAndInstall(info);
                    } else {
                        showUpdateAvailableDialog(info);
                    }
                } else if (!silent) {
                    showUpToDateDialog(info);
                }
            }

            @Override
            public void onError(String message) {
                isCheckingUpdate = false;
                AppErrorLogger.logError(MainActivity.this,
                        AppErrorLogger.CATEGORY_SOURCE,
                        "App Update Check",
                        message != null ? message : "Lỗi kiểm tra cập nhật",
                        "URL: " + updateUrl);
                if (!silent && isActivitySafe()) {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("Kiểm tra cập nhật (v" + BuildConfig.VERSION_NAME + ")")
                            .setMessage("Không kiểm tra được bản cập nhật:\n" + message
                                    + "\n\nLink cập nhật hiện tại:\n" + updateUrl)
                            .setPositiveButton("Thử lại", new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    checkForAppUpdate(false);
                                }
                            })
                            .setNeutralButton("Đổi link cập nhật", new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    showSetUpdateUrlDialog(true);
                                }
                            })
                            .setNegativeButton("Đóng", null)
                            .show();
                }
            }
        });
    }

    private void showUpToDateDialog(AppUpdater.UpdateInfo remoteInfo) {
        if (!isActivitySafe()) {
            return;
        }
        final String verName = "v" + BuildConfig.VERSION_NAME;
        String changelog = (remoteInfo != null && !remoteInfo.changelog.isEmpty())
                ? "\n\n📋 Ghi chú bản " + verName + ":\n" + remoteInfo.changelog
                : "";
        new AlertDialog.Builder(this)
                .setTitle("Cập Nhật Ứng Dụng (" + verName + ")")
                .setMessage("Bạn đang dùng phiên bản mới nhất " + verName
                        + " (mã " + BuildConfig.VERSION_CODE + ").\n"
                        + "Tự động tải & cài đặt khi có bản mới: "
                        + (updatePrefs.isAutoUpdateEnabled() ? "ĐANG BẬT" : "ĐANG TẮT")
                        + "\n\n🔗 Link cập nhật:\n" + updatePrefs.getUpdateUrl()
                        + changelog)
                .setPositiveButton("Đổi link cập nhật", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        showSetUpdateUrlDialog(true);
                    }
                })
                .setNeutralButton("Nhật ký lỗi", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        startActivity(new Intent(MainActivity.this, ErrorLogActivity.class));
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void showUpdateAvailableDialog(final AppUpdater.UpdateInfo info) {
        if (!isActivitySafe()) {
            return;
        }
        String notes = info.changelog.isEmpty() ? "Cải thiện độ ổn định và nguồn phát." : info.changelog;
        new AlertDialog.Builder(this)
                .setTitle("Có bản cập nhật mới v" + info.versionName)
                .setMessage("Phiên bản hiện tại: v" + BuildConfig.VERSION_NAME
                        + "\nPhiên bản mới: v" + info.versionName + " (mã " + info.versionCode + ")\n\n"
                        + notes)
                .setPositiveButton("Tải & Cài đặt ngay", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        startApkDownloadAndInstall(info);
                    }
                })
                .setNeutralButton("Đổi link cập nhật", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        showSetUpdateUrlDialog(true);
                    }
                })
                .setNegativeButton("Để sau", null)
                .show();
    }

    private void showSetUpdateUrlDialog(final boolean checkAfterSave) {
        if (!isActivitySafe()) {
            return;
        }
        int pad = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 16, getResources().getDisplayMetrics());
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, pad / 2);

        TextView tvHint = new TextView(this);
        tvHint.setText("Nhập URL tệp version.json (mặc định GitHub FilmKit-4.4):");
        tvHint.setTextColor(ContextCompat.getColor(this, R.color.text_light_gray));
        tvHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        container.addView(tvHint);

        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setSingleLine(true);
        input.setText(updatePrefs.getUpdateUrl());
        input.setHint(AppUpdatePrefs.DEFAULT_UPDATE_URL);
        container.addView(input);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Link Cập Nhật Ứng Dụng")
                .setView(container)
                .setPositiveButton("Lưu & Kiểm tra", null)
                .setNeutralButton("Mặc định GitHub", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        updatePrefs.resetDefaultUpdateUrl();
                        Toast.makeText(MainActivity.this, "Đã khôi phục link GitHub mặc định", Toast.LENGTH_SHORT).show();
                        if (checkAfterSave) {
                            checkForAppUpdate(false);
                        }
                    }
                })
                .setNegativeButton("Hủy", null)
                .create();

        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                Button btnSave = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                if (btnSave != null) {
                    btnSave.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            String url = input.getText().toString().trim();
                            if (!AppUpdater.isValidHttpUrl(url)) {
                                input.setError("URL phải bắt đầu bằng https:// hoặc http://");
                                input.requestFocus();
                                return;
                            }
                            updatePrefs.setUpdateUrl(url);
                            dialog.dismiss();
                            if (checkAfterSave) {
                                checkForAppUpdate(false);
                            }
                        }
                    });
                }
                input.requestFocus();
            }
        });
        dialog.show();
    }

    private void startApkDownloadAndInstall(final AppUpdater.UpdateInfo info) {
        if (!isActivitySafe() || appUpdater == null || isDownloadingUpdate) {
            return;
        }
        isDownloadingUpdate = true;
        dismissUpdateProgressDialog();

        int pad = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 18, getResources().getDisplayMetrics());
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, pad / 2);

        if (!info.changelog.isEmpty()) {
            TextView tvNotes = new TextView(this);
            tvNotes.setText(info.changelog);
            tvNotes.setTextColor(ContextCompat.getColor(this, R.color.text_light_gray));
            tvNotes.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tvNotes.setPadding(0, 0, 0, pad / 2);
            container.addView(tvNotes);
        }

        final ProgressBar progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setIndeterminate(false);
        progressBar.setMax(100);
        progressBar.setProgress(0);
        container.addView(progressBar);

        final TextView tvProgress = new TextView(this);
        tvProgress.setText("Đang tải bản cài đặt v" + info.versionName + "... (0.0 MB)");
        tvProgress.setTextColor(ContextCompat.getColor(this, R.color.text_white));
        tvProgress.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tvProgress.setPadding(0, pad / 3, 0, 0);
        container.addView(tvProgress);

        updateProgressDialog = new AlertDialog.Builder(this)
                .setTitle("Tự động cập nhật v" + info.versionName)
                .setView(container)
                .setCancelable(false)
                .setNegativeButton("Hủy tải", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        isDownloadingUpdate = false;
                        if (appUpdater != null) {
                            appUpdater.cancelDownload();
                        }
                    }
                })
                .create();
        updateProgressDialog.show();

        appUpdater.downloadApk(this, info, new AppUpdater.DownloadCallback() {
            @Override
            public void onProgress(long downloadedBytes, long totalBytes) {
                if (!isActivitySafe()) {
                    return;
                }
                double dlMb = downloadedBytes / (1024.0 * 1024.0);
                if (totalBytes > 0) {
                    int pct = (int) Math.min(100L, (downloadedBytes * 100L) / totalBytes);
                    double totalMb = totalBytes / (1024.0 * 1024.0);
                    progressBar.setIndeterminate(false);
                    progressBar.setProgress(pct);
                    tvProgress.setText(String.format(Locale.US,
                            "Đang tải: %d%% (%.2f / %.2f MB)", pct, dlMb, totalMb));
                } else {
                    progressBar.setIndeterminate(true);
                    tvProgress.setText(String.format(Locale.US, "Đang tải: %.2f MB...", dlMb));
                }
            }

            @Override
            public void onSuccess(File apkFile) {
                isDownloadingUpdate = false;
                dismissUpdateProgressDialog();
                if (!isActivitySafe()) {
                    return;
                }
                try {
                    boolean launched = AppUpdater.installApk(MainActivity.this, apkFile);
                    if (launched) {
                        Toast.makeText(MainActivity.this,
                                "Đã tải xong v" + info.versionName + ", đang mở trình cài đặt...",
                                Toast.LENGTH_LONG).show();
                    } else {
                        pendingInstallApk = apkFile;
                        Toast.makeText(MainActivity.this,
                                "Vui lòng bật quyền 'Cài đặt ứng dụng không xác định' cho FilmKit, sau đó quay lại để cài đặt.",
                                Toast.LENGTH_LONG).show();
                    }
                } catch (Throwable t) {
                    AppErrorLogger.logError(MainActivity.this,
                            AppErrorLogger.CATEGORY_SOURCE,
                            "App Update Install",
                            t.getMessage() != null ? t.getMessage() : "Lỗi mở trình cài đặt APK",
                            android.util.Log.getStackTraceString(t));
                    Toast.makeText(MainActivity.this,
                            "Không thể mở trình cài đặt APK: " + t.getMessage(),
                            Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onError(String message) {
                isDownloadingUpdate = false;
                dismissUpdateProgressDialog();
                AppErrorLogger.logError(MainActivity.this,
                        AppErrorLogger.CATEGORY_SOURCE,
                        "App Update Download",
                        message != null ? message : "Lỗi tải APK",
                        "APK URL: " + info.apkUrl);
                if (isActivitySafe()) {
                    Toast.makeText(MainActivity.this,
                            "Tải cập nhật thất bại: " + message,
                            Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void dismissUpdateProgressDialog() {
        if (updateProgressDialog != null) {
            try {
                if (updateProgressDialog.isShowing()) {
                    updateProgressDialog.dismiss();
                }
            } catch (Throwable ignored) {
            }
            updateProgressDialog = null;
        }
    }

    private void showServerSelectionDialog() {
        if (!isActivitySafe()) {
            return;
        }
        final int[] dialogServerIds = {
                SERVER_PHIMAPI,
                SERVER_HHTM,
                SERVER_HH3DHAY,
                SERVER_YANHH3D_YOU,
                SERVER_TUTIEN,
                SERVER_TRAMHH3D,
                SERVER_PHIMMOI,
                SERVER_TVHAY
        };
        final String[] servers = {
                "🎬 PhimAPI / KKPhim (Kho Phim Tổng Hợp - phimapi.com)",
                "⛩️ HHTM.shop (Hoạt Hình Thuyết Minh & Vietsub 4K)",
                "🐲 HH3DHay.shop (Hoạt Hình 3D Thuyết Minh & Vietsub)",
                "🐼 YanHH3D.you (Hoạt Hình 3D - yanhh3d.you)",
                "🗡️ Tu Tiên TV (tutien.com.vn - M3U8 Trực Tiếp)",
                "🔥 Trạm HH3D (Hoạt Hình 3D - tramhh3d.biz)",
                "🎥 PhimMoi (Kho Phim HD & Chiếu Rạp - vsmov.com)",
                "📺 TVHay (Kho Phim Thuyết Minh & Lồng Tiếng - tvhay.buzz)"
        };

        int checkedItem = 0;
        for (int i = 0; i < dialogServerIds.length; i++) {
            if (dialogServerIds[i] == currentServer) {
                checkedItem = i;
                break;
            }
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Chọn Nguồn Phim Độc Lập (Server)");
        builder.setSingleChoiceItems(servers, checkedItem, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                if (which >= 0 && which < dialogServerIds.length) {
                    int selectedServer = dialogServerIds[which];
                    if (selectedServer != currentServer) {
                        currentServer = selectedServer;
                        applyServerChange();
                    }
                }
                dialog.dismiss();
            }
        });
        builder.setNegativeButton("Đóng", null);
        builder.show();
    }

    private void updateServerUi() {
        String ver = "v" + BuildConfig.VERSION_NAME;
        if (tvVersionTag != null)
            tvVersionTag.setText(ver);
        if (tvAppInfoVersion != null)
            tvAppInfoVersion.setText("FilmKit " + ver + " • Android 4.4 KitKat");

        if (currentServer == SERVER_PHIMAPI) {
            btnServerSelect.setText("Server: PhimAPI");
            tvSectionLatest.setText(R.string.section_latest);
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.VISIBLE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.VISIBLE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.VISIBLE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.VISIBLE);
            tvSectionThuyetMinh.setText(R.string.section_thuyet_minh);
            tvSectionLongTieng.setText(R.string.section_long_tieng);
            if (tvSectionAnimeTM != null)
                tvSectionAnimeTM.setText("🐉 Hoạt Hình 3D & Anime Thuyết Minh");
            if (tvSectionAnimeLT != null)
                tvSectionAnimeLT.setText("🔊 Hoạt Hình Lồng Tiếng Việt Tuyển Chọn");
            tvSectionSingle.setText(R.string.section_single);
            tvSectionSeries.setText(R.string.section_series);
            tvSectionAnime.setText(R.string.section_anime);
            setupCategoryChips(PHIMAPI_CATEGORIES);
        } else if (currentServer == SERVER_KKPHIM) {
            btnServerSelect.setText("Server: KKPhim");
            tvSectionLatest.setText("⚡ Phim Mới Cập Nhật (KKPhim)");
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.VISIBLE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.VISIBLE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.GONE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.GONE);
            tvSectionThuyetMinh.setText("🎙️ Phim Thuyết Minh (KKPhim)");
            tvSectionLongTieng.setText("🔊 Phim Lồng Tiếng (KKPhim)");
            tvSectionSingle.setText("🎬 Phim Lẻ Bom Tấn (KKPhim)");
            tvSectionSeries.setText("📺 Phim Bộ Đỉnh Cao (KKPhim)");
            tvSectionAnime.setText("🌸 Anime & Hoạt Hình (KKPhim)");
            setupCategoryChips(PHIMAPI_CATEGORIES);
        } else if (currentServer == SERVER_NGUONC) {
            btnServerSelect.setText("Server: Nguồn C");
            tvSectionLatest.setText("🌐 Phim Mới Cập Nhật (Nguồn C)");
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.GONE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.GONE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.GONE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.GONE);
            tvSectionSingle.setText("🎬 Phim Lẻ (Nguồn C)");
            tvSectionSeries.setText("📺 Phim Bộ (Nguồn C)");
            tvSectionAnime.setText("🌸 Hoạt Hình (Nguồn C)");
            setupCategoryChips(NGUONC_CATEGORIES);
        } else if (currentServer == SERVER_PHIMCHILL) {
            btnServerSelect.setText("Server: PhimChill");
            tvSectionLatest.setText("🍿 Phim Mới Cập Nhật (PhimChill)");
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.VISIBLE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.GONE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.GONE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.GONE);
            tvSectionThuyetMinh.setText("🎥 Phim Chiếu Rạp Đỉnh Cao (PhimChill)");
            tvSectionSingle.setText("🎬 Phim Lẻ Đặc Sắc (PhimChill)");
            tvSectionSeries.setText("📺 Phim Bộ Hot (PhimChill)");
            tvSectionAnime.setText("🌸 Hoạt Hình & Anime (PhimChill)");
            setupCategoryChips(PHIMCHILL_CATEGORIES);
        } else if (currentServer == SERVER_HHTM) {
            btnServerSelect.setText("Server: HHTM.shop");
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.GONE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.GONE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.VISIBLE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.GONE);
            tvSectionLatest.setText("⛩️ HHTM Mới Cập Nhật (Thuyết Minh 4K)");
            if (tvSectionAnimeTM != null)
                tvSectionAnimeTM.setText("🐉 Hoạt Hình 3D Thuyết Minh (HHTM.shop)");
            tvSectionSingle.setText("⚡ Huyền Huyễn & Tiên Hiệp (HHTM)");
            tvSectionSeries.setText("🗡️ Kiếm Hiệp & Trùng Sinh (HHTM)");
            tvSectionAnime.setText("🌸 Hoạt Hình 2D Thuyết Minh (HHTM)");
            setupCategoryChips(HHTM_CATEGORIES);
        } else if (currentServer == SERVER_YANHH3D) {
            btnServerSelect.setText("Server: YanHH3D");
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.GONE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.GONE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.VISIBLE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.GONE);
            tvSectionLatest.setText("🐉 3D Mới Cập Nhật (YanHH3D)");
            if (tvSectionAnimeTM != null)
                tvSectionAnimeTM.setText("🔥 Trùng Sinh 3D (YanHH3D)");
            tvSectionSingle.setText("Tu Tiên Đỉnh Cao (YanHH3D)");
            tvSectionSeries.setText("Kiếm Hiệp 3D (YanHH3D)");
            tvSectionAnime.setText("Tiên Hiệp & Trùng Sinh (YanHH3D)");
            setupCategoryChips(YANHH3D_CATEGORIES);
        } else if (currentServer == SERVER_3D_ANIMATION) {
            btnServerSelect.setText("Server: 3D & Tu Tiên");
            tvSectionLatest.setText("🐉 Hoạt Hình 3D Đỉnh Cao Mới Cập Nhật");
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.GONE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.GONE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.VISIBLE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.GONE);
            if (tvSectionAnimeTM != null)
                tvSectionAnimeTM.setText("🎙️ 3D Thuyết Minh (Tiên Nghịch, Đấu Phá...)");
            tvSectionSingle.setText("⚡ Tu Tiên & Tiên Hiệp 3D");
            tvSectionSeries.setText("🗡️ Kiếm Hiệp & Huyền Huyễn 3D");
            tvSectionAnime.setText("🐉 Trùng Sinh & Dị Giới 3D");
            setupCategoryChips(YANHH3D_CATEGORIES);
        } else if (currentServer == SERVER_THUYETMINH) {
            btnServerSelect.setText("Server: Thuyết Minh");
            tvSectionLatest.setText("🎙️ Phim Thuyết Minh Mới Cập Nhật");
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.VISIBLE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.GONE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.VISIBLE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.GONE);
            tvSectionThuyetMinh.setText("🎙️ Thuyết Minh Đỉnh Cao Tuyển Chọn");
            if (tvSectionAnimeTM != null)
                tvSectionAnimeTM.setText("🎙️ Hoạt Hình 3D & Anime Thuyết Minh");
            tvSectionSingle.setText("🎙️ Phim Lẻ Thuyết Minh");
            tvSectionSeries.setText("🎙️ Phim Bộ Thuyết Minh Hay");
            tvSectionAnime.setText("🎙️ Hoạt Hình Thuyết Minh");
            setupCategoryChips(PHIMAPI_CATEGORIES);
        } else if (currentServer == SERVER_LONGTIENG) {
            btnServerSelect.setText("Server: Lồng Tiếng");
            tvSectionLatest.setText("🔊 Phim Lồng Tiếng Việt Nam Mới");
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.GONE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.VISIBLE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.GONE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.VISIBLE);
            tvSectionLongTieng.setText("🔊 Lồng Tiếng Đặc Sắc Tuyển Chọn");
            if (tvSectionAnimeLT != null)
                tvSectionAnimeLT.setText("🔊 Hoạt Hình Lồng Tiếng Tuyển Chọn");
            tvSectionSingle.setText("🔊 Phim Lẻ Lồng Tiếng");
            tvSectionSeries.setText("🔊 Phim Bộ Lồng Tiếng Hay");
            tvSectionAnime.setText("🔊 Hoạt Hình Lồng Tiếng");
            setupCategoryChips(PHIMAPI_CATEGORIES);
        } else if (currentServer == SERVER_PHIMMOI) {
            btnServerSelect.setText("Server: PhimMoi");
            tvSectionLatest.setText("🍿 Phim Mới Cập Nhật (PhimMoi)");
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.GONE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.GONE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.GONE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.GONE);
            tvSectionSingle.setText("🎬 Phim Lẻ Đặc Sắc (PhimMoi)");
            tvSectionSeries.setText("📺 Phim Bộ Đỉnh Cao (PhimMoi)");
            tvSectionAnime.setText("🌸 Phim Hoạt Hình (PhimMoi)");
            setupCategoryChips(PHIMMOI_CATEGORIES);
        } else if (currentServer == SERVER_TVHAY) {
            btnServerSelect.setText("Server: TVHay");
            tvSectionLatest.setText("📺 Phim Mới Cập Nhật (TVHay)");
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.VISIBLE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.VISIBLE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.GONE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.GONE);
            tvSectionThuyetMinh.setText("🔥 TVHay Phim Hành Động Hot");
            tvSectionLongTieng.setText("🏮 TVHay Cổ Trang & Kiếm Hiệp");
            tvSectionSingle.setText("🎬 Phim Lẻ TVHay");
            tvSectionSeries.setText("📺 Phim Bộ TVHay");
            tvSectionAnime.setText("🌸 Phim Viễn Tưởng & Thần Thoại");
            setupCategoryChips(TVHAY_CATEGORIES);
        } else if (currentServer == SERVER_HHKUNGFU) {
            btnServerSelect.setText("Server: HHKungFu 4K");
            tvSectionLatest.setText("🐉 Hoạt Hình 3D Mới Cập Nhật (HHKungFu)");
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.GONE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.GONE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.VISIBLE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.GONE);
            if (tvSectionAnimeTM != null)
                tvSectionAnimeTM.setText("⚡ 3D & Tu Tiên Đỉnh Cao (HHKungFu)");
            tvSectionSingle.setText("🐉 Tiên Hiệp & Huyền Huyễn 4K");
            tvSectionSeries.setText("🗡️ Kiếm Hiệp & Võ Hiệp 4K");
            tvSectionAnime.setText("🐉 Trùng Sinh & Dị Giới 4K");
            setupCategoryChips(HHKUNGFU_CATEGORIES);
        } else if (currentServer == SERVER_HOATHINH3D) {
            btnServerSelect.setText("Server: Hoạt Hình 3D");
            tvSectionLatest.setText("🏯 Mới Cập Nhật (Hoạt Hình 3D)");
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.GONE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.GONE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.VISIBLE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.GONE);
            if (tvSectionAnimeTM != null)
                tvSectionAnimeTM.setText("⚡ Hoạt Hình 3D Tu Tiên (hoathinh3d.ee)");
            tvSectionSingle.setText("🐉 Tiên Hiệp & Huyền Huyễn");
            tvSectionSeries.setText("🗡️ Kiếm Hiệp");
            tvSectionAnime.setText("🐉 Trùng Sinh & Cổ Trang");
            setupCategoryChips(HHKUNGFU_CATEGORIES);
        } else if (currentServer == SERVER_HH3DHAY) {
            btnServerSelect.setText("Server: HH3DHay");
            tvSectionLatest.setText("🐲 Hoạt Hình Mới Cập Nhật (HH3DHay)");
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.GONE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.GONE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.VISIBLE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.GONE);
            if (tvSectionAnimeTM != null)
                tvSectionAnimeTM.setText("⛩️ Hoạt Hình 3D Chọn Lọc (HH3DHay)");
            tvSectionSingle.setText("⚡ Huyền Huyễn 4K");
            tvSectionSeries.setText("🗡️ Tiên Hiệp & Kiếm Hiệp");
            tvSectionAnime.setText("🌸 Hoạt Hình 2D");
            setupCategoryChips(HHTM_CATEGORIES);
        } else if (currentServer == SERVER_YANHH3D_YOU) {
            btnServerSelect.setText("Server: YanHH3D.you");
            tvSectionLatest.setText("🐼 Hoạt Hình Mới Cập Nhật (YanHH3D.you)");
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.GONE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.GONE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.VISIBLE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.GONE);
            if (tvSectionAnimeTM != null)
                tvSectionAnimeTM.setText("🐼 Hoạt Hình 3D (YanHH3D.you)");
            tvSectionSingle.setText("⚡ Huyền Huyễn");
            tvSectionSeries.setText("🗡️ Tiên Hiệp & Kiếm Hiệp");
            tvSectionAnime.setText("🌸 Hoạt Hình 2D");
            setupCategoryChips(HHTM_CATEGORIES);
        } else if (currentServer == SERVER_TUTIEN) {
            btnServerSelect.setText("Server: Tu Tiên TV");
            tvSectionLatest.setText("🗡️ Hoạt Hình Mới Cập Nhật (Tu Tiên TV)");
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.GONE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.GONE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.VISIBLE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.GONE);
            if (tvSectionAnimeTM != null)
                tvSectionAnimeTM.setText("🔥 Xem Nhiều Tuần (Tu Tiên TV)");
            tvSectionSingle.setText("⚡ Tiên Hiệp Chọn Lọc");
            tvSectionSeries.setText("🐉 Huyền Huyễn & Kiếm Hiệp");
            tvSectionAnime.setText("🏛️ Cổ Trang & Trùng Sinh");
            setupCategoryChips(TUTIEN_CATEGORIES);
        } else if (currentServer == SERVER_TRAMHH3D) {
            btnServerSelect.setText("Server: Trạm HH3D");
            tvSectionLatest.setText("🔥 Mới Cập Nhật (Trạm HH3D)");
            if (layoutSectionThuyetMinh != null)
                layoutSectionThuyetMinh.setVisibility(View.GONE);
            if (layoutSectionLongTieng != null)
                layoutSectionLongTieng.setVisibility(View.GONE);
            if (layoutSectionAnimeTM != null)
                layoutSectionAnimeTM.setVisibility(View.VISIBLE);
            if (layoutSectionAnimeLT != null)
                layoutSectionAnimeLT.setVisibility(View.GONE);
            if (tvSectionAnimeTM != null)
                tvSectionAnimeTM.setText("🐉 Hoạt Hình 3D (Trạm HH3D)");
            tvSectionSingle.setText("🎬 Phim Lẻ & OVA (Trạm HH3D)");
            tvSectionSeries.setText("✅ Phim Hoàn Thành");
            tvSectionAnime.setText("📺 Đề Xuất Mới");
            setupCategoryChips(TRAMHH3D_CATEGORIES);
        }
    }

    private void applyServerChange() {
        updateServerUi();

        // Clear current adapters
        latestAdapter.setMovies(new ArrayList<MovieItem>());
        if (thuyetMinhAdapter != null)
            thuyetMinhAdapter.setMovies(new ArrayList<MovieItem>());
        if (longTiengAdapter != null)
            longTiengAdapter.setMovies(new ArrayList<MovieItem>());
        if (animeTMAdapter != null)
            animeTMAdapter.setMovies(new ArrayList<MovieItem>());
        if (animeLTAdapter != null)
            animeLTAdapter.setMovies(new ArrayList<MovieItem>());
        singleAdapter.setMovies(new ArrayList<MovieItem>());
        seriesAdapter.setMovies(new ArrayList<MovieItem>());
        animeAdapter.setMovies(new ArrayList<MovieItem>());

        loadHomeData();
    }

    private void setupBottomNav() {
        navHome.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(0);
            }
        });

        navSearch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(1);
            }
        });

        navLibrary.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(2);
            }
        });

        if (railHome != null) {
            railHome.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchTab(0);
                }
            });
        }
        if (railSearch != null) {
            railSearch.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchTab(1);
                }
            });
        }
        if (railLibrary != null) {
            railLibrary.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchTab(2);
                }
            });
        }

        btnTopSearch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(1);
            }
        });

        btnTopLibrary.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(2);
            }
        });

        if (btnTopHistory != null) {
            btnTopHistory.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchTab(2);
                    if (btnTabHistory != null) {
                        btnTabHistory.performClick();
                    }
                }
            });
        }

        if (btnViewAllHistory != null) {
            btnViewAllHistory.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchTab(2);
                    if (btnTabHistory != null) {
                        btnTabHistory.performClick();
                    }
                }
            });
        }
    }

    private void switchTab(int tabIndex) {
        currentTab = tabIndex;
        int activeColor = ContextCompat.getColor(this, R.color.primary);
        int inactiveColor = ContextCompat.getColor(this, R.color.text_gray);

        viewHome.setVisibility(tabIndex == 0 ? View.VISIBLE : View.GONE);
        viewSearch.setVisibility(tabIndex == 1 ? View.VISIBLE : View.GONE);
        viewLibrary.setVisibility(tabIndex == 2 ? View.VISIBLE : View.GONE);

        // Nav Home
        ivNavHome.setColorFilter(tabIndex == 0 ? activeColor : inactiveColor);
        tvNavHome.setTextColor(tabIndex == 0 ? activeColor : inactiveColor);

        // Nav Search
        ivNavSearch.setColorFilter(tabIndex == 1 ? activeColor : inactiveColor);
        tvNavSearch.setTextColor(tabIndex == 1 ? activeColor : inactiveColor);

        // Nav Library
        ivNavLibrary.setColorFilter(tabIndex == 2 ? activeColor : inactiveColor);
        tvNavLibrary.setTextColor(tabIndex == 2 ? activeColor : inactiveColor);

        // TV Left Rail sync
        if (ivRailHome != null && tvRailHome != null) {
            ivRailHome.setColorFilter(tabIndex == 0 ? activeColor : inactiveColor);
            tvRailHome.setTextColor(tabIndex == 0 ? activeColor : inactiveColor);
        }
        if (ivRailSearch != null && tvRailSearch != null) {
            ivRailSearch.setColorFilter(tabIndex == 1 ? activeColor : inactiveColor);
            tvRailSearch.setTextColor(tabIndex == 1 ? activeColor : inactiveColor);
        }
        if (ivRailLibrary != null && tvRailLibrary != null) {
            ivRailLibrary.setColorFilter(tabIndex == 2 ? activeColor : inactiveColor);
            tvRailLibrary.setTextColor(tabIndex == 2 ? activeColor : inactiveColor);
        }

        if (tabIndex == 1) {
            refreshSearchHistoryChips();
            etSearch.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(etSearch, InputMethodManager.SHOW_IMPLICIT);
            }
        } else if (tabIndex == 2) {
            refreshLibraryData();
        }
    }

    private void setupContinueWatching() {
        if (rvContinueWatching == null)
            return;
        continueWatchingAdapter = new ContinueWatchingAdapter(this,
                new ContinueWatchingAdapter.OnContinueWatchingListener() {
                    @Override
                    public void onResumeWatch(WatchHistoryItem item) {
                        resumePlayback(item);
                    }

                    @Override
                    public void onRemoveWatch(WatchHistoryItem item, int position) {
                        if (item == null || position == RecyclerView.NO_POSITION
                                || position >= continueWatchingAdapter.getItemCount()) {
                            return;
                        }
                        dbHelper.deleteHistory(item.getSlug());
                        if (cloudSyncManager != null) {
                            cloudSyncManager.notifyHistoryDeletedLocally(item.getSlug());
                        }
                        continueWatchingAdapter.removeItem(position);
                        if (continueWatchingAdapter.getItemCount() == 0 && layoutSectionContinue != null) {
                            layoutSectionContinue.setVisibility(View.GONE);
                        }
                        refreshLibraryData();
                    }
                });
        rvContinueWatching.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvContinueWatching.setAdapter(continueWatchingAdapter);
        refreshContinueWatching();
    }

    private void refreshContinueWatching() {
        if (continueWatchingAdapter == null || layoutSectionContinue == null)
            return;
        List<WatchHistoryItem> historyList = dbHelper.getAllHistory();
        if (historyList != null && !historyList.isEmpty()) {
            continueWatchingAdapter.setHistoryList(historyList);
            layoutSectionContinue.setVisibility(View.VISIBLE);
        } else {
            layoutSectionContinue.setVisibility(View.GONE);
        }
    }

    private void resumePlayback(WatchHistoryItem item) {
        if (item == null)
            return;
        try {
            // Xóa cache tập/server của phim trước để tránh lẫn danh sách khi phát tiếp phim khác
            PlaybackDataHolder.getInstance().clear();

            String savedUrl = SourceUtils.unwrapDirectM3u8(item.getM3u8Url());
            String lowerSaved = savedUrl.toLowerCase(Locale.US);
            boolean needsFreshResolve = !SourceUtils.isDirectPlayableStream(savedUrl)
                    || lowerSaved.contains("streamrpt")
                    || lowerSaved.contains("fbcdn.net")
                    || lowerSaved.contains("tiktokcdn.com")
                    || lowerSaved.contains("hlsurl")
                    || lowerSaved.contains("hlshd01")
                    || lowerSaved.contains("hlshd02")
                    || lowerSaved.contains("vkuser.net")
                    || lowerSaved.contains("okcdn.ru")
                    || lowerSaved.contains("streamvsmov")
                    || lowerSaved.contains("x-expires=")
                    || lowerSaved.contains("expires=");
            if (needsFreshResolve) {
                openMovieDetail(item.getSlug());
                return;
            }

            Intent intent = new Intent(MainActivity.this, PlayerActivity.class);
            intent.putExtra(PlayerActivity.EXTRA_SLUG, item.getSlug());
            intent.putExtra(PlayerActivity.EXTRA_MOVIE_NAME, item.getMovieName());
            intent.putExtra(PlayerActivity.EXTRA_EPISODE_NAME, item.getEpisodeName());
            intent.putExtra(PlayerActivity.EXTRA_EPISODE_SLUG, item.getEpisodeSlug());
            intent.putExtra(PlayerActivity.EXTRA_M3U8_URL, savedUrl);
            intent.putExtra(PlayerActivity.EXTRA_POSTER_URL, item.getPosterUrl());
            intent.putExtra(PlayerActivity.EXTRA_START_POSITION, item.getPositionMs());
            startActivity(intent);
        } catch (Throwable t) {
            t.printStackTrace();
            AppErrorLogger.logError(this,
                    AppErrorLogger.CATEGORY_PLAYBACK,
                    "Resume Playback Error",
                    t.getMessage() != null ? t.getMessage() : "Không thể phát video",
                    android.util.Log.getStackTraceString(t));
            Toast.makeText(this, "Không thể phát video: " + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void setupAdapters() {
        MovieAdapter.OnMovieClickListener clickListener = new MovieAdapter.OnMovieClickListener() {
            @Override
            public void onMovieClick(MovieItem movie) {
                openMovieDetail(movie.getSlug());
            }
        };

        // Home Horizontal Recyclers
        latestAdapter = new MovieAdapter(this, false, clickListener);
        RecyclerView rvLatest = findViewById(R.id.rvLatest);
        rvLatest.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvLatest.setAdapter(latestAdapter);

        thuyetMinhAdapter = new MovieAdapter(this, false, clickListener);
        RecyclerView rvThuyetMinh = findViewById(R.id.rvThuyetMinh);
        if (rvThuyetMinh != null) {
            rvThuyetMinh.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
            rvThuyetMinh.setAdapter(thuyetMinhAdapter);
        }

        longTiengAdapter = new MovieAdapter(this, false, clickListener);
        RecyclerView rvLongTieng = findViewById(R.id.rvLongTieng);
        if (rvLongTieng != null) {
            rvLongTieng.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
            rvLongTieng.setAdapter(longTiengAdapter);
        }

        singleAdapter = new MovieAdapter(this, false, clickListener);
        RecyclerView rvSingle = findViewById(R.id.rvSingle);
        rvSingle.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvSingle.setAdapter(singleAdapter);

        seriesAdapter = new MovieAdapter(this, false, clickListener);
        RecyclerView rvSeries = findViewById(R.id.rvSeries);
        rvSeries.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvSeries.setAdapter(seriesAdapter);

        animeAdapter = new MovieAdapter(this, false, clickListener);
        RecyclerView rvAnime = findViewById(R.id.rvAnime);
        rvAnime.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvAnime.setAdapter(animeAdapter);

        animeTMAdapter = new MovieAdapter(this, false, clickListener);
        RecyclerView rvAnimeTM = findViewById(R.id.rvAnimeTM);
        if (rvAnimeTM != null) {
            rvAnimeTM.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
            rvAnimeTM.setAdapter(animeTMAdapter);
        }

        animeLTAdapter = new MovieAdapter(this, false, clickListener);
        RecyclerView rvAnimeLT = findViewById(R.id.rvAnimeLT);
        if (rvAnimeLT != null) {
            rvAnimeLT.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
            rvAnimeLT.setAdapter(animeLTAdapter);
        }

        // Search Results
        int gridSpan = calculateAdaptiveGridSpan();
        searchAdapter = new MovieAdapter(this, true, clickListener);
        rvSearchResults.setLayoutManager(new GridLayoutManager(this, gridSpan));
        rvSearchResults.setAdapter(searchAdapter);

        // Favorites
        favoritesAdapter = new MovieAdapter(this, true, clickListener);
        rvFavorites.setLayoutManager(new GridLayoutManager(this, gridSpan));
        rvFavorites.setAdapter(favoritesAdapter);

        // History
        historyAdapter = new HistoryAdapter(this, new HistoryAdapter.OnHistoryActionListener() {
            @Override
            public void onResume(WatchHistoryItem item) {
                resumePlayback(item);
            }

            @Override
            public void onDelete(WatchHistoryItem item, int position) {
                if (item == null || position == RecyclerView.NO_POSITION
                        || position >= historyAdapter.getItemCount()) {
                    return;
                }
                dbHelper.deleteHistory(item.getSlug());
                if (cloudSyncManager != null) {
                    cloudSyncManager.notifyHistoryDeletedLocally(item.getSlug());
                }
                historyAdapter.removeItem(position);
                if (historyAdapter.getItemCount() == 0) {
                    tvEmptyHistory.setVisibility(View.VISIBLE);
                }
            }
        });
        rvHistory.setLayoutManager(new LinearLayoutManager(this));
        rvHistory.setAdapter(historyAdapter);
    }

    private void setupSearch() {
        setupCategoryChips(PHIMAPI_CATEGORIES);

        etSearch.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH ||
                        (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                                && event.getAction() == KeyEvent.ACTION_DOWN)) {
                    String query = etSearch.getText().toString().trim();
                    if (!query.isEmpty()) {
                        searchMovies(query);
                        hideKeyboard();
                    }
                    return true;
                }
                return false;
            }
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                btnClearSearch.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        btnClearSearch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                unifiedSearchCoordinator.cancel();
                etSearch.setText("");
                lastSearchQuery = "";
                currentSearchPage = 1;
                searchAdapter.setMovies(new ArrayList<MovieItem>());
                tvSearchStatus.setVisibility(View.GONE);
                if (btnLoadMoreSearch != null) {
                    btnLoadMoreSearch.setVisibility(View.GONE);
                }
            }
        });

        if (btnSearchScope != null) {
            updateSearchScopeButton();
            btnSearchScope.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    unifiedSearchAllSources = !unifiedSearchAllSources;
                    updateSearchScopeButton();
                    String cur = etSearch.getText().toString().trim();
                    if (!cur.isEmpty()) {
                        searchMovies(cur);
                    }
                }
            });
        }

        if (btnClearSearchHistory != null) {
            btnClearSearchHistory.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dbHelper.clearSearchHistory();
                    refreshSearchHistoryChips();
                }
            });
        }

        if (btnLoadMoreSearch != null) {
            btnLoadMoreSearch.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    loadNextSearchPage();
                }
            });
        }
        refreshSearchHistoryChips();
    }

    private void updateSearchScopeButton() {
        if (btnSearchScope == null) return;
        if (unifiedSearchAllSources) {
            btnSearchScope.setText("🌐 8 nguồn");
            btnSearchScope.setBackgroundResource(R.drawable.bg_button_primary);
        } else {
            btnSearchScope.setText("🎯 Server này");
            btnSearchScope.setBackgroundResource(R.drawable.bg_button_secondary);
        }
    }

    private void refreshSearchHistoryChips() {
        if (layoutSearchHistory == null || rvSearchHistory == null || dbHelper == null) return;
        List<String> queries = dbHelper.getRecentSearchQueries(10);
        if (queries.isEmpty()) {
            layoutSearchHistory.setVisibility(View.GONE);
            return;
        }
        layoutSearchHistory.setVisibility(View.VISIBLE);
        if (rvSearchHistory.getLayoutManager() == null) {
            rvSearchHistory.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        }
        searchHistoryAdapter = new CategoryChipAdapter(this, queries, new CategoryChipAdapter.OnChipClickListener() {
            @Override
            public void onChipClick(String chipName, int position) {
                if (etSearch != null) {
                    etSearch.setText(chipName);
                    etSearch.setSelection(chipName.length());
                }
                searchMovies(chipName);
                hideKeyboard();
            }
        });
        rvSearchHistory.setAdapter(searchHistoryAdapter);
    }

    private int calculateAdaptiveGridSpan() {
        int widthDp = getResources().getConfiguration().screenWidthDp;
        if (widthDp >= 900) return 6;
        if (widthDp >= 640) return 5;
        if (widthDp >= 480) return 4;
        return 3;
    }

    private void applyResponsiveLayoutMode() {
        int widthDp = getResources().getConfiguration().screenWidthDp;
        boolean isWideOrTv = widthDp >= 600
                || getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        if (tvNavRail != null) {
            tvNavRail.setVisibility(isWideOrTv ? View.VISIBLE : View.GONE);
        }
        if (bottomNavBar != null) {
            bottomNavBar.setVisibility(isWideOrTv ? View.GONE : View.VISIBLE);
        }
        int span = calculateAdaptiveGridSpan();
        if (rvSearchResults != null && rvSearchResults.getLayoutManager() instanceof GridLayoutManager) {
            ((GridLayoutManager) rvSearchResults.getLayoutManager()).setSpanCount(span);
        }
        if (rvFavorites != null && rvFavorites.getLayoutManager() instanceof GridLayoutManager) {
            ((GridLayoutManager) rvFavorites.getLayoutManager()).setSpanCount(span);
        }
    }

    private void runSourceHealthCheckDialog() {
        if (!isActivitySafe()) return;
        Toast.makeText(this, "Đang kiểm tra kết nối tới 8 nguồn phim & Firebase...", Toast.LENGTH_SHORT).show();
        sourceHealthChecker.checkAllAsync(new SourceHealthChecker.Callback() {
            @Override
            public void onComplete(List<SourceHealthChecker.SourceStatus> statuses) {
                if (!isActivitySafe()) return;
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("🩺 Tình trạng Nguồn Phim & Đồng bộ")
                        .setMessage(SourceHealthChecker.formatReport(statuses))
                        .setPositiveButton("Kiểm tra lại", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                runSourceHealthCheckDialog();
                            }
                        })
                        .setNegativeButton("Đóng", null)
                        .show();
            }
        });
    }

    private void loadNextSearchPage() {
        if (lastSearchQuery == null || lastSearchQuery.isEmpty()) return;
        final int nextPage = currentSearchPage + 1;
        if (btnLoadMoreSearch != null) {
            btnLoadMoreSearch.setEnabled(false);
            btnLoadMoreSearch.setText("Đang tải trang " + nextPage + "...");
        }
        ApiClient.ApiCallback<List<MovieItem>> pageCb = new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe()) return;
                if (btnLoadMoreSearch != null) {
                    btnLoadMoreSearch.setEnabled(true);
                    btnLoadMoreSearch.setText("➕ Tải thêm phim (Trang tiếp)");
                }
                if (result != null && !result.isEmpty()) {
                    currentSearchPage = nextPage;
                    searchAdapter.addMovies(result);
                    tvSearchStatus.setText("Đã tải " + searchAdapter.getItemCount()
                            + " kết quả cho \"" + lastSearchQuery + "\" (Trang " + currentSearchPage + ")");
                } else {
                    if (btnLoadMoreSearch != null) {
                        btnLoadMoreSearch.setVisibility(View.GONE);
                    }
                    Toast.makeText(MainActivity.this, "Đã hiển thị hết kết quả", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe()) return;
                if (btnLoadMoreSearch != null) {
                    btnLoadMoreSearch.setEnabled(true);
                    btnLoadMoreSearch.setText("➕ Tải thêm phim (Trang tiếp)");
                }
                Toast.makeText(MainActivity.this, "Không tải thêm được: " + errorMessage, Toast.LENGTH_SHORT).show();
            }
        };
        if (currentServer == SERVER_PHIMMOI) {
            PhimMoiClient.getInstance().searchMovies(lastSearchQuery, nextPage, pageCb);
        } else {
            ApiClient.getInstance().searchMovies(lastSearchQuery, nextPage, pageCb);
        }
    }

    private void setupCategoryChips(final List<String> categories) {
        categoryChipAdapter = new CategoryChipAdapter(this, categories, new CategoryChipAdapter.OnChipClickListener() {
            @Override
            public void onChipClick(String chipName, int position) {
                if (currentServer == SERVER_HHTM || currentServer == SERVER_HH3DHAY
                        || currentServer == SERVER_YANHH3D_YOU) {
                    HHTMClient client = currentServer == SERVER_HH3DHAY
                            ? HHTMClient.getHh3dHayInstance()
                            : (currentServer == SERVER_YANHH3D_YOU ? HHTMClient.getYanHh3dYouInstance() : HHTMClient.getInstance());
                    String label = currentServer == SERVER_HH3DHAY ? "HH3DHay.shop"
                            : (currentServer == SERVER_YANHH3D_YOU ? "YanHH3D.you" : "HHTM.shop");
                    etSearch.setText(chipName);
                    if (position == 0) {
                        loadHhtmFamilyCategory(client, label, "moi-cap-nhat");
                    } else {
                        loadHhtmFamilyCategory(client, label, chipName);
                    }
                } else if (currentServer == SERVER_YANHH3D) {
                    // YanHH3D categories
                    etSearch.setText(chipName);
                    if (position == 0) {
                        loadYanHH3DCategory("", "Tất cả 3D");
                    } else if ("Tu Tiên".equalsIgnoreCase(chipName)) {
                        loadYanHH3DCategory("tu-tien", chipName);
                    } else if ("Kiếm Hiệp".equalsIgnoreCase(chipName)) {
                        loadYanHH3DCategory("kiem-hiep", chipName);
                    } else if ("Tiên Hiệp".equalsIgnoreCase(chipName)) {
                        loadYanHH3DCategory("tien-hiep", chipName);
                    } else if ("Trùng Sinh".equalsIgnoreCase(chipName)) {
                        loadYanHH3DCategory("trung-sinh", chipName);
                    } else if ("Cổ Trang".equalsIgnoreCase(chipName)) {
                        loadYanHH3DCategory("co-trang", chipName);
                    } else if ("Đô Thị".equalsIgnoreCase(chipName)) {
                        loadYanHH3DCategory("do-thi", chipName);
                    } else if ("Hài Hước".equalsIgnoreCase(chipName)) {
                        loadYanHH3DCategory("hai-huoc", chipName);
                    } else if ("Xuyên Không".equalsIgnoreCase(chipName)) {
                        loadYanHH3DCategory("xuyen-khong", chipName);
                    } else {
                        searchMovies(chipName);
                    }
                } else if (currentServer == SERVER_PHIMMOI) {
                    etSearch.setText(chipName);
                    if (position == 0 || "Tất cả".equalsIgnoreCase(chipName)) {
                        etSearch.setText("");
                        loadPhimMoiCategory("", "Tất cả");
                    } else if ("Phim Lẻ".equalsIgnoreCase(chipName)) {
                        loadPhimMoiCategory("phim-le", chipName);
                    } else if ("Phim Bộ".equalsIgnoreCase(chipName)) {
                        loadPhimMoiCategory("phim-bo", chipName);
                    } else if ("Hoạt Hình".equalsIgnoreCase(chipName)) {
                        loadPhimMoiCategory("hoat-hinh", chipName);
                    } else if ("Hành Động".equalsIgnoreCase(chipName)) {
                        loadPhimMoiCategory("hanh-dong", chipName);
                    } else if ("Cổ Trang".equalsIgnoreCase(chipName)) {
                        loadPhimMoiCategory("co-trang", chipName);
                    } else if ("Tình Cảm".equalsIgnoreCase(chipName)) {
                        loadPhimMoiCategory("lang-man", chipName);
                    } else if ("Kinh Dị".equalsIgnoreCase(chipName)) {
                        loadPhimMoiCategory("kinh-di", chipName);
                    } else if ("Viễn Tưởng".equalsIgnoreCase(chipName)) {
                        loadPhimMoiCategory("khoa-hoc-vien-tuong", chipName);
                    } else if ("Võ Thuật".equalsIgnoreCase(chipName)) {
                        loadPhimMoiCategory("vo-thuat", chipName);
                    } else if ("Hài Hước".equalsIgnoreCase(chipName)) {
                        loadPhimMoiCategory("hai", chipName);
                    } else {
                        searchMovies(chipName);
                    }
                } else if (currentServer == SERVER_TVHAY) {
                    etSearch.setText(chipName);
                    if (position == 0 || "Phim Mới".equalsIgnoreCase(chipName)) {
                        loadTVHayCategory("phim-moi", chipName);
                    } else if ("Phim Bộ".equalsIgnoreCase(chipName)) {
                        loadTVHayCategory("phim-bo", chipName);
                    } else if ("Phim Lẻ".equalsIgnoreCase(chipName)) {
                        loadTVHayCategory("phim-le", chipName);
                    } else if ("Hành Động".equalsIgnoreCase(chipName)) {
                        loadTVHayCategory("the-loai/hanh-dong", chipName);
                    } else if ("Cổ Trang".equalsIgnoreCase(chipName)) {
                        loadTVHayCategory("the-loai/co-trang", chipName);
                    } else if ("Võ Thuật".equalsIgnoreCase(chipName)) {
                        loadTVHayCategory("the-loai/vo-thuat", chipName);
                    } else if ("Viễn Tưởng".equalsIgnoreCase(chipName)) {
                        loadTVHayCategory("the-loai/vien-tuong", chipName);
                    } else if ("Tình Cảm".equalsIgnoreCase(chipName)) {
                        loadTVHayCategory("the-loai/tinh-cam", chipName);
                    } else if ("Hài Hước".equalsIgnoreCase(chipName)) {
                        loadTVHayCategory("the-loai/hai-huoc", chipName);
                    } else if ("Kinh Dị".equalsIgnoreCase(chipName)) {
                        loadTVHayCategory("the-loai/kinh-di", chipName);
                    } else if ("Thần Thoại".equalsIgnoreCase(chipName)) {
                        loadTVHayCategory("the-loai/than-thoai", chipName);
                    } else {
                        searchMovies(chipName);
                    }
                } else if (currentServer == SERVER_HHKUNGFU || currentServer == SERVER_HOATHINH3D) {
                    HHKungFuClient client = currentServer == SERVER_HOATHINH3D
                            ? HHKungFuClient.getHoatHinh3dInstance() : HHKungFuClient.getInstance();
                    String label = currentServer == SERVER_HOATHINH3D ? "Hoạt Hình 3D" : "HHKungFu";
                    etSearch.setText(chipName);
                    if (position == 0 || "Mới Cập Nhật".equalsIgnoreCase(chipName)) {
                        loadHHKungFuFamilyCategory(client, label, "moi-cap-nhat", chipName);
                    } else if ("Hoạt Hình 3D".equalsIgnoreCase(chipName)) {
                        loadHHKungFuFamilyCategory(client, label, "3d", chipName);
                    } else if ("Tu Tiên".equalsIgnoreCase(chipName)) {
                        loadHHKungFuFamilyCategory(client, label, "tu-tien", chipName);
                    } else if ("Huyền Huyễn".equalsIgnoreCase(chipName)) {
                        loadHHKungFuFamilyCategory(client, label, "huyen-huyen", chipName);
                    } else if ("Tiên Hiệp".equalsIgnoreCase(chipName)) {
                        loadHHKungFuFamilyCategory(client, label, "tien-hiep", chipName);
                    } else if ("Kiếm Hiệp".equalsIgnoreCase(chipName)) {
                        loadHHKungFuFamilyCategory(client, label, "kiem-hiep", chipName);
                    } else if ("Trùng Sinh".equalsIgnoreCase(chipName)) {
                        loadHHKungFuFamilyCategory(client, label, "trung-sinh", chipName);
                    } else if ("Xuyên Không".equalsIgnoreCase(chipName)) {
                        loadHHKungFuFamilyCategory(client, label, "xuyen-khong", chipName);
                    } else if ("Cổ Trang".equalsIgnoreCase(chipName)) {
                        loadHHKungFuFamilyCategory(client, label, "co-trang", chipName);
                    } else {
                        searchMovies(chipName);
                    }
                } else if (currentServer == SERVER_TUTIEN) {
                    etSearch.setText(chipName);
                    loadTuTienCategory(chipName);
                } else if (currentServer == SERVER_TRAMHH3D) {
                    etSearch.setText(chipName);
                    loadTramHH3DCategory(chipName);
                } else if (currentServer == SERVER_NGUONC) {
                    etSearch.setText(chipName);
                    if (position == 0 || "Phim Mới".equalsIgnoreCase(chipName)) {
                        etSearch.setText("");
                        loadNguonCCategory("phim-moi", chipName);
                    } else if ("Phim Lẻ".equalsIgnoreCase(chipName)) {
                        loadCuratedCategory("phim-le", chipName);
                    } else if ("Phim Bộ".equalsIgnoreCase(chipName)) {
                        loadCuratedCategory("phim-bo", chipName);
                    } else if ("Hoạt Hình".equalsIgnoreCase(chipName)) {
                        loadCuratedCategory("hoat-hinh", chipName);
                    } else if ("Hành Động".equalsIgnoreCase(chipName)) {
                        loadNguonCCategory("hanh-dong", chipName);
                    } else if ("Tình Cảm".equalsIgnoreCase(chipName)) {
                        loadNguonCCategory("tinh-cam", chipName);
                    } else if ("Cổ Trang".equalsIgnoreCase(chipName)) {
                        loadNguonCCategory("co-trang", chipName);
                    } else if ("Kinh Dị".equalsIgnoreCase(chipName)) {
                        loadNguonCCategory("kinh-di", chipName);
                    } else if ("Hài Hước".equalsIgnoreCase(chipName)) {
                        loadNguonCCategory("phim-hai", chipName);
                    } else {
                        searchMovies(chipName);
                    }
                } else if (currentServer == SERVER_PHIMCHILL) {
                    etSearch.setText(chipName);
                    if (position == 0 || "Phim Mới".equalsIgnoreCase(chipName)) {
                        etSearch.setText("");
                        loadPhimChillCategory("phim-moi", chipName);
                    } else if ("Phim Lẻ".equalsIgnoreCase(chipName)) {
                        loadPhimChillCategory("phim-le", chipName);
                    } else if ("Phim Bộ".equalsIgnoreCase(chipName)) {
                        loadPhimChillCategory("phim-bo", chipName);
                    } else if ("Chiếu Rạp".equalsIgnoreCase(chipName)) {
                        loadPhimChillCategory("phim-chieu-rap", chipName);
                    } else if ("Hoạt Hình".equalsIgnoreCase(chipName)) {
                        loadPhimChillCategory("hoat-hinh", chipName);
                    } else if ("Hành Động".equalsIgnoreCase(chipName)) {
                        loadPhimChillCategory("hanh-dong", chipName);
                    } else if ("Tình Cảm".equalsIgnoreCase(chipName)) {
                        loadPhimChillCategory("tinh-cam", chipName);
                    } else if ("Cổ Trang".equalsIgnoreCase(chipName)) {
                        loadPhimChillCategory("co-trang", chipName);
                    } else if ("Kinh Dị".equalsIgnoreCase(chipName)) {
                        loadPhimChillCategory("kinh-di", chipName);
                    } else {
                        searchMovies(chipName);
                    }
                } else {
                    etSearch.setText(chipName);
                    if (position == 0) {
                        etSearch.setText("");
                        searchMovies("phim");
                    } else if (chipName.contains("HH 3D") || chipName.contains("3D Thuyết Minh")) {
                        loadCurated3DCategory(chipName);
                    } else if (chipName.contains("Hoạt Hình TM")) {
                        loadCuratedAnimeTMCategory(chipName);
                    } else if (chipName.contains("Hoạt Hình LT")) {
                        loadCuratedAnimeLTCategory(chipName);
                    } else if (chipName.contains("Thuyết Minh")) {
                        loadCuratedCategory("thuyet-minh", chipName);
                    } else if (chipName.contains("Lồng Tiếng")) {
                        loadCuratedCategory("long-tieng", chipName);
                    } else if (chipName.contains("Anime") || "Hoạt Hình".equalsIgnoreCase(chipName)) {
                        loadCuratedCategory("hoat-hinh", chipName);
                    } else if ("Phim Lẻ".equalsIgnoreCase(chipName)) {
                        loadCuratedCategory("phim-le", chipName);
                    } else if ("Phim Bộ".equalsIgnoreCase(chipName)) {
                        loadCuratedCategory("phim-bo", chipName);
                    } else if ("Hành Động".equalsIgnoreCase(chipName)) {
                        loadCuratedCategory("the-loai/hanh-dong", chipName);
                    } else if ("Cổ Trang".equalsIgnoreCase(chipName)) {
                        loadCuratedCategory("the-loai/co-trang", chipName);
                    } else if ("Kiếm Hiệp".equalsIgnoreCase(chipName)) {
                        loadCuratedCategory("the-loai/vo-thuat", chipName);
                    } else if ("Chiếu Rạp".equalsIgnoreCase(chipName)) {
                        loadCuratedCategory("phim-chieu-rap", chipName);
                    } else {
                        searchMovies(chipName);
                    }
                }
            }
        });
        rvCategoryChips.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvCategoryChips.setAdapter(categoryChipAdapter);
    }

    private void loadCuratedCategory(String type, final String title) {
        pbLoading.setVisibility(View.VISIBLE);
        tvSearchStatus.setText("Đang tải danh sách " + title + "...");
        tvSearchStatus.setVisibility(View.VISIBLE);

        ApiClient.ApiCallback<List<MovieItem>> callback = new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                searchAdapter.setMovies(result);
                if (result.isEmpty()) {
                    tvSearchStatus.setText("Không có kết quả nào cho " + title);
                } else {
                    tvSearchStatus.setText("Kết quả: " + result.size() + " phim " + title);
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                tvSearchStatus.setText("Lỗi tải " + title + ": " + errorMessage);
            }
        };

        if ("thuyet-minh".equals(type)) {
            ApiClient.getInstance().getThuyetMinhMovies(1, callback);
        } else if ("long-tieng".equals(type)) {
            ApiClient.getInstance().getLongTiengMovies(1, callback);
        } else if ("phim-le".equals(type)) {
            if (currentServer == SERVER_NGUONC) {
                NguonCClient.getInstance().getSingleMovies(1, callback);
            } else if (currentServer == SERVER_PHIMCHILL) {
                PhimChillClient.getInstance().getSingleMovies(callback);
            } else if (currentServer == SERVER_PHIMMOI) {
                PhimMoiClient.getInstance().getSingleMovies(1, callback);
            } else {
                ApiClient.getInstance().getSingleMovies(1, callback);
            }
        } else if ("phim-bo".equals(type)) {
            if (currentServer == SERVER_NGUONC) {
                NguonCClient.getInstance().getSeriesMovies(1, callback);
            } else if (currentServer == SERVER_PHIMCHILL) {
                PhimChillClient.getInstance().getSeriesMovies(callback);
            } else if (currentServer == SERVER_PHIMMOI) {
                PhimMoiClient.getInstance().getSeriesMovies(1, callback);
            } else {
                ApiClient.getInstance().getSeriesMovies(1, callback);
            }
        } else if ("hoat-hinh".equals(type)) {
            if (currentServer == SERVER_NGUONC) {
                NguonCClient.getInstance().getAnimeMovies(1, callback);
            } else if (currentServer == SERVER_PHIMCHILL) {
                PhimChillClient.getInstance().getAnimeMovies(callback);
            } else if (currentServer == SERVER_PHIMMOI) {
                PhimMoiClient.getInstance().getAnimeMovies(1, callback);
            } else {
                ApiClient.getInstance().getAnimeMovies(1, callback);
            }
        } else if ("phim-chieu-rap".equals(type)) {
            ApiClient.getInstance().getTheaterMovies(1, callback);
        } else if (type != null && type.startsWith("the-loai/")) {
            ApiClient.getInstance().getCategoryMovies(type.substring("the-loai/".length()), 1, callback);
        } else {
            searchMovies(title);
        }
    }

    private void loadCurated3DCategory(final String title) {
        pbLoading.setVisibility(View.VISIBLE);
        tvSearchStatus.setText("Đang tải " + title + "...");
        tvSearchStatus.setVisibility(View.VISIBLE);

        ApiClient.getInstance().getAnime3DMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                searchAdapter.setMovies(result);
                tvSearchStatus.setText("Tuyển chọn " + result.size() + " siêu phẩm 3D đỉnh cao");
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                tvSearchStatus.setText("Lỗi tải 3D: " + errorMessage);
            }
        });
    }

    private void loadCuratedAnimeTMCategory(final String title) {
        pbLoading.setVisibility(View.VISIBLE);
        tvSearchStatus.setText("Đang tải danh sách " + title + "...");
        tvSearchStatus.setVisibility(View.VISIBLE);

        ApiClient.getInstance().getAnimeThuyetMinhMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                searchAdapter.setMovies(result);
                tvSearchStatus.setText("Tìm thấy " + result.size() + " phim hoạt hình thuyết minh");
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                tvSearchStatus.setText("Lỗi tải: " + errorMessage);
            }
        });
    }

    private void loadCuratedAnimeLTCategory(final String title) {
        pbLoading.setVisibility(View.VISIBLE);
        tvSearchStatus.setText("Đang tải danh sách " + title + "...");
        tvSearchStatus.setVisibility(View.VISIBLE);

        ApiClient.getInstance().getAnimeLongTiengMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                searchAdapter.setMovies(result);
                tvSearchStatus.setText("Tìm thấy " + result.size() + " phim hoạt hình lồng tiếng");
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                tvSearchStatus.setText("Lỗi tải: " + errorMessage);
            }
        });
    }

    private void loadYanHH3DCategory(String categorySlug, final String catName) {
        pbLoading.setVisibility(View.VISIBLE);
        tvSearchStatus.setVisibility(View.VISIBLE);
        tvSearchStatus.setText("Đang tải danh mục " + catName + " từ YanHH3D...");

        ApiClient.ApiCallback<List<MovieItem>> callback = new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                List<MovieItem> safeList = result != null ? result : new ArrayList<MovieItem>();
                searchAdapter.setMovies(safeList);
                tvSearchStatus.setText("Tìm thấy " + safeList.size() + " phim thể loại " + catName);
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                tvSearchStatus.setText("Lỗi tải thể loại: " + errorMessage);
            }
        };

        if (categorySlug == null || categorySlug.isEmpty()) {
            YanHH3DClient.getInstance().getHomepageMovies(callback);
        } else {
            YanHH3DClient.getInstance().getCategoryMovies(categorySlug, callback);
        }
    }

    private void loadPhimMoiCategory(String slug, final String catName) {
        pbLoading.setVisibility(View.VISIBLE);
        tvSearchStatus.setVisibility(View.VISIBLE);
        tvSearchStatus.setText("Đang tải danh mục " + catName + " từ PhimMoi...");

        ApiClient.ApiCallback<List<MovieItem>> callback = new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                searchAdapter.setMovies(result);
                if (result.isEmpty()) {
                    tvSearchStatus.setText("Không có kết quả nào cho " + catName);
                } else {
                    tvSearchStatus.setText("Tìm thấy " + result.size() + " phim thể loại " + catName + " (PhimMoi)");
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                tvSearchStatus.setText("Lỗi tải thể loại: " + errorMessage);
            }
        };

        if (slug == null || slug.isEmpty()) {
            PhimMoiClient.getInstance().getLatestMovies(1, callback);
        } else if ("phim-le".equals(slug)) {
            PhimMoiClient.getInstance().getSingleMovies(1, callback);
        } else if ("phim-bo".equals(slug)) {
            PhimMoiClient.getInstance().getSeriesMovies(1, callback);
        } else if ("hoat-hinh".equals(slug)) {
            PhimMoiClient.getInstance().getAnimeMovies(1, callback);
        } else {
            PhimMoiClient.getInstance().getCategoryMovies(slug, 1, callback);
        }
    }

    private void loadTVHayCategory(String slug, final String catName) {
        pbLoading.setVisibility(View.VISIBLE);
        tvSearchStatus.setVisibility(View.VISIBLE);
        tvSearchStatus.setText("Đang tải danh mục " + catName + " từ TVHay...");

        TVHayClient.getInstance().getCategoryMovies(slug, 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                searchAdapter.setMovies(result);
                if (result.isEmpty()) {
                    tvSearchStatus.setText("Không có kết quả nào cho " + catName);
                } else {
                    tvSearchStatus.setText("Tìm thấy " + result.size() + " phim thể loại " + catName + " (TVHay)");
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                tvSearchStatus.setText("Lỗi tải thể loại: " + errorMessage);
            }
        });
    }

    private void loadNguonCCategory(String slug, final String catName) {
        pbLoading.setVisibility(View.VISIBLE);
        tvSearchStatus.setVisibility(View.VISIBLE);
        tvSearchStatus.setText("Đang tải danh mục " + catName + " từ Nguồn C...");

        ApiClient.ApiCallback<List<MovieItem>> callback = new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe()) return;
                pbLoading.setVisibility(View.GONE);
                searchAdapter.setMovies(result);
                if (result.isEmpty()) {
                    tvSearchStatus.setText("Không có kết quả nào cho " + catName);
                } else {
                    tvSearchStatus.setText("Tìm thấy " + result.size() + " phim thể loại " + catName + " (Nguồn C)");
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe()) return;
                pbLoading.setVisibility(View.GONE);
                tvSearchStatus.setText("Lỗi tải thể loại: " + errorMessage);
            }
        };

        if (slug == null || slug.isEmpty() || "phim-moi".equals(slug)) {
            NguonCClient.getInstance().getLatestMovies(1, callback);
        } else {
            NguonCClient.getInstance().getCategoryMovies(slug, 1, callback);
        }
    }

    private void loadPhimChillCategory(String slug, final String catName) {
        pbLoading.setVisibility(View.VISIBLE);
        tvSearchStatus.setVisibility(View.VISIBLE);
        tvSearchStatus.setText("Đang tải danh mục " + catName + " từ PhimChill...");

        PhimChillClient.getInstance().getCategoryMovies(slug, 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe()) return;
                pbLoading.setVisibility(View.GONE);
                searchAdapter.setMovies(result);
                if (result.isEmpty()) {
                    tvSearchStatus.setText("Không có kết quả nào cho " + catName);
                } else {
                    tvSearchStatus.setText("Tìm thấy " + result.size() + " phim thể loại " + catName + " (PhimChill)");
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe()) return;
                pbLoading.setVisibility(View.GONE);
                tvSearchStatus.setText("Lỗi tải thể loại: " + errorMessage);
            }
        });
    }

    private void loadHHKungFuFamilyCategory(HHKungFuClient client, final String sourceLabel,
                                            String slug, final String catName) {
        pbLoading.setVisibility(View.VISIBLE);
        tvSearchStatus.setVisibility(View.VISIBLE);
        tvSearchStatus.setText("Đang tải danh mục " + catName + " từ " + sourceLabel + "...");

        client.getCategoryMovies(slug, 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                searchAdapter.setMovies(result);
                if (result.isEmpty()) {
                    tvSearchStatus.setText("Không có kết quả nào cho " + catName);
                } else {
                    tvSearchStatus
                            .setText("Tìm thấy " + result.size() + " phim 3D thể loại " + catName + " (" + sourceLabel + ")");
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                tvSearchStatus.setText("Lỗi tải thể loại: " + errorMessage);
            }
        });
    }

    private void loadTuTienCategory(final String catName) {
        pbLoading.setVisibility(View.VISIBLE);
        tvSearchStatus.setVisibility(View.VISIBLE);
        tvSearchStatus.setText("Đang tải danh mục " + catName + " từ Tu Tiên TV...");

        TuTienClient.getInstance().getCategoryMovies(catName, 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                List<MovieItem> safeList = result != null ? result : new ArrayList<MovieItem>();
                searchAdapter.setMovies(safeList);
                tvSearchStatus.setText(safeList.isEmpty()
                        ? "Không có kết quả nào cho " + catName
                        : "Tìm thấy " + safeList.size() + " phim Tu Tiên TV thuộc \"" + catName + "\"");
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                tvSearchStatus.setText("Lỗi tải thể loại: " + errorMessage);
            }
        });
    }

    private void loadTramHH3DCategory(final String catName) {
        pbLoading.setVisibility(View.VISIBLE);
        tvSearchStatus.setVisibility(View.VISIBLE);
        tvSearchStatus.setText("Đang tải danh mục " + catName + " từ Trạm HH3D...");

        String slug = "";
        if ("Hoạt Hình 3D".equalsIgnoreCase(catName)) slug = "hh3d";
        else if ("Phim OVA".equalsIgnoreCase(catName)) slug = "phim-ova";
        else if ("Hoàn Thành".equalsIgnoreCase(catName)) slug = "hoan-thanh";

        TramHH3DClient.getInstance().getCategoryMovies(slug, 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                List<MovieItem> safeList = result != null ? result : new ArrayList<MovieItem>();
                searchAdapter.setMovies(safeList);
                tvSearchStatus.setText(safeList.isEmpty()
                        ? "Không có kết quả nào cho " + catName
                        : "Tìm thấy " + safeList.size() + " phim Trạm HH3D thuộc \"" + catName + "\"");
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                tvSearchStatus.setText("Lỗi tải thể loại: " + errorMessage);
            }
        });
    }

    private void searchMovies(final String query) {
        if (dbHelper != null) {
            dbHelper.saveSearchQuery(query);
            refreshSearchHistoryChips();
        }
        lastSearchQuery = query;
        currentSearchPage = 1;
        if (btnLoadMoreSearch != null) {
            btnLoadMoreSearch.setVisibility(View.GONE);
        }
        pbLoading.setVisibility(View.VISIBLE);
        tvSearchStatus.setVisibility(View.VISIBLE);

        if (unifiedSearchAllSources) {
            tvSearchStatus.setText("🌐 Đang tìm \"" + query + "\" song song trên cả 8 nguồn...");
            unifiedSearchCoordinator.searchAllSources(query, new UnifiedSearchCoordinator.Callback() {
                @Override
                public void onUpdate(UnifiedSearchCoordinator.SearchBatchResult result) {
                    if (!isActivitySafe()) return;
                    if (result.finished) {
                        pbLoading.setVisibility(View.GONE);
                    }
                    searchAdapter.setMovies(result.movies);
                    tvSearchStatus.setText(result.summary);
                }
            });
            return;
        }
        unifiedSearchCoordinator.cancel();
        String serverName = "PhimAPI";
        if (currentServer == SERVER_KKPHIM)
            serverName = "KKPhim";
        else if (currentServer == SERVER_NGUONC)
            serverName = "Nguồn C";
        else if (currentServer == SERVER_PHIMCHILL)
            serverName = "PhimChill";
        else if (currentServer == SERVER_PHIMMOI)
            serverName = "PhimMoi";
        else if (currentServer == SERVER_TVHAY)
            serverName = "TVHay";
        else if (currentServer == SERVER_HHKUNGFU)
            serverName = "HHKungFu";
        else if (currentServer == SERVER_HOATHINH3D)
            serverName = "Hoạt Hình 3D";
        else if (currentServer == SERVER_HHTM)
            serverName = "HHTM.shop";
        else if (currentServer == SERVER_HH3DHAY)
            serverName = "HH3DHay.shop";
        else if (currentServer == SERVER_YANHH3D_YOU)
            serverName = "YanHH3D.you";
        else if (currentServer == SERVER_YANHH3D)
            serverName = "YanHH3D.ee";
        else if (currentServer == SERVER_TUTIEN)
            serverName = "Tu Tiên TV";
        else if (currentServer == SERVER_TRAMHH3D)
            serverName = "Trạm HH3D";
        tvSearchStatus.setText("Đang tìm kiếm \"" + query + "\" trên " + serverName + "...");

        if (currentServer == SERVER_TVHAY) {
            TVHayClient.getInstance().searchMovies(query, createIsolatedSearchCallback(query, "phim TVHay"));
        } else if (currentServer == SERVER_HHKUNGFU) {
            HHKungFuClient.getInstance().searchMovies(query, createIsolatedSearchCallback(query, "phim 3D HHKungFu"));
        } else if (currentServer == SERVER_HOATHINH3D) {
            HHKungFuClient.getHoatHinh3dInstance().searchMovies(query,
                    createIsolatedSearchCallback(query, "phim Hoạt Hình 3D"));
        } else if (currentServer == SERVER_PHIMMOI) {
            PhimMoiClient.getInstance().searchMovies(query, 1,
                    createIsolatedSearchCallback(query, "phim PhimMoi"));
        } else if (currentServer == SERVER_NGUONC) {
            NguonCClient.getInstance().searchMovies(query, 1,
                    createIsolatedSearchCallback(query, "phim Nguồn C"));
        } else if (currentServer == SERVER_PHIMCHILL) {
            PhimChillClient.getInstance().searchMovies(query,
                    createIsolatedSearchCallback(query, "phim PhimChill"));
        } else if (currentServer == SERVER_HHTM) {
            HHTMClient.getInstance().searchMovies(query,
                    createIsolatedSearchCallback(query, "phim HHTM"));
        } else if (currentServer == SERVER_HH3DHAY) {
            HHTMClient.getHh3dHayInstance().searchMovies(query,
                    createIsolatedSearchCallback(query, "phim HH3DHay"));
        } else if (currentServer == SERVER_YANHH3D_YOU) {
            HHTMClient.getYanHh3dYouInstance().searchMovies(query,
                    createIsolatedSearchCallback(query, "phim YanHH3D.you"));
        } else if (currentServer == SERVER_YANHH3D) {
            YanHH3DClient.getInstance().searchMovies(query,
                    createIsolatedSearchCallback(query, "phim 3D từ YanHH3D"));
        } else if (currentServer == SERVER_TUTIEN) {
            TuTienClient.getInstance().searchMovies(query,
                    createIsolatedSearchCallback(query, "phim Tu Tiên TV"));
        } else if (currentServer == SERVER_TRAMHH3D) {
            TramHH3DClient.getInstance().searchMovies(query,
                    createIsolatedSearchCallback(query, "phim Trạm HH3D"));
        } else {
            ApiClient.getInstance().searchMovies(query, 1, new ApiClient.ApiCallback<List<MovieItem>>() {
                @Override
                public void onSuccess(List<MovieItem> result) {
                    if (!isActivitySafe())
                        return;
                    pbLoading.setVisibility(View.GONE);
                    List<MovieItem> safeList = result != null ? result : new ArrayList<MovieItem>();
                    searchAdapter.setMovies(safeList);
                    if (safeList.isEmpty()) {
                        tvSearchStatus.setText("Không tìm thấy kết quả cho \"" + query + "\"");
                    } else {
                        tvSearchStatus.setText("Tìm thấy " + safeList.size() + " kết quả cho \"" + query + "\"");
                        if (btnLoadMoreSearch != null && safeList.size() >= 10) {
                            btnLoadMoreSearch.setVisibility(View.VISIBLE);
                        }
                    }
                }

                @Override
                public void onError(String errorMessage) {
                    if (!isActivitySafe())
                        return;
                    pbLoading.setVisibility(View.GONE);
                    tvSearchStatus.setText("Lỗi tìm kiếm: " + errorMessage);
                }
            });
        }
    }

    private ApiClient.ApiCallback<List<MovieItem>> createIsolatedSearchCallback(final String query,
                                                                               final String resultLabel) {
        return new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                List<MovieItem> safeList = result != null ? result : new ArrayList<MovieItem>();
                searchAdapter.setMovies(safeList);
                if (safeList.isEmpty()) {
                    tvSearchStatus.setText("Không tìm thấy " + resultLabel + " cho \"" + query + "\"");
                } else {
                    tvSearchStatus.setText("Tìm thấy " + safeList.size() + " " + resultLabel + " cho \"" + query + "\"");
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                searchAdapter.setMovies(new ArrayList<MovieItem>());
                tvSearchStatus.setText("Lỗi tìm " + resultLabel + ": " + errorMessage);
            }
        };
    }

    private void setupLibrary() {
        btnTabFavorites.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                btnTabFavorites.setBackgroundResource(R.drawable.bg_button_primary);
                btnTabFavorites.setTextColor(ContextCompat.getColor(MainActivity.this, R.color.text_white));
                btnTabHistory.setBackgroundColor(ContextCompat.getColor(MainActivity.this, R.color.transparent));
                btnTabHistory.setTextColor(ContextCompat.getColor(MainActivity.this, R.color.text_gray));

                layoutFavorites.setVisibility(View.VISIBLE);
                layoutHistory.setVisibility(View.GONE);
            }
        });

        btnTabHistory.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                btnTabHistory.setBackgroundResource(R.drawable.bg_button_primary);
                btnTabHistory.setTextColor(ContextCompat.getColor(MainActivity.this, R.color.text_white));
                btnTabFavorites.setBackgroundColor(ContextCompat.getColor(MainActivity.this, R.color.transparent));
                btnTabFavorites.setTextColor(ContextCompat.getColor(MainActivity.this, R.color.text_gray));

                layoutFavorites.setVisibility(View.GONE);
                layoutHistory.setVisibility(View.VISIBLE);
            }
        });

        btnClearHistory.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                List<WatchHistoryItem> previous = dbHelper.getAllHistory();
                dbHelper.clearAllHistory();
                if (cloudSyncManager != null) {
                    cloudSyncManager.notifyAllHistoryClearedLocally(previous);
                }
                historyAdapter.setHistoryList(new ArrayList<WatchHistoryItem>());
                tvEmptyHistory.setVisibility(View.VISIBLE);
                refreshContinueWatching();
                Toast.makeText(MainActivity.this, "Đã xóa toàn bộ lịch sử", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void refreshLibraryData() {
        List<MovieItem> favorites = dbHelper.getAllFavorites();
        favoritesAdapter.setMovies(favorites);
        tvEmptyFavorites.setVisibility(favorites.isEmpty() ? View.VISIBLE : View.GONE);

        List<WatchHistoryItem> history = dbHelper.getAllHistory();
        historyAdapter.setHistoryList(history);
        tvEmptyHistory.setVisibility(history.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void setupSwipeRefresh() {
        swipeRefresh.setColorSchemeResources(R.color.primary);
        swipeRefresh.setOnRefreshListener(new SwipeRefreshLayout.OnRefreshListener() {
            @Override
            public void onRefresh() {
                loadHomeData();
            }
        });
    }

    private boolean isHomeRequestActive(int requestGen) {
        return isActivitySafe() && requestGen == homeLoadGeneration;
    }

    private void loadHomeData() {
        final int reqGen = ++homeLoadGeneration;
        swipeRefresh.setRefreshing(true);

        if (currentServer == SERVER_PHIMAPI || currentServer == SERVER_KKPHIM) {
            loadPhimApiHomeData(reqGen);
        } else if (currentServer == SERVER_NGUONC) {
            loadNguonCHomeData();
        } else if (currentServer == SERVER_PHIMCHILL) {
            loadPhimChillHomeData();
        } else if (currentServer == SERVER_PHIMMOI) {
            loadPhimMoiHomeData(reqGen);
        } else if (currentServer == SERVER_TVHAY) {
            loadTVHayHomeData(reqGen);
        } else if (currentServer == SERVER_HHKUNGFU) {
            loadHHKungFuFamilyHomeData(HHKungFuClient.getInstance(), "HHKungFu");
        } else if (currentServer == SERVER_HOATHINH3D) {
            loadHHKungFuFamilyHomeData(HHKungFuClient.getHoatHinh3dInstance(), "Hoạt Hình 3D");
        } else if (currentServer == SERVER_HHTM) {
            loadHhtmFamilyHomeData(HHTMClient.getInstance(), "HHTM.shop", reqGen);
        } else if (currentServer == SERVER_HH3DHAY) {
            loadHhtmFamilyHomeData(HHTMClient.getHh3dHayInstance(), "HH3DHay.shop", reqGen);
        } else if (currentServer == SERVER_YANHH3D_YOU) {
            loadHhtmFamilyHomeData(HHTMClient.getYanHh3dYouInstance(), "YanHH3D.you", reqGen);
        } else if (currentServer == SERVER_YANHH3D) {
            loadYanHH3DHomeData();
        } else if (currentServer == SERVER_TUTIEN) {
            loadTuTienHomeData(reqGen);
        } else if (currentServer == SERVER_TRAMHH3D) {
            loadTramHH3DHomeData(reqGen);
        } else if (currentServer == SERVER_3D_ANIMATION) {
            load3DAnimationHomeData();
        } else if (currentServer == SERVER_THUYETMINH) {
            loadThuyetMinhHomeData();
        } else {
            loadLongTiengHomeData();
        }
    }

    private void loadTVHayHomeData(final int reqGen) {
        // 1. Phim Mới Cập Nhật
        TVHayClient.getInstance().getHomepageMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                swipeRefresh.setRefreshing(false);
                List<MovieItem> safeList = result != null ? result : new ArrayList<MovieItem>();
                latestAdapter.setMovies(safeList);
                if (!safeList.isEmpty())
                    setupFeaturedMovie(safeList.get(0));
            }

            @Override
            public void onError(String errorMessage) {
                if (!isHomeRequestActive(reqGen))
                    return;
                swipeRefresh.setRefreshing(false);
                Toast.makeText(MainActivity.this, "Lỗi tải TVHay: " + errorMessage, Toast.LENGTH_SHORT).show();
            }
        });

        // 2. Thuyết Minh
        TVHayClient.getInstance().getThuyetMinhMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                if (thuyetMinhAdapter != null)
                    thuyetMinhAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 3. Lồng Tiếng
        TVHayClient.getInstance().getLongTiengMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                if (longTiengAdapter != null)
                    longTiengAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 4. Phim Lẻ
        TVHayClient.getInstance().getSingleMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                singleAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 5. Phim Bộ
        TVHayClient.getInstance().getSeriesMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                seriesAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 6. Viễn Tưởng & Thần Thoại
        TVHayClient.getInstance().getAnimeMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                if (animeAdapter != null)
                    animeAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });
    }

    private void loadHHKungFuFamilyHomeData(HHKungFuClient client, final String sourceLabel) {
        // 1. Hoạt Hình 3D Mới Cập Nhật
        client.getHomepageMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
                latestAdapter.setMovies(result);
                if (!result.isEmpty())
                    setupFeaturedMovie(result.get(0));
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
                Toast.makeText(MainActivity.this, "Lỗi tải " + sourceLabel + ": " + errorMessage, Toast.LENGTH_SHORT).show();
            }
        });

        // 2. 3D & Tu Tiên
        client.getCategoryMovies("tu-tien", 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                if (animeTMAdapter != null)
                    animeTMAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 3. Tiên Hiệp & Huyền Huyễn
        client.getCategoryMovies("tien-hiep", 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                singleAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 4. Kiếm Hiệp
        client.getCategoryMovies("kiem-hiep", 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                seriesAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 5. Trùng Sinh & Dị Giới
        client.getCategoryMovies("trung-sinh", 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                animeAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });
    }

    private void loadTuTienHomeData(final int reqGen) {
        TuTienClient.getInstance().getHomepageMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                swipeRefresh.setRefreshing(false);
                List<MovieItem> safeList = result != null ? result : new ArrayList<MovieItem>();
                latestAdapter.setMovies(safeList);
                if (!safeList.isEmpty())
                    setupFeaturedMovie(safeList.get(0));
            }

            @Override
            public void onError(String errorMessage) {
                if (!isHomeRequestActive(reqGen))
                    return;
                swipeRefresh.setRefreshing(false);
                Toast.makeText(MainActivity.this, "Lỗi tải Tu Tiên TV: " + errorMessage, Toast.LENGTH_SHORT).show();
            }
        });

        TuTienClient.getInstance().getPopularMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen)) return;
                if (animeTMAdapter != null) animeTMAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        TuTienClient.getInstance().getCategoryMovies("Tiên Hiệp", 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen)) return;
                singleAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        TuTienClient.getInstance().getCategoryMovies("Huyền Huyễn", 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen)) return;
                seriesAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        TuTienClient.getInstance().getCategoryMovies("Cổ Trang", 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen)) return;
                animeAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });
    }

    private void loadTramHH3DHomeData(final int reqGen) {
        TramHH3DClient.getInstance().getHomepageMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                swipeRefresh.setRefreshing(false);
                List<MovieItem> safeList = result != null ? result : new ArrayList<MovieItem>();
                latestAdapter.setMovies(safeList);
                if (!safeList.isEmpty())
                    setupFeaturedMovie(safeList.get(0));
            }

            @Override
            public void onError(String errorMessage) {
                if (!isHomeRequestActive(reqGen))
                    return;
                swipeRefresh.setRefreshing(false);
                Toast.makeText(MainActivity.this, "Lỗi tải Trạm HH3D: " + errorMessage, Toast.LENGTH_SHORT).show();
            }
        });

        TramHH3DClient.getInstance().getCategoryMovies("hh3d", 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen)) return;
                if (animeTMAdapter != null) animeTMAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        TramHH3DClient.getInstance().getCategoryMovies("phim-ova", 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen)) return;
                singleAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        TramHH3DClient.getInstance().getCategoryMovies("hoan-thanh", 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen)) return;
                seriesAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        TramHH3DClient.getInstance().getCategoryMovies("hh3d", 2, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen)) return;
                animeAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });
    }

    private void loadPhimMoiHomeData(final int reqGen) {
        // 1. Phim Mới Cập Nhật
        PhimMoiClient.getInstance().getLatestMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                swipeRefresh.setRefreshing(false);
                List<MovieItem> safeList = result != null ? result : new ArrayList<MovieItem>();
                latestAdapter.setMovies(safeList);
                if (!safeList.isEmpty())
                    setupFeaturedMovie(safeList.get(0));
            }

            @Override
            public void onError(String errorMessage) {
                if (!isHomeRequestActive(reqGen))
                    return;
                swipeRefresh.setRefreshing(false);
                Toast.makeText(MainActivity.this, "Lỗi kết nối PhimMoi: " + errorMessage, Toast.LENGTH_SHORT).show();
            }
        });

        // 2. Phim Lẻ
        PhimMoiClient.getInstance().getSingleMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                singleAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 3. Phim Bộ
        PhimMoiClient.getInstance().getSeriesMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                seriesAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 4. Phim Hoạt Hình
        PhimMoiClient.getInstance().getAnimeMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                animeAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });
    }

    private void loadNguonCHomeData() {
        NguonCClient.getInstance().getLatestMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
                latestAdapter.setMovies(result);
                if (!result.isEmpty())
                    setupFeaturedMovie(result.get(0));
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
                Toast.makeText(MainActivity.this, "Lỗi kết nối Nguồn C: " + errorMessage, Toast.LENGTH_SHORT).show();
            }
        });

        NguonCClient.getInstance().getSingleMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                singleAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        NguonCClient.getInstance().getSeriesMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                seriesAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        NguonCClient.getInstance().getAnimeMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                animeAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });
    }

    private void loadPhimChillHomeData() {
        PhimChillClient.getInstance().getHomepageMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
                latestAdapter.setMovies(result);
                if (!result.isEmpty())
                    setupFeaturedMovie(result.get(0));
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
                Toast.makeText(MainActivity.this, "Lỗi kết nối PhimChill: " + errorMessage, Toast.LENGTH_SHORT).show();
            }
        });

        PhimChillClient.getInstance().getTheaterMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                if (thuyetMinhAdapter != null)
                    thuyetMinhAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        PhimChillClient.getInstance().getSingleMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                singleAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        PhimChillClient.getInstance().getSeriesMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                seriesAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        PhimChillClient.getInstance().getAnimeMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                animeAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });
    }

    private void loadPhimApiHomeData(final int reqGen) {
        // 1. Phim Mới Cập Nhật
        ApiClient.getInstance().getLatestMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                swipeRefresh.setRefreshing(false);
                List<MovieItem> safeList = result != null ? result : new ArrayList<MovieItem>();
                latestAdapter.setMovies(safeList);
                if (!safeList.isEmpty()) {
                    setupFeaturedMovie(safeList.get(0));
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isHomeRequestActive(reqGen))
                    return;
                swipeRefresh.setRefreshing(false);
                Toast.makeText(MainActivity.this, "Không thể tải phim mới: " + errorMessage, Toast.LENGTH_SHORT).show();
            }
        });

        // 2. Phim Thuyết Minh Tuyển Chọn
        ApiClient.getInstance().getThuyetMinhMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                if (thuyetMinhAdapter != null)
                    thuyetMinhAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 3. Phim Lồng Tiếng Việt
        ApiClient.getInstance().getLongTiengMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                if (longTiengAdapter != null)
                    longTiengAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 4. Hoạt Hình 3D & Anime Thuyết Minh (Đấu Phá, Tiên Nghịch, Mục Thần Ký...)
        ApiClient.getInstance().getAnimeThuyetMinhMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                if (animeTMAdapter != null)
                    animeTMAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 5. Hoạt Hình Lồng Tiếng Việt Tuyển Chọn
        ApiClient.getInstance().getAnimeLongTiengMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                if (animeLTAdapter != null)
                    animeLTAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 6. Phim Lẻ
        ApiClient.getInstance().getSingleMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                singleAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 7. Phim Bộ
        ApiClient.getInstance().getSeriesMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                seriesAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 8. Phim Hoạt Hình Tổng Hợp
        ApiClient.getInstance().getAnimeMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                animeAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });
    }

    private void load3DAnimationHomeData() {
        // 1. Hoạt Hình 3D Hàng Đầu (Curated 3D)
        ApiClient.getInstance().getAnime3DMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
                latestAdapter.setMovies(result);
                if (!result.isEmpty()) {
                    setupFeaturedMovie(result.get(0));
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
            }
        });

        // 2. 3D Thuyết Minh
        ApiClient.getInstance().getAnimeThuyetMinhMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                if (animeTMAdapter != null)
                    animeTMAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 3. Tu Tiên / Huyền Huyễn 3D (Tu Tiên TV - M3U8 trực tiếp)
        TuTienClient.getInstance().getCategoryMovies("Huyền Huyễn", 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                singleAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 4. Kiếm Hiệp 3D (Tu Tiên TV - M3U8 trực tiếp)
        TuTienClient.getInstance().getCategoryMovies("Kiếm Hiệp", 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                seriesAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 5. Tiên Hiệp 3D (Tu Tiên TV - M3U8 trực tiếp)
        TuTienClient.getInstance().getCategoryMovies("Tiên Hiệp", 1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                animeAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });
    }

    private void loadAnimeTMHomeData() {
        // 1. Hoạt Hình Thuyết Minh Mới Nhất
        ApiClient.getInstance().getAnimeThuyetMinhMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
                latestAdapter.setMovies(result);
                if (!result.isEmpty()) {
                    setupFeaturedMovie(result.get(0));
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
            }
        });

        // 2. 3D Thuyết Minh Tuyển Chọn
        List<MovieItem> curated3D = ApiClient.getInstance().getCurated3DList();
        if (animeTMAdapter != null)
            animeTMAdapter.setMovies(curated3D);

        // 3. Phim Lẻ Thuyết Minh
        ApiClient.getInstance().getSingleMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                singleAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 4. Anime Hoạt Hình
        ApiClient.getInstance().getAnimeMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                animeAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });
    }

    private void loadAnimeLTHomeData() {
        // 1. Hoạt Hình Lồng Tiếng Việt Mới Nhất
        ApiClient.getInstance().getAnimeLongTiengMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
                latestAdapter.setMovies(result);
                if (!result.isEmpty()) {
                    setupFeaturedMovie(result.get(0));
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
            }
        });

        // 2. Kho Lồng Tiếng
        ApiClient.getInstance().getLongTiengMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                if (animeLTAdapter != null)
                    animeLTAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 3. Anime
        ApiClient.getInstance().getAnimeMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                animeAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });
    }

    private void loadThuyetMinhHomeData() {
        // Phim Thuyết Minh Mới Nhất
        ApiClient.getInstance().getThuyetMinhMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
                latestAdapter.setMovies(result);
                if (!result.isEmpty()) {
                    setupFeaturedMovie(result.get(0));
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
                Toast.makeText(MainActivity.this, "Lỗi tải phim thuyết minh: " + errorMessage, Toast.LENGTH_SHORT)
                        .show();
            }
        });

        // Thuyết Minh Tuyển Chọn Trang 2
        ApiClient.getInstance().getThuyetMinhMovies(2, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                if (thuyetMinhAdapter != null)
                    thuyetMinhAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // Phim Lẻ Thuyết Minh
        ApiClient.getInstance().getSingleMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                singleAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // Phim Bộ Thuyết Minh
        ApiClient.getInstance().getSeriesMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                seriesAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // Hoạt Hình Thuyết Minh
        ApiClient.getInstance().getAnimeMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                animeAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // Hàng chuyên biệt Hoạt Hình Thuyết Minh
        ApiClient.getInstance().getAnimeThuyetMinhMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                if (animeTMAdapter != null)
                    animeTMAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });
    }

    private void loadLongTiengHomeData() {
        // Phim Lồng Tiếng Mới Nhất
        ApiClient.getInstance().getLongTiengMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
                latestAdapter.setMovies(result);
                if (!result.isEmpty()) {
                    setupFeaturedMovie(result.get(0));
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
                Toast.makeText(MainActivity.this, "Lỗi tải phim lồng tiếng: " + errorMessage, Toast.LENGTH_SHORT)
                        .show();
            }
        });

        // Lồng Tiếng Tuyển Chọn Trang 2
        ApiClient.getInstance().getLongTiengMovies(2, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                if (longTiengAdapter != null)
                    longTiengAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // Phim Lẻ Lồng Tiếng
        ApiClient.getInstance().getSingleMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                singleAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // Phim Bộ Lồng Tiếng
        ApiClient.getInstance().getSeriesMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                seriesAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // Hoạt Hình Lồng Tiếng
        ApiClient.getInstance().getAnimeMovies(1, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                animeAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // Hàng chuyên biệt Hoạt Hình Lồng Tiếng
        ApiClient.getInstance().getAnimeLongTiengMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                if (animeLTAdapter != null)
                    animeLTAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });
    }

    private void loadYanHH3DHomeData() {
        // 1. Hoạt Hình 3D Mới Nhất từ YanHH3D.ee
        YanHH3DClient.getInstance().getHomepageMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
                List<MovieItem> safeList = result != null ? result : new ArrayList<MovieItem>();
                latestAdapter.setMovies(safeList);
                if (!safeList.isEmpty()) {
                    setupFeaturedMovie(safeList.get(0));
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                swipeRefresh.setRefreshing(false);
                Toast.makeText(MainActivity.this, "Lỗi tải YanHH3D: " + errorMessage, Toast.LENGTH_SHORT).show();
            }
        });

        // 2. Tu Tiên
        YanHH3DClient.getInstance().getCategoryMovies("tu-tien", new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                singleAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 3. Kiếm Hiệp
        YanHH3DClient.getInstance().getCategoryMovies("kiem-hiep", new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                seriesAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 4. Tiên Hiệp
        YanHH3DClient.getInstance().getCategoryMovies("tien-hiep", new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                animeAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 5. Trùng Sinh 3D (YanHH3D)
        YanHH3DClient.getInstance().getCategoryMovies("trung-sinh", new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                if (animeTMAdapter != null)
                    animeTMAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });
    }

    private void loadHhtmFamilyHomeData(HHTMClient client, final String sourceLabel, final int reqGen) {
        // 1. Phim Mới Cập Nhật
        client.getHomepageMovies(new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                swipeRefresh.setRefreshing(false);
                List<MovieItem> safeList = result != null ? result : new ArrayList<MovieItem>();
                latestAdapter.setMovies(safeList);
                if (!safeList.isEmpty()) {
                    setupFeaturedMovie(safeList.get(0));
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isHomeRequestActive(reqGen))
                    return;
                swipeRefresh.setRefreshing(false);
                Toast.makeText(MainActivity.this, "Lỗi tải " + sourceLabel + ": " + errorMessage, Toast.LENGTH_SHORT).show();
            }
        });

        // 2. Hoạt Hình 3D Thuyết Minh
        client.getCategoryMovies("3d", new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                if (animeTMAdapter != null)
                    animeTMAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 3. Huyền Huyễn
        client.getCategoryMovies("huyen-huyen", new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                singleAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 4. Tiên Hiệp
        client.getCategoryMovies("tien-hiep", new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                seriesAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });

        // 5. Hoạt Hình 2D Thuyết Minh
        client.getCategoryMovies("2d", new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isHomeRequestActive(reqGen))
                    return;
                animeAdapter.setMovies(result);
            }

            @Override
            public void onError(String errorMessage) {
            }
        });
    }

    private void loadHhtmFamilyCategory(HHTMClient client, final String sourceLabel, final String chipName) {
        pbLoading.setVisibility(View.VISIBLE);
        tvSearchStatus.setVisibility(View.VISIBLE);
        tvSearchStatus.setText("Đang tải danh mục \"" + chipName + "\" từ " + sourceLabel + "...");

        String slug = "moi-cap-nhat";
        if ("Hoạt Hình 3D".equalsIgnoreCase(chipName))
            slug = "3d";
        else if ("Hoạt Hình 2D".equalsIgnoreCase(chipName))
            slug = "2d";
        else if ("Huyền Huyễn".equalsIgnoreCase(chipName))
            slug = "huyen-huyen";
        else if ("Tiên Hiệp".equalsIgnoreCase(chipName))
            slug = "tien-hiep";
        else if ("Kiếm Hiệp".equalsIgnoreCase(chipName))
            slug = "kiem-hiep";
        else if ("Trùng Sinh".equalsIgnoreCase(chipName))
            slug = "trung-sinh";
        else if ("Xuyên Không".equalsIgnoreCase(chipName))
            slug = "xuyen-khong";
        else if ("Cổ Trang".equalsIgnoreCase(chipName))
            slug = "co-trang";
        else if ("Hài Hước".equalsIgnoreCase(chipName))
            slug = "hai-huoc";

        client.getCategoryMovies(slug, new ApiClient.ApiCallback<List<MovieItem>>() {
            @Override
            public void onSuccess(List<MovieItem> result) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                List<MovieItem> safeList = result != null ? result : new ArrayList<MovieItem>();
                searchAdapter.setMovies(safeList);
                if (safeList.isEmpty()) {
                    tvSearchStatus.setText("Không có phim cho danh mục \"" + chipName + "\"");
                } else {
                    tvSearchStatus.setText("Tìm thấy " + safeList.size() + " phim " + sourceLabel + " thuộc \"" + chipName + "\"");
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isActivitySafe())
                    return;
                pbLoading.setVisibility(View.GONE);
                tvSearchStatus.setText("Lỗi: " + errorMessage);
            }
        });
    }

    private boolean isActivitySafe() {
        return !isFinishing() && !isDestroyed();
    }

    private void setupFeaturedMovie(final MovieItem movie) {
        if (!isActivitySafe() || movie == null)
            return;
        this.featuredMovie = movie;
        tvFeaturedTitle.setText(movie.getName());
        String badge = "HOT";
        if (currentServer == SERVER_HHTM) {
            badge = "HHTM 4K";
        } else if (currentServer == SERVER_HH3DHAY) {
            badge = "HH3DHAY 4K";
        } else if (currentServer == SERVER_YANHH3D_YOU) {
            badge = "YANHH3D.YOU";
        } else if (currentServer == SERVER_YANHH3D) {
            badge = "YANHH3D 4K";
        } else if (currentServer == SERVER_PHIMMOI) {
            badge = "PHIMMOI HD";
        } else if (currentServer == SERVER_TVHAY) {
            badge = "TVHAY FHD";
        } else if (currentServer == SERVER_HHKUNGFU) {
            badge = "HHKUNGFU 4K";
        } else if (currentServer == SERVER_HOATHINH3D) {
            badge = "HH3D.EE 4K";
        } else if (currentServer == SERVER_TUTIEN) {
            badge = "TU TIÊN 1080P";
        } else if (currentServer == SERVER_TRAMHH3D) {
            badge = "TRẠM HH3D";
        } else if (movie.getYear() > 0) {
            badge = String.valueOf(movie.getYear());
        }
        tvFeaturedBadge.setText(badge);
        tvFeaturedSub.setText(movie.getOriginName().isEmpty() ? "Xem phim chất lượng cao" : movie.getOriginName());

        try {
            Glide.with(getApplicationContext())
                    .load(movie.getPosterUrl())
                    .placeholder(R.drawable.bg_card_corner)
                    .centerCrop()
                    .into(ivFeaturedBanner);
        } catch (Exception ignored) {
        }

        View.OnClickListener listener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openMovieDetail(movie.getSlug());
            }
        };

        cardFeatured.setOnClickListener(listener);
        btnFeaturedWatch.setOnClickListener(listener);
    }

    private void openMovieDetail(String slug) {
        if (slug == null || slug.trim().isEmpty()) {
            Toast.makeText(this, "Không tìm thấy thông tin phim", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent intent = new Intent(this, MovieDetailActivity.class);
            intent.putExtra(MovieDetailActivity.EXTRA_SLUG, slug);
            startActivity(intent);
        } catch (Throwable t) {
            t.printStackTrace();
            AppErrorLogger.logError(this,
                    AppErrorLogger.CATEGORY_SOURCE,
                    "Open Movie Detail Error",
                    t.getMessage() != null ? t.getMessage() : "Lỗi mở chi tiết phim",
                    "Slug: " + slug + "\n\n" + android.util.Log.getStackTraceString(t));
            Toast.makeText(this, "Lỗi mở chi tiết phim: " + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && getCurrentFocus() != null) {
            imm.hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
        }
    }
}
