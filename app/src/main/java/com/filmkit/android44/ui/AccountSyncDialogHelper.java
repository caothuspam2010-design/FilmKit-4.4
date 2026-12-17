package com.filmkit.android44.ui;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.filmkit.android44.R;
import com.filmkit.android44.sync.CloudSyncManager;
import com.filmkit.android44.sync.GitHubSyncClient;
import com.filmkit.android44.sync.SyncPrefs;
import com.filmkit.android44.sync.SyncSnapshot;
import com.filmkit.android44.sync.TvLoginPairingServer;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * TV-remote and mobile friendly dialogs for Cloud Account Login, TV Wi-Fi 6-digit PIN Pairing,
 * GitHub Device Flow, Profile Switching, and Manual/Auto Cloud Sync.
 */
public final class AccountSyncDialogHelper {
    private final Activity activity;
    private final CloudSyncManager syncManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private TvLoginPairingServer activePairingServer;
    private AlertDialog activeDialog;
    private final AtomicBoolean deviceFlowCancelled = new AtomicBoolean(false);

    public AccountSyncDialogHelper(Activity activity, CloudSyncManager syncManager) {
        this.activity = activity;
        this.syncManager = syncManager;
    }

    public void showAccountEntryDialog() {
        if (!isActivitySafe()) return;
        if (syncManager.isLoggedIn()) {
            showSignedInAccountDialog();
        } else {
            showLoginMethodsDialog();
        }
    }

    public void triggerManualSync() {
        if (!isActivitySafe()) return;
        if (!syncManager.isLoggedIn()) {
            showLoginMethodsDialog();
            return;
        }
        Toast.makeText(activity, "Đang đồng bộ lịch sử phim lên đám mây...", Toast.LENGTH_SHORT).show();
        syncManager.syncNow(true, new CloudSyncManager.SyncCallback() {
            @Override
            public void onSuccess(CloudSyncManager.SyncResult result) {
                if (!isActivitySafe()) return;
                Toast.makeText(activity, result.summary, Toast.LENGTH_LONG).show();
            }

            @Override
            public void onError(String message) {
                if (!isActivitySafe()) return;
                Toast.makeText(activity, "Đồng bộ thất bại: " + message, Toast.LENGTH_LONG).show();
            }
        });
    }

    public void destroy() {
        deviceFlowCancelled.set(true);
        stopPairingServer();
        dismissActiveDialog();
    }

