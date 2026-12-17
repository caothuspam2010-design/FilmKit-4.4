package com.filmkit.android44.ui;

import android.app.Activity;
import android.content.DialogInterface;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.filmkit.android44.R;
import com.filmkit.android44.sync.CloudSyncManager;
import com.filmkit.android44.sync.FirebaseSyncClient;
import com.filmkit.android44.sync.SyncPrefs;
import com.filmkit.android44.sync.SyncSnapshot;
import com.filmkit.android44.sync.TvLoginPairingServer;

import java.util.ArrayList;
import java.util.List;

/**
 * TV-remote & mobile friendly dialogs for Username + Password Cloud Login/Registration,
 * Password Reset / Change Password, Cloud Profile Listing & Deletion, Account Deletion,
 * optional TV Wi-Fi 6-digit PIN Pairing, and Manual/Auto Cloud Sync.
 */
public final class AccountSyncDialogHelper {
    private final Activity activity;
    private final CloudSyncManager syncManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private TvLoginPairingServer activePairingServer;
    private AlertDialog activeDialog;

    public AccountSyncDialogHelper(Activity activity, CloudSyncManager syncManager) {
        this.activity = activity;
        this.syncManager = syncManager;
    }

    public void showAccountEntryDialog() {
        if (!isActivitySafe()) return;
        if (syncManager.isLoggedIn()) {
            showSignedInAccountDialog();
        } else {
            showPasswordLoginDialog("", "");
        }
    }

