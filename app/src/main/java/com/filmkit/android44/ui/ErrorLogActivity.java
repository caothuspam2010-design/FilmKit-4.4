package com.filmkit.android44.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.filmkit.android44.R;
import com.filmkit.android44.adapter.ErrorLogAdapter;
import com.filmkit.android44.util.AppErrorLogger;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Displays recorded crashes, movie source failures, and video playback errors
 * with category filtering, clipboard copy, detail inspection, and Android TV D-Pad navigation.
 */
public class ErrorLogActivity extends AppCompatActivity {

    private static final String FILTER_ALL = "ALL";

    private ImageView btnBackLogs;
    private TextView tvLogSubtitle;
    private Button btnCopyAllLogs;
    private Button btnClearLogs;
    private TextView btnFilterAll;
    private TextView btnFilterCrash;
    private TextView btnFilterSource;
    private TextView btnFilterPlayback;
    private RecyclerView rvErrorLogs;
    private View layoutEmptyLogs;

    private ErrorLogAdapter adapter;
    private String activeFilter = FILTER_ALL;
    private ExecutorService ioExecutor;
    private Handler mainHandler;
    private boolean skipNextResumeRefresh = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_error_log);

        ioExecutor = Executors.newSingleThreadExecutor();
        mainHandler = new Handler(Looper.getMainLooper());

        btnBackLogs = findViewById(R.id.btnBackLogs);
        tvLogSubtitle = findViewById(R.id.tvLogSubtitle);
        btnCopyAllLogs = findViewById(R.id.btnCopyAllLogs);
        btnClearLogs = findViewById(R.id.btnClearLogs);
        btnFilterAll = findViewById(R.id.btnFilterAll);
        btnFilterCrash = findViewById(R.id.btnFilterCrash);
        btnFilterSource = findViewById(R.id.btnFilterSource);
        btnFilterPlayback = findViewById(R.id.btnFilterPlayback);
        rvErrorLogs = findViewById(R.id.rvErrorLogs);
        layoutEmptyLogs = findViewById(R.id.layoutEmptyLogs);

        adapter = new ErrorLogAdapter(new ErrorLogAdapter.OnLogClickListener() {
            @Override
            public void onLogClick(AppErrorLogger.ErrorEntry entry) {
                showEntryDetailDialog(entry);
            }
        });
        rvErrorLogs.setLayoutManager(new LinearLayoutManager(this));
        rvErrorLogs.setAdapter(adapter);

        btnBackLogs.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        btnCopyAllLogs.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyAllLogs();
            }
        });
        btnClearLogs.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmClearAllLogs();
            }
        });

        btnFilterAll.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setFilter(FILTER_ALL);
            }
        });
        btnFilterCrash.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setFilter(AppErrorLogger.CATEGORY_CRASH);
            }
        });
        btnFilterSource.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setFilter(AppErrorLogger.CATEGORY_SOURCE);
            }
        });
        btnFilterPlayback.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setFilter(AppErrorLogger.CATEGORY_PLAYBACK);
            }
        });

        refreshLogs(true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (skipNextResumeRefresh) {
            skipNextResumeRefresh = false;
            return;
        }
        refreshLogs(false);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (mainHandler != null) {
            mainHandler.removeCallbacksAndMessages(null);
        }
        if (ioExecutor != null) {
            ioExecutor.shutdownNow();
        }
    }

    private boolean isActivitySafe() {
        return !isFinishing() && !isDestroyed();
    }

    private void setFilter(String filter) {
        activeFilter = filter;
        refreshLogs(false);
    }

    private void refreshLogs(final boolean moveFocusToInitialTarget) {
        if (ioExecutor == null || ioExecutor.isShutdown()) {
            return;
        }
        final String requestedFilter = activeFilter;
        ioExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final AppErrorLogger logger = AppErrorLogger.getInstance(ErrorLogActivity.this);
                final int allCount = logger.getEntryCount();
                final int crashCount = logger.getCountByCategory(AppErrorLogger.CATEGORY_CRASH);
                final int sourceCount = logger.getCountByCategory(AppErrorLogger.CATEGORY_SOURCE);
                final int playbackCount = logger.getCountByCategory(AppErrorLogger.CATEGORY_PLAYBACK);
                final List<AppErrorLogger.ErrorEntry> filtered = logger.getEntries(requestedFilter);

                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!isActivitySafe()) {
                            return;
                        }
                        tvLogSubtitle.setText(allCount + " lỗi đã ghi");
                        btnFilterAll.setText("Tất cả (" + allCount + ")");
                        btnFilterCrash.setText("💥 Văng app (" + crashCount + ")");
                        btnFilterSource.setText("🌐 Nguồn phim (" + sourceCount + ")");
                        btnFilterPlayback.setText("🎬 Lỗi phát (" + playbackCount + ")");

                        btnFilterAll.setSelected(FILTER_ALL.equals(requestedFilter));
                        btnFilterCrash.setSelected(AppErrorLogger.CATEGORY_CRASH.equals(requestedFilter));
                        btnFilterSource.setSelected(AppErrorLogger.CATEGORY_SOURCE.equals(requestedFilter));
                        btnFilterPlayback.setSelected(AppErrorLogger.CATEGORY_PLAYBACK.equals(requestedFilter));

                        adapter.setEntries(filtered);
                        boolean isEmpty = filtered.isEmpty();
                        layoutEmptyLogs.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
                        rvErrorLogs.setVisibility(isEmpty ? View.GONE : View.VISIBLE);

                        if (moveFocusToInitialTarget) {
                            if (!isEmpty) {
                                rvErrorLogs.requestFocus();
                            } else {
                                btnBackLogs.requestFocus();
                            }
                        }
                    }
                });
            }
        });
    }

    private void copyAllLogs() {
        if (ioExecutor == null || ioExecutor.isShutdown()) {
            return;
        }
        ioExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final int count = AppErrorLogger.getInstance(ErrorLogActivity.this).getEntryCount();
                final String exported = AppErrorLogger.getInstance(ErrorLogActivity.this).exportAllAsText();
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!isActivitySafe()) {
                            return;
                        }
                        if (count == 0) {
                            Toast.makeText(ErrorLogActivity.this, "Chưa có nhật ký lỗi để sao chép", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        copyToClipboard("FilmKit Error Logs", exported);
                    }
                });
            }
        });
    }

    private void confirmClearAllLogs() {
        new AlertDialog.Builder(this)
                .setTitle("Xóa toàn bộ nhật ký lỗi?")
                .setMessage("Thao tác này sẽ xóa sạch các lỗi đã ghi nhận trên thiết bị.")
                .setPositiveButton("Xóa hết", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (ioExecutor != null && !ioExecutor.isShutdown()) {
                            ioExecutor.execute(new Runnable() {
                                @Override
                                public void run() {
                                    AppErrorLogger.getInstance(ErrorLogActivity.this).clear();
                                    mainHandler.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            if (isActivitySafe()) {
                                                Toast.makeText(ErrorLogActivity.this, "Đã xóa nhật ký lỗi", Toast.LENGTH_SHORT).show();
                                                refreshLogs(true);
                                            }
                                        }
                                    });
                                }
                            });
                        }
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void showEntryDetailDialog(final AppErrorLogger.ErrorEntry entry) {
        if (entry == null || !isActivitySafe()) {
            return;
        }
        final String fullReport = entry.getCategoryDisplayName() + " • " + entry.getFormattedTime() + "\n"
                + "Tiêu đề: " + entry.title + "\n"
                + "Tóm tắt: " + entry.summary + "\n\n"
                + (entry.detail.isEmpty() ? "(Không có chi tiết bổ sung)" : entry.detail);

        ScrollView scrollView = new ScrollView(this);
        int pad = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 16, getResources().getDisplayMetrics());
        scrollView.setPadding(pad, pad / 2, pad, pad / 2);

        TextView tvDetail = new TextView(this);
        tvDetail.setText(fullReport);
        tvDetail.setTextColor(ContextCompat.getColor(this, R.color.text_light_gray));
        tvDetail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvDetail.setTextIsSelectable(true);
        scrollView.addView(tvDetail);

        new AlertDialog.Builder(this)
                .setTitle(entry.getCategoryDisplayName())
                .setView(scrollView)
                .setPositiveButton("Sao chép", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        copyToClipboard("FilmKit Error", fullReport);
                    }
                })
                .setNeutralButton("Chia sẻ", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        shareText(fullReport);
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void copyToClipboard(String label, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText(label, text));
                Toast.makeText(this, "Đã sao chép vào bộ nhớ tạm", Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable t) {
            Toast.makeText(this, "Không thể sao chép: " + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void shareText(String text) {
        try {
            Intent sendIntent = new Intent(Intent.ACTION_SEND);
            sendIntent.setType("text/plain");
            sendIntent.putExtra(Intent.EXTRA_SUBJECT, "FilmKit 4.4 - Báo cáo lỗi");
            sendIntent.putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(sendIntent, "Chia sẻ nhật ký lỗi"));
        } catch (Throwable t) {
            copyToClipboard("FilmKit Error", text);
        }
    }
}