    private void showLoginMethodsDialog() {
        if (!isActivitySafe()) return;
        dismissActiveDialog();

        final String[] methods = {
                "📱 Đăng nhập TV bằng điện thoại (Wi-Fi • Mã 6 số)",
                "🔑 Nhập GitHub Token trực tiếp (Nhanh trên điện thoại)",
                "🌐 Đăng nhập bằng Mã thiết bị 8 ký tự (GitHub Device Flow)"
        };

        activeDialog = new AlertDialog.Builder(activity)
                .setTitle("Đăng nhập Sao lưu & Đồng bộ")
                .setItems(methods, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            showTvWifiPairingDialog();
                        } else if (which == 1) {
                            showDirectTokenLoginDialog();
                        } else if (which == 2) {
                            showGitHubDeviceFlowSetupDialog();
                        }
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void showTvWifiPairingDialog() {
        if (!isActivitySafe()) return;
        dismissActiveDialog();
        stopPairingServer();

        final TvLoginPairingServer server = new TvLoginPairingServer(new TvLoginPairingServer.PairingListener() {
            @Override
            public void onCredentialsReceived(final String token, final String profileName) {
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        stopPairingServer();
                        dismissActiveDialog();
                        if (!isActivitySafe()) return;
                        performTokenLogin(token, profileName);
                    }
                });
            }
        });

        final String pairingUrl;
        try {
            pairingUrl = server.start();
            activePairingServer = server;
        } catch (Exception e) {
            Toast.makeText(activity, "Không mở được máy chủ ghép nối Wi-Fi: " + e.getMessage(), Toast.LENGTH_LONG).show();
            showDirectTokenLoginDialog();
            return;
        }

        int pad = dp(18);
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, pad / 2);

        TextView tvStep1 = new TextView(activity);
        tvStep1.setText("1. Dùng điện thoại (cùng Wi-Fi với TV) mở trình duyệt và truy cập:");
        tvStep1.setTextColor(ContextCompat.getColor(activity, R.color.text_light_gray));
        tvStep1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        container.addView(tvStep1);

        TextView tvUrl = new TextView(activity);
        tvUrl.setText(pairingUrl);
        tvUrl.setTextColor(ContextCompat.getColor(activity, R.color.badge_lang));
        tvUrl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        tvUrl.setGravity(Gravity.CENTER);
        tvUrl.setPadding(0, dp(8), 0, dp(10));
        container.addView(tvUrl);

        TextView tvStep2 = new TextView(activity);
        tvStep2.setText("2. Nhập Mã PIN 6 số này trên điện thoại rồi bấm Kết nối:");
        tvStep2.setTextColor(ContextCompat.getColor(activity, R.color.text_light_gray));
        tvStep2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        container.addView(tvStep2);

        TextView tvPin = new TextView(activity);
        tvPin.setText(server.getPin());
        tvPin.setTextColor(ContextCompat.getColor(activity, R.color.badge_episode));
        tvPin.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        tvPin.setGravity(Gravity.CENTER);
        tvPin.setPadding(0, dp(8), 0, dp(10));
        container.addView(tvPin);

        TextView tvNote = new TextView(activity);
        tvNote.setText("Trên trang web điện thoại có sẵn nút mở GitHub tạo Token quyền 'gist'. "
                + "Sau khi gửi, TV sẽ tự đăng nhập & đồng bộ lịch sử phim đang xem.");
        tvNote.setTextColor(ContextCompat.getColor(activity, R.color.text_gray));
        tvNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        container.addView(tvNote);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("📱 Ghép nối TV bằng điện thoại")
                .setView(container)
                .setNeutralButton("Nhập Token trực tiếp", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        stopPairingServer();
                        showDirectTokenLoginDialog();
                    }
                })
                .setNegativeButton("Đóng", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        stopPairingServer();
                    }
                })
                .create();
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                stopPairingServer();
            }
        });
        activeDialog = dialog;
        dialog.show();
    }

    private void showDirectTokenLoginDialog() {
        if (!isActivitySafe()) return;
        dismissActiveDialog();

        int pad = dp(16);
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, pad / 2);

        TextView tvIntro = new TextView(activity);
        tvIntro.setText("Sao lưu miễn phí vào GitHub Private Gist (chỉ cần quyền 'gist'). "
                + "Đăng nhập cùng 1 Token trên TV và điện thoại để đồng bộ phim đang xem:");
        tvIntro.setTextColor(ContextCompat.getColor(activity, R.color.text_light_gray));
        tvIntro.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        container.addView(tvIntro);

        final EditText etToken = new EditText(activity);
        etToken.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        etToken.setSingleLine(true);
        etToken.setHint("Dán GitHub Token (ghp_... hoặc github_pat_...)");
        container.addView(etToken);

        TextView tvProfileLabel = new TextView(activity);
        tvProfileLabel.setText("Tên hồ sơ xem (để trống = default, dùng để tách lịch sử TV/cá nhân):");
        tvProfileLabel.setTextColor(ContextCompat.getColor(activity, R.color.text_gray));
        tvProfileLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tvProfileLabel.setPadding(0, dp(8), 0, 0);
        container.addView(tvProfileLabel);

        final EditText etProfile = new EditText(activity);
        etProfile.setInputType(InputType.TYPE_CLASS_TEXT);
        etProfile.setSingleLine(true);
        etProfile.setText(syncManager.getPrefs().getProfileName());
        etProfile.setHint("default");
        container.addView(etProfile);

        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("🔑 Đăng nhập GitHub Cloud Sync")
                .setView(container)
                .setPositiveButton("Đăng nhập & Đồng bộ", null)
                .setNeutralButton("Mở GitHub tạo Token", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        openExternalUrl(GitHubSyncClient.CREATE_TOKEN_URL);
                    }
                })
                .setNegativeButton("Hủy", null)
                .create();

        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                Button btnLogin = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                if (btnLogin != null) {
                    btnLogin.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            String token = etToken.getText().toString().trim();
                            String profile = etProfile.getText().toString().trim();
                            if (token.isEmpty()) {
                                etToken.setError("Vui lòng dán mã GitHub Token");
                                etToken.requestFocus();
                                return;
                            }
                            dialog.dismiss();
                            performTokenLogin(token, profile);
                        }
                    });
                }
                etToken.requestFocus();
            }
        });
        activeDialog = dialog;
        dialog.show();
    }

    private void showGitHubDeviceFlowSetupDialog() {
        if (!isActivitySafe()) return;
        dismissActiveDialog();

        final SyncPrefs prefs = syncManager.getPrefs();
        int pad = dp(16);
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, pad / 2);

        TextView tvHint = new TextView(activity);
        tvHint.setText("Dùng để đăng nhập TV từ xa qua github.com/login/device (nhập mã 8 ký tự).\n"
                + "Nhập Client ID của GitHub OAuth App (bật Enable Device Flow):");
        tvHint.setTextColor(ContextCompat.getColor(activity, R.color.text_light_gray));
        tvHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        container.addView(tvHint);

        final EditText etClientId = new EditText(activity);
        etClientId.setInputType(InputType.TYPE_CLASS_TEXT);
        etClientId.setSingleLine(true);
        etClientId.setText(prefs.getOAuthClientId());
        etClientId.setHint("VD: Ov23liXXXXXXXXXXXXXX");
        container.addView(etClientId);

        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("🌐 GitHub Device Flow (Mã 8 ký tự)")
                .setView(container)
                .setPositiveButton("Lấy mã đăng nhập", null)
                .setNeutralButton("Ghép nối Wi-Fi (Không cần Client ID)", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        showTvWifiPairingDialog();
                    }
                })
                .setNegativeButton("Đóng", null)
                .create();

        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                Button btnGo = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                if (btnGo != null) {
                    btnGo.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            String clientId = etClientId.getText().toString().trim();
                            if (clientId.isEmpty()) {
                                etClientId.setError("Vui lòng nhập GitHub OAuth Client ID");
                                etClientId.requestFocus();
                                return;
                            }
                            prefs.setOAuthClientId(clientId);
                            dialog.dismiss();
                            startGitHubDeviceFlow(clientId);
                        }
                    });
                }
            }
        });
        activeDialog = dialog;
        dialog.show();
    }

    private void startGitHubDeviceFlow(final String clientId) {
        if (!isActivitySafe()) return;
        deviceFlowCancelled.set(false);
        Toast.makeText(activity, "Đang xin mã đăng nhập từ GitHub...", Toast.LENGTH_SHORT).show();

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final GitHubSyncClient.DeviceCodeResponse codeResp =
                            syncManager.getGitHubClient().requestDeviceCode(clientId);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!isActivitySafe() || deviceFlowCancelled.get()) return;
                            showDeviceCodeWaitingDialog(clientId, codeResp);
                        }
                    });
                } catch (final Exception e) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!isActivitySafe()) return;
                            Toast.makeText(activity, "Lỗi Device Flow: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }, "FilmKit-DeviceCode").start();
    }

    private void showDeviceCodeWaitingDialog(final String clientId,
                                             final GitHubSyncClient.DeviceCodeResponse codeResp) {
        if (!isActivitySafe()) return;
        dismissActiveDialog();

        int pad = dp(18);
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, pad / 2);

        TextView tvInfo = new TextView(activity);
        tvInfo.setText("Mở điện thoại hoặc máy tính vào:\n" + codeResp.verificationUri + "\nvà nhập mã xác nhận:");
        tvInfo.setTextColor(ContextCompat.getColor(activity, R.color.text_light_gray));
        tvInfo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        container.addView(tvInfo);

        TextView tvCode = new TextView(activity);
        tvCode.setText(codeResp.userCode);
        tvCode.setTextColor(ContextCompat.getColor(activity, R.color.badge_episode));
        tvCode.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        tvCode.setGravity(Gravity.CENTER);
        tvCode.setPadding(0, dp(10), 0, dp(10));
        container.addView(tvCode);

        final TextView tvState = new TextView(activity);
        tvState.setText("Đang chờ bạn bấm Authorize trên GitHub...");
        tvState.setTextColor(ContextCompat.getColor(activity, R.color.text_gray));
        tvState.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        container.addView(tvState);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("🌐 Xác nhận đăng nhập GitHub")
                .setView(container)
                .setNeutralButton("Mở trang xác nhận", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        openExternalUrl(codeResp.verificationUri);
                    }
                })
                .setNegativeButton("Hủy", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        deviceFlowCancelled.set(true);
                    }
                })
                .create();
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                deviceFlowCancelled.set(true);
            }
        });
        activeDialog = dialog;
        dialog.show();

        new Thread(new Runnable() {
            @Override
            public void run() {
                long deadline = System.currentTimeMillis() + (codeResp.expiresInSec * 1000L);
                int intervalSec = Math.max(5, codeResp.intervalSec);
                while (!deviceFlowCancelled.get() && System.currentTimeMillis() < deadline) {
                    try {
                        Thread.sleep(intervalSec * 1000L);
                    } catch (InterruptedException ignored) {
                        return;
                    }
                    if (deviceFlowCancelled.get()) return;
                    try {
                        final GitHubSyncClient.DevicePollResult poll =
                                syncManager.getGitHubClient().pollDeviceToken(clientId, codeResp.deviceCode);
                        if (poll.accessToken != null && !poll.accessToken.isEmpty()) {
                            deviceFlowCancelled.set(true);
                            mainHandler.post(new Runnable() {
                                @Override
                                public void run() {
                                    dismissActiveDialog();
                                    if (isActivitySafe()) {
                                        performTokenLogin(poll.accessToken, syncManager.getPrefs().getProfileName());
                                    }
                                }
                            });
                            return;
                        }
                        if ("slow_down".equalsIgnoreCase(poll.errorCode)) {
                            intervalSec = Math.max(intervalSec + 5, poll.nextIntervalSec);
                        } else if (!"authorization_pending".equalsIgnoreCase(poll.errorCode)
                                && !poll.errorCode.isEmpty()) {
                            final String err = poll.errorCode;
                            deviceFlowCancelled.set(true);
                            mainHandler.post(new Runnable() {
                                @Override
                                public void run() {
                                    dismissActiveDialog();
                                    if (isActivitySafe()) {
                                        Toast.makeText(activity, "Đăng nhập GitHub bị hủy/hết hạn (" + err + ")", Toast.LENGTH_LONG).show();
                                    }
                                }
                            });
                            return;
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
        }, "FilmKit-DevicePoll").start();
    }

    private void showSignedInAccountDialog() {
        if (!isActivitySafe()) return;
        dismissActiveDialog();

        final SyncPrefs prefs = syncManager.getPrefs();
        String status = prefs.getLastSyncStatus();
        if (status.isEmpty()) {
            status = "Sẵn sàng đồng bộ";
        }
        String info = "Tài khoản: @" + prefs.getUsername()
                + "\nHồ sơ xem: " + prefs.getProfileName()
                + "\nTrạng thái: " + status
                + "\nLần đồng bộ gần nhất: " + syncManager.getFormattedLastSyncTime()
                + "\nTự động sao lưu khi xem phim: " + (prefs.isAutoSyncEnabled() ? "ĐANG BẬT" : "ĐANG TẮT");

        final String[] actions = {
                "🔄 Đồng bộ ngay (Gộp lịch sử & yêu thích)",
                "👥 Đổi hồ sơ xem (Hiện tại: " + prefs.getProfileName() + ")",
                prefs.isAutoSyncEnabled() ? "⏸️ Tắt tự động đồng bộ" : "▶️ Bật tự động đồng bộ",
                "🚪 Đăng xuất tài khoản"
        };

        int pad = dp(16);
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(pad, dp(12), pad, dp(4));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("☁️ Tài khoản Đồng bộ Đám mây");
        tvTitle.setTextColor(ContextCompat.getColor(activity, R.color.text_white));
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        header.addView(tvTitle);

        TextView tvSummary = new TextView(activity);
        tvSummary.setText(info);
        tvSummary.setTextColor(ContextCompat.getColor(activity, R.color.text_light_gray));
        tvSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvSummary.setPadding(0, dp(6), 0, 0);
        header.addView(tvSummary);

        activeDialog = new AlertDialog.Builder(activity)
                .setCustomTitle(header)
                .setItems(actions, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            triggerManualSync();
                        } else if (which == 1) {
                            showChangeProfileDialog();
                        } else if (which == 2) {
                            boolean next = !prefs.isAutoSyncEnabled();
                            prefs.setAutoSyncEnabled(next);
                            Toast.makeText(activity,
                                    next ? "Đã bật tự động đồng bộ" : "Đã tắt tự động đồng bộ",
                                    Toast.LENGTH_SHORT).show();
                            showSignedInAccountDialog();
                        } else if (which == 3) {
                            confirmLogout();
                        }
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void showChangeProfileDialog() {
        if (!isActivitySafe()) return;
        dismissActiveDialog();

        int pad = dp(16);
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, pad / 2);

        TextView tvHint = new TextView(activity);
        tvHint.setText("Nhập tên hồ sơ (VD: default, phong-khach, ca-nhan). Các thiết bị dùng chung tên hồ sơ sẽ đồng bộ chung lịch sử:");
        tvHint.setTextColor(ContextCompat.getColor(activity, R.color.text_light_gray));
        tvHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        container.addView(tvHint);

        final EditText etProfile = new EditText(activity);
        etProfile.setSingleLine(true);
        etProfile.setText(syncManager.getPrefs().getProfileName());
        container.addView(etProfile);

        activeDialog = new AlertDialog.Builder(activity)
                .setTitle("👥 Đổi hồ sơ đồng bộ")
                .setView(container)
                .setPositiveButton("Lưu & Đồng bộ", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String nextProfile = SyncSnapshot.normalizeProfileName(etProfile.getText().toString());
                        Toast.makeText(activity, "Đang đồng bộ hồ sơ '" + nextProfile + "'...", Toast.LENGTH_SHORT).show();
                        syncManager.switchProfileAndSync(nextProfile, new CloudSyncManager.SyncCallback() {
                            @Override
                            public void onSuccess(CloudSyncManager.SyncResult result) {
                                if (!isActivitySafe()) return;
                                Toast.makeText(activity, "Hồ sơ " + nextProfile + ": " + result.summary, Toast.LENGTH_LONG).show();
                            }

                            @Override
                            public void onError(String message) {
                                if (!isActivitySafe()) return;
                                Toast.makeText(activity, "Lỗi đồng bộ hồ sơ: " + message, Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void confirmLogout() {
        if (!isActivitySafe()) return;
        dismissActiveDialog();
        activeDialog = new AlertDialog.Builder(activity)
                .setTitle("Đăng xuất tài khoản?")
                .setMessage("Lịch sử xem và phim yêu thích đang lưu trên thiết bị này sẽ KHÔNG bị xóa. Bạn có thể đăng nhập lại bất kỳ lúc nào để tiếp tục đồng bộ.")
                .setPositiveButton("Đăng xuất", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        syncManager.logout();
                        Toast.makeText(activity, "Đã đăng xuất tài khoản đám mây", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void performTokenLogin(String token, String profileName) {
        if (!isActivitySafe()) return;
        Toast.makeText(activity, "Đang xác thực tài khoản GitHub & gộp lịch sử phim...", Toast.LENGTH_LONG).show();
        syncManager.loginWithToken(token, profileName, new CloudSyncManager.LoginCallback() {
            @Override
            public void onSuccess(GitHubSyncClient.AccountInfo account, CloudSyncManager.SyncResult initialSync) {
                if (!isActivitySafe()) return;
                Toast.makeText(activity,
                        "Đã đăng nhập @" + account.username + " • " + initialSync.summary,
                        Toast.LENGTH_LONG).show();
            }

            @Override
            public void onError(String message) {
                if (!isActivitySafe()) return;
                new AlertDialog.Builder(activity)
                        .setTitle("Đăng nhập chưa thành công")
                        .setMessage(message)
                        .setPositiveButton("Thử lại", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                showLoginMethodsDialog();
                            }
                        })
                        .setNegativeButton("Đóng", null)
                        .show();
            }
        });
    }

    private void openExternalUrl(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            activity.startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(activity, "Hãy mở trình duyệt tới: " + url, Toast.LENGTH_LONG).show();
        }
    }

    private void stopPairingServer() {
        if (activePairingServer != null) {
            try {
                activePairingServer.stop();
            } catch (Throwable ignored) {
            }
            activePairingServer = null;
        }
    }

    private void dismissActiveDialog() {
        if (activeDialog != null) {
            try {
                if (activeDialog.isShowing()) {
                    activeDialog.dismiss();
                }
            } catch (Throwable ignored) {
            }
            activeDialog = null;
        }
    }

    private boolean isActivitySafe() {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed();
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, activity.getResources().getDisplayMetrics());
    }
}