    public void triggerManualSync() {
        if (!isActivitySafe()) return;
        if (!syncManager.isLoggedIn()) {
            showPasswordLoginDialog("", "");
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
        stopPairingServer();
        dismissActiveDialog();
    }

    private void showPasswordLoginDialog(final String prefillAccount, final String prefillProfile) {
        if (!isActivitySafe()) return;
        dismissActiveDialog();

        int pad = dp(16);
        ScrollView scroll = new ScrollView(activity);
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, pad / 2);
        scroll.addView(container);

        TextView tvIntro = new TextView(activity);
        tvIntro.setText("Nhập Tài khoản + Mật khẩu ngay tại đây để tự động sao lưu & đồng bộ phim đang xem trên nhiều TV/điện thoại (chưa có thì bấm Đăng ký mới):");
        tvIntro.setTextColor(ContextCompat.getColor(activity, R.color.text_light_gray));
        tvIntro.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        container.addView(tvIntro);

        TextView tvAccountLabel = new TextView(activity);
        tvAccountLabel.setText("Tên tài khoản (hoặc Email):");
        tvAccountLabel.setTextColor(ContextCompat.getColor(activity, R.color.text_gray));
        tvAccountLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tvAccountLabel.setPadding(0, dp(10), 0, 0);
        container.addView(tvAccountLabel);

        final EditText etAccount = new EditText(activity);
        etAccount.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        etAccount.setSingleLine(true);
        etAccount.setHint("VD: nam123 hoặc email@gmail.com");
        if (prefillAccount != null && !prefillAccount.isEmpty()) {
            etAccount.setText(prefillAccount);
        }
        container.addView(etAccount);

        TextView tvPasswordLabel = new TextView(activity);
        tvPasswordLabel.setText("Mật khẩu (tối thiểu 6 ký tự):");
        tvPasswordLabel.setTextColor(ContextCompat.getColor(activity, R.color.text_gray));
        tvPasswordLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tvPasswordLabel.setPadding(0, dp(8), 0, 0);
        container.addView(tvPasswordLabel);

        final EditText etPassword = new EditText(activity);
        etPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        etPassword.setSingleLine(true);
        etPassword.setHint("Nhập mật khẩu...");
        container.addView(etPassword);

        TextView tvProfileLabel = new TextView(activity);
        tvProfileLabel.setText("Hồ sơ xem (để mặc định 'default' để đồng bộ chung mọi máy):");
        tvProfileLabel.setTextColor(ContextCompat.getColor(activity, R.color.text_gray));
        tvProfileLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tvProfileLabel.setPadding(0, dp(8), 0, 0);
        container.addView(tvProfileLabel);

        final EditText etProfile = new EditText(activity);
        etProfile.setInputType(InputType.TYPE_CLASS_TEXT);
        etProfile.setSingleLine(true);
        String defaultProfile = (prefillProfile != null && !prefillProfile.trim().isEmpty())
                ? prefillProfile.trim()
                : syncManager.getPrefs().getProfileName();
        etProfile.setText(defaultProfile);
        etProfile.setHint("default");
        container.addView(etProfile);

        Button btnWifiHelper = new Button(activity);
        btnWifiHelper.setText("📱 Nhập bằng điện thoại cho dễ (Wi-Fi TV)");
        btnWifiHelper.setAllCaps(false);
        btnWifiHelper.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnWifiHelper.setTextColor(ContextCompat.getColor(activity, R.color.text_white));
        btnWifiHelper.setBackgroundResource(R.drawable.bg_button_secondary);
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        btnParams.topMargin = dp(12);
        btnWifiHelper.setLayoutParams(btnParams);
        btnWifiHelper.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showTvWifiPairingDialog();
            }
        });
        container.addView(btnWifiHelper);

        Button btnForgotPwd = new Button(activity);
        btnForgotPwd.setText("🔑 Quên mật khẩu? (Gửi link về Email)");
        btnForgotPwd.setAllCaps(false);
        btnForgotPwd.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        btnForgotPwd.setTextColor(ContextCompat.getColor(activity, R.color.text_light_gray));
        btnForgotPwd.setBackgroundResource(R.drawable.bg_nav_focus);
        LinearLayout.LayoutParams forgotParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(34));
        forgotParams.topMargin = dp(6);
        btnForgotPwd.setLayoutParams(forgotParams);
        btnForgotPwd.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showForgotPasswordDialog(etAccount.getText().toString().trim());
            }
        });
        container.addView(btnForgotPwd);

        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("👤 Đăng nhập / Đăng ký Sao lưu")
                .setView(scroll)
                .setPositiveButton("Đăng nhập", null)
                .setNeutralButton("Đăng ký mới", null)
                .setNegativeButton("Đóng", null)
                .create();

        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                Button btnLogin = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                if (btnLogin != null) {
                    btnLogin.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            submitAuthForm(dialog, etAccount, etPassword, etProfile, false);
                        }
                    });
                }
                Button btnRegister = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
                if (btnRegister != null) {
                    btnRegister.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            submitAuthForm(dialog, etAccount, etPassword, etProfile, true);
                        }
                    });
                }
                if (etAccount.getText().length() == 0) {
                    etAccount.requestFocus();
                } else {
                    etPassword.requestFocus();
                }
            }
        });
        activeDialog = dialog;
        dialog.show();
    }

    private void showForgotPasswordDialog(final String prefillEmail) {
        if (!isActivitySafe()) return;
        dismissActiveDialog();

        int pad = dp(16);
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, pad / 2);

        TextView tvHint = new TextView(activity);
        tvHint.setText("Nhập địa chỉ Email đã đăng ký để nhận liên kết đặt lại mật khẩu:");
        tvHint.setTextColor(ContextCompat.getColor(activity, R.color.text_light_gray));
        tvHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        container.addView(tvHint);

        final EditText etEmail = new EditText(activity);
        etEmail.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        etEmail.setSingleLine(true);
        etEmail.setHint("VD: tenban@gmail.com");
        if (prefillEmail != null && prefillEmail.contains("@")) {
            etEmail.setText(prefillEmail);
        }
        container.addView(etEmail);

        activeDialog = new AlertDialog.Builder(activity)
                .setTitle("🔑 Đặt lại mật khẩu")
                .setView(container)
                .setPositiveButton("Gửi Email", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String email = etEmail.getText().toString().trim();
                        Toast.makeText(activity, "Đang gửi yêu cầu đặt lại mật khẩu...", Toast.LENGTH_SHORT).show();
                        syncManager.sendPasswordReset(email, new CloudSyncManager.SimpleCallback() {
                            @Override
                            public void onSuccess(String message) {
                                if (!isActivitySafe()) return;
                                Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
                            }

                            @Override
                            public void onError(String message) {
                                if (!isActivitySafe()) return;
                                Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                })
                .setNegativeButton("Quay lại", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        showPasswordLoginDialog(prefillEmail, "");
                    }
                })
                .show();
    }

    private void submitAuthForm(AlertDialog dialog, EditText etAccount, EditText etPassword,
                                EditText etProfile, boolean registerNew) {
        String account = etAccount.getText().toString().trim();
        String password = etPassword.getText().toString();
        String profile = etProfile.getText().toString().trim();

        try {
            FirebaseSyncClient.normalizeAccountToEmail(account);
        } catch (IllegalArgumentException e) {
            etAccount.setError(e.getMessage());
            etAccount.requestFocus();
            return;
        }
        if (password.isEmpty()) {
            etPassword.setError("Vui lòng nhập mật khẩu");
            etPassword.requestFocus();
            return;
        }
        if (registerNew && password.length() < 6) {
            etPassword.setError("Mật khẩu cần tối thiểu 6 ký tự");
            etPassword.requestFocus();
            return;
        }
        dialog.dismiss();
        performPasswordAuth(account, password, profile, registerNew);
    }

    private void showTvWifiPairingDialog() {
        if (!isActivitySafe()) return;
        dismissActiveDialog();
        stopPairingServer();

        final TvLoginPairingServer server = new TvLoginPairingServer(new TvLoginPairingServer.PairingListener() {
            @Override
            public void onCredentialsReceived(final String account, final String password,
                                              final String profileName, final boolean registerNew) {
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        stopPairingServer();
                        dismissActiveDialog();
                        if (!isActivitySafe()) return;
                        performPasswordAuth(account, password, profileName, registerNew);
                    }
                });
            }
        });

        final String pairingUrl;
        try {
            pairingUrl = server.start();
            activePairingServer = server;
        } catch (Exception e) {
            Toast.makeText(activity, "Không mở được máy chủ Wi-Fi: " + e.getMessage(), Toast.LENGTH_LONG).show();
            showPasswordLoginDialog("", "");
            return;
        }

        int pad = dp(18);
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, pad / 2);

        TextView tvStep1 = new TextView(activity);
        tvStep1.setText("1. Dùng điện thoại (cùng Wi-Fi với TV) mở trình duyệt và gõ địa chỉ:");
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
        tvStep2.setText("2. Nhập Mã PIN 6 số này cùng Tài khoản & Mật khẩu trên điện thoại:");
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
        tvNote.setText("Sau khi bấm Gửi trên điện thoại, TV sẽ tự động đăng nhập (hoặc đăng ký mới) và đồng bộ lịch sử phim đang xem.");
        tvNote.setTextColor(ContextCompat.getColor(activity, R.color.text_gray));
        tvNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        container.addView(tvNote);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("📱 Đăng nhập TV bằng điện thoại")
                .setView(container)
                .setNeutralButton("Gõ trực tiếp trên TV", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        stopPairingServer();
                        showPasswordLoginDialog("", "");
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
                "🔄 Đồng bộ ngay (Gộp lịch sử, tập đã xem & yêu thích)",
                "👥 Chọn / Quản lý hồ sơ đám mây (" + prefs.getProfileName() + ")",
                prefs.isAutoSyncEnabled() ? "⏸️ Tắt tự động đồng bộ" : "▶️ Bật tự động đồng bộ",
                "🔐 Đổi mật khẩu tài khoản",
                "🚪 Đăng xuất tài khoản",
                "🗑️ Xóa vĩnh viễn tài khoản đám mây"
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
                            showCloudProfilesDialog();
                        } else if (which == 2) {
                            boolean next = !prefs.isAutoSyncEnabled();
                            prefs.setAutoSyncEnabled(next);
                            Toast.makeText(activity,
                                    next ? "Đã bật tự động đồng bộ" : "Đã tắt tự động đồng bộ",
                                    Toast.LENGTH_SHORT).show();
                            showSignedInAccountDialog();
                        } else if (which == 3) {
                            showChangePasswordDialog();
                        } else if (which == 4) {
                            confirmLogout();
                        } else if (which == 5) {
                            confirmDeleteCloudAccount();
                        }
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void showCloudProfilesDialog() {
        if (!isActivitySafe()) return;
        Toast.makeText(activity, "Đang tải danh sách hồ sơ từ đám mây...", Toast.LENGTH_SHORT).show();
        syncManager.listCloudProfiles(new CloudSyncManager.ProfilesCallback() {
            @Override
            public void onSuccess(final List<FirebaseSyncClient.ProfileSummary> profiles) {
                if (!isActivitySafe()) return;
                dismissActiveDialog();

                final String activeProfile = syncManager.getPrefs().getProfileName();
                final List<String> labels = new ArrayList<>();
                final List<String> profileNames = new ArrayList<>();
                for (FirebaseSyncClient.ProfileSummary p : profiles) {
                    String mark = p.profileName.equals(activeProfile) ? " ✓ (Đang dùng)" : "";
                    labels.add("👤 " + p.profileName + mark + "  [" + p.historyCount + " phim, " + p.favoriteCount + " thích]");
                    profileNames.add(p.profileName);
                }
                labels.add("➕ Tạo / Nhập tên hồ sơ mới...");
                if (profiles.size() > 1) {
                    labels.add("🗑️ Xóa một hồ sơ trên đám mây...");
                }

                activeDialog = new AlertDialog.Builder(activity)
                        .setTitle("👥 Hồ sơ Đồng bộ Đám mây")
                        .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                if (which < profileNames.size()) {
                                    switchToProfile(profileNames.get(which));
                                } else if (which == profileNames.size()) {
                                    showCreateProfileInputDialog();
                                } else {
                                    showDeleteProfilePickerDialog(profileNames);
                                }
                            }
                        })
                        .setNegativeButton("Đóng", null)
                        .show();
            }

            @Override
            public void onError(String message) {
                if (!isActivitySafe()) return;
                Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
                showCreateProfileInputDialog();
            }
        });
    }

    private void showDeleteProfilePickerDialog(final List<String> profileNames) {
        if (!isActivitySafe() || profileNames.isEmpty()) return;
        dismissActiveDialog();
        final String[] arr = profileNames.toArray(new String[0]);
        activeDialog = new AlertDialog.Builder(activity)
                .setTitle("🗑️ Chọn hồ sơ muốn xóa khỏi đám mây")
                .setItems(arr, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        final String target = arr[which];
                        new AlertDialog.Builder(activity)
                                .setTitle("Xác nhận xóa hồ sơ '" + target + "'?")
                                .setMessage("Bản sao lưu đám mây của hồ sơ này sẽ bị xóa. Dữ liệu đang có trên máy không bị xóa.")
                                .setPositiveButton("Xóa", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d, int w) {
                                        syncManager.deleteCloudProfile(target, new CloudSyncManager.SimpleCallback() {
                                            @Override
                                            public void onSuccess(String msg) {
                                                if (isActivitySafe()) {
                                                    Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
                                                }
                                            }

                                            @Override
                                            public void onError(String msg) {
                                                if (isActivitySafe()) {
                                                    Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
                                                }
                                            }
                                        });
                                    }
                                })
                                .setNegativeButton("Hủy", null)
                                .show();
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void showCreateProfileInputDialog() {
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
                .setTitle("👥 Đổi / Tạo hồ sơ đồng bộ")
                .setView(container)
                .setPositiveButton("Lưu & Đồng bộ", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        switchToProfile(SyncSnapshot.normalizeProfileName(etProfile.getText().toString()));
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void switchToProfile(final String nextProfile) {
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

    private void showChangePasswordDialog() {
        if (!isActivitySafe()) return;
        dismissActiveDialog();

        int pad = dp(16);
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, pad / 2);

        final EditText etNewPwd = new EditText(activity);
        etNewPwd.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        etNewPwd.setSingleLine(true);
        etNewPwd.setHint("Mật khẩu mới (tối thiểu 6 ký tự)");
        container.addView(etNewPwd);

        final EditText etConfirmPwd = new EditText(activity);
        etConfirmPwd.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        etConfirmPwd.setSingleLine(true);
        etConfirmPwd.setHint("Nhập lại mật khẩu mới");
        container.addView(etConfirmPwd);

        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("🔐 Đổi mật khẩu")
                .setView(container)
                .setPositiveButton("Lưu mật khẩu mới", null)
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
                            String p1 = etNewPwd.getText().toString();
                            String p2 = etConfirmPwd.getText().toString();
                            if (p1.length() < 6) {
                                etNewPwd.setError("Mật khẩu cần tối thiểu 6 ký tự");
                                etNewPwd.requestFocus();
                                return;
                            }
                            if (!p1.equals(p2)) {
                                etConfirmPwd.setError("Mật khẩu nhập lại không khớp");
                                etConfirmPwd.requestFocus();
                                return;
                            }
                            dialog.dismiss();
                            Toast.makeText(activity, "Đang cập nhật mật khẩu...", Toast.LENGTH_SHORT).show();
                            syncManager.changePassword(p1, new CloudSyncManager.SimpleCallback() {
                                @Override
                                public void onSuccess(String msg) {
                                    if (isActivitySafe()) {
                                        Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
                                    }
                                }

                                @Override
                                public void onError(String msg) {
                                    if (isActivitySafe()) {
                                        Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
                                    }
                                }
                            });
                        }
                    });
                }
            }
        });
        activeDialog = dialog;
        dialog.show();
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

    private void confirmDeleteCloudAccount() {
        if (!isActivitySafe()) return;
        dismissActiveDialog();
        activeDialog = new AlertDialog.Builder(activity)
                .setTitle("🗑️ Xóa vĩnh viễn tài khoản đám mây?")
                .setMessage("Toàn bộ dữ liệu sao lưu trên đám mây của @" + syncManager.getPrefs().getUsername()
                        + " sẽ bị xóa vĩnh viễn và không thể khôi phục.\n\nLịch sử xem đang lưu trên máy này vẫn được giữ nguyên.")
                .setPositiveButton("Xóa vĩnh viễn", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        Toast.makeText(activity, "Đang xóa tài khoản đám mây...", Toast.LENGTH_SHORT).show();
                        syncManager.deleteCloudAccount(new CloudSyncManager.SimpleCallback() {
                            @Override
                            public void onSuccess(String msg) {
                                if (isActivitySafe()) {
                                    Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
                                }
                            }

                            @Override
                            public void onError(String msg) {
                                if (isActivitySafe()) {
                                    Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
                                }
                            }
                        });
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void performPasswordAuth(final String account, String password,
                                     final String profileName, final boolean registerNew) {
        if (!isActivitySafe()) return;
        Toast.makeText(activity,
                registerNew ? "Đang tạo tài khoản mới & sao lưu lịch sử phim..."
                        : "Đang đăng nhập & đồng bộ lịch sử phim...",
                Toast.LENGTH_LONG).show();
        syncManager.authenticateWithPassword(account, password, profileName, registerNew,
                new CloudSyncManager.LoginCallback() {
                    @Override
                    public void onSuccess(FirebaseSyncClient.AuthSession session, CloudSyncManager.SyncResult initialSync) {
                        if (!isActivitySafe()) return;
                        String action = registerNew ? "Đã đăng ký @" : "Đã đăng nhập @";
                        Toast.makeText(activity,
                                action + session.username + " • " + initialSync.summary,
                                Toast.LENGTH_LONG).show();
                    }

                    @Override
                    public void onError(String message) {
                        if (!isActivitySafe()) return;
                        new AlertDialog.Builder(activity)
                                .setTitle(registerNew ? "Đăng ký chưa thành công" : "Đăng nhập chưa thành công")
                                .setMessage(message)
                                .setPositiveButton("Thử lại", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        showPasswordLoginDialog(account, profileName);
                                    }
                                })
                                .setNegativeButton("Đóng", null)
                                .show();
                    }
                });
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
