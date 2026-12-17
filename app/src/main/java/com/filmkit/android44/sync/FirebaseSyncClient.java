package com.filmkit.android44.sync;

import com.filmkit.android44.network.ApiClient;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Pattern;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Pure HTTPS REST client for Firebase Authentication (Email/Password) and
 * Cloud Firestore per-user sync storage.
 *
 * Uses OkHttp + Conscrypt TLS 1.3/1.2 + FallbackDns so it works natively on
 * Android 4.4.2 KitKat TV Box without Google Play Services or native Firebase SDKs.
 */
public final class FirebaseSyncClient {
    public static final String PROJECT_ID = "filmkit-sync";
    private static final String WEB_API_KEY = "AIzaSyAyXGQ_QG3TUr_nCONemnOI6236uO9IdeE";
    static final String VIRTUAL_EMAIL_DOMAIN = "@filmkit.app";

    private static final String SIGN_UP_BASE = "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=";
    private static final String SIGN_IN_BASE = "https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=";
    private static final String REFRESH_TOKEN_BASE = "https://securetoken.googleapis.com/v1/token?key=";
    private static final String FIRESTORE_DOC_BASE =
            "https://firestore.googleapis.com/v1/projects/" + PROJECT_ID + "/databases/(default)/documents";

    private static final MediaType JSON_MEDIA = MediaType.parse("application/json; charset=utf-8");
    private static final MediaType FORM_MEDIA = MediaType.parse("application/x-www-form-urlencoded; charset=utf-8");

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-z0-9._-]{3,40}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final int MAX_PAYLOAD_BYTES = 490_000;
    private static final long TOKEN_REFRESH_SKEW_MS = 5L * 60L * 1000L;

    public static final class AuthSession {
        public final String uid;
        public final String email;
        public final String username;
        public final String idToken;
        public final String refreshToken;
        public final long expiresAtMs;

        public AuthSession(String uid, String email, String username,
                           String idToken, String refreshToken, long expiresAtMs) {
            this.uid = uid != null ? uid : "";
            this.email = email != null ? email : "";
            this.username = username != null ? username : "";
            this.idToken = idToken != null ? idToken : "";
            this.refreshToken = refreshToken != null ? refreshToken : "";
            this.expiresAtMs = expiresAtMs;
        }
    }

    public static final class AuthExpiredException extends IOException {
        public AuthExpiredException(String message) {
            super(message);
        }
    }

    private final OkHttpClient client;

    public FirebaseSyncClient() {
        this(ApiClient.getInstance().getOkHttpClient());
    }

    FirebaseSyncClient(OkHttpClient client) {
        this.client = client;
    }

    /**
     * Converts either a simple username (e.g. "nam123" -> "nam123@filmkit.app")
     * or a real email address into a normalized lowercase email for Firebase Auth.
     */
    public static String normalizeAccountToEmail(String rawAccount) {
        if (rawAccount == null) {
            throw new IllegalArgumentException("Vui lòng nhập tên tài khoản hoặc Email.");
        }
        String trimmed = rawAccount.trim().toLowerCase(Locale.US);
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng nhập tên tài khoản hoặc Email.");
        }
        if (trimmed.contains("@")) {
            if (!EMAIL_PATTERN.matcher(trimmed).matches() || trimmed.length() > 120) {
                throw new IllegalArgumentException("Địa chỉ Email không hợp lệ.");
            }
            return trimmed;
        }
        String compact = trimmed.replaceAll("\\s+", "");
        if (!USERNAME_PATTERN.matcher(compact).matches()) {
            throw new IllegalArgumentException(
                    "Tên tài khoản cần dài 3–40 ký tự, chỉ gồm chữ không dấu, số, dấu chấm (.), gạch dưới (_) hoặc gạch ngang (-).");
        }
        return compact + VIRTUAL_EMAIL_DOMAIN;
    }

    /**
     * Converts a Firebase Auth email back into a clean display username
     * (strips the internal @filmkit.app suffix when user signed up with a short username).
     */
    public static String toDisplayUsername(String email) {
        if (email == null) return "";
        String trimmed = email.trim();
        String lower = trimmed.toLowerCase(Locale.US);
        if (lower.endsWith(VIRTUAL_EMAIL_DOMAIN)) {
            return trimmed.substring(0, trimmed.length() - VIRTUAL_EMAIL_DOMAIN.length());
        }
        return trimmed;
    }

    public static boolean isTokenExpiringSoon(long expiresAtMs, long nowMs) {
        return expiresAtMs <= 0L || (expiresAtMs - nowMs) <= TOKEN_REFRESH_SKEW_MS;
    }

    public AuthSession signUp(String rawAccount, String password) throws IOException {
        String email = normalizeAccountToEmail(rawAccount);
        validatePasswordForSignUp(password);
        return executePasswordAuth(SIGN_UP_BASE + WEB_API_KEY, email, password);
    }

    public AuthSession signIn(String rawAccount, String password) throws IOException {
        String email = normalizeAccountToEmail(rawAccount);
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng nhập mật khẩu.");
        }
        return executePasswordAuth(SIGN_IN_BASE + WEB_API_KEY, email, password);
    }

    public AuthSession refreshIdToken(String refreshToken, String existingEmail) throws IOException {
        if (refreshToken == null || refreshToken.trim().isEmpty()) {
            throw new AuthExpiredException("Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.");
        }
        String form = "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(refreshToken.trim(), "UTF-8");
        Request req = new Request.Builder()
                .url(REFRESH_TOKEN_BASE + WEB_API_KEY)
                .post(RequestBody.create(FORM_MEDIA, form))
                .header("Accept", "application/json")
                .build();

        Response resp = client.newCall(req).execute();
        try {
            int code = resp.code();
            String body = readBody(resp);
            if (code == 400 || code == 401 || code == 403) {
                String errCode = extractFirebaseErrorCode(body);
                throw new AuthExpiredException(mapFirebaseErrorMessage(errCode, "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."));
            }
            if (code < 200 || code >= 300) {
                throw new IOException("Không làm mới được phiên đăng nhập (HTTP " + code + ")");
            }
            return parseRefreshTokenResponse(body, existingEmail, System.currentTimeMillis());
        } finally {
            resp.close();
        }
    }

    /**
     * Fetches the user's synced snapshot for the given profile from Firestore.
     * Returns null if no backup document exists yet (HTTP 404).
     */
    public SyncSnapshot fetchBackup(String uid, String idToken, String profileName) throws IOException {
        if (uid == null || uid.trim().isEmpty() || idToken == null || idToken.trim().isEmpty()) {
            throw new AuthExpiredException("Chưa có phiên đăng nhập hợp lệ.");
        }
        String url = buildProfileDocUrl(uid.trim(), profileName);
        Request req = new Request.Builder()
                .url(url)
                .get()
                .header("Authorization", "Bearer " + idToken.trim())
                .header("Accept", "application/json")
                .build();

        Response resp = client.newCall(req).execute();
        try {
            int code = resp.code();
            if (code == 404) {
                return null;
            }
            String body = readBody(resp);
            if (code == 401) {
                throw new AuthExpiredException("Phiên đăng nhập hết hạn, đang tự làm mới...");
            }
            if (code == 403) {
                throw new IOException("Không có quyền truy cập dữ liệu sao lưu (HTTP 403).");
            }
            if (code < 200 || code >= 300) {
                throw new IOException("Không thể tải dữ liệu sao lưu từ đám mây (HTTP " + code + ")");
            }
            return parseFirestoreBackupDocument(body);
        } finally {
            resp.close();
        }
    }

    /**
     * Saves (creates or updates) the user's merged snapshot to Firestore.
     */
    public void saveBackup(String uid, String idToken, String username, String profileName,
                           SyncSnapshot snapshot, long nowMs) throws IOException {
        if (uid == null || uid.trim().isEmpty() || idToken == null || idToken.trim().isEmpty()) {
            throw new AuthExpiredException("Chưa có phiên đăng nhập hợp lệ.");
        }
        String cleanUid = uid.trim();
        String normProfile = SyncSnapshot.normalizeProfileName(profileName);
        String payloadJson = buildBoundedPayloadJson(snapshot);
        String docJson = buildFirestoreDocumentJson(cleanUid, username, normProfile, nowMs, payloadJson);

        String url = buildProfileDocUrl(cleanUid, normProfile);
        Request req = new Request.Builder()
                .url(url)
                .patch(RequestBody.create(JSON_MEDIA, docJson))
                .header("Authorization", "Bearer " + idToken.trim())
                .header("Accept", "application/json")
                .build();

        Response resp = client.newCall(req).execute();
        try {
            int code = resp.code();
            String body = readBody(resp);
            if (code == 401) {
                throw new AuthExpiredException("Phiên đăng nhập hết hạn, đang tự làm mới...");
            }
            if (code == 403) {
                throw new IOException("Máy chủ từ chối lưu dữ liệu sao lưu (HTTP 403).");
            }
            if (code < 200 || code >= 300) {
                String err = extractFirebaseErrorCode(body);
                throw new IOException(err.isEmpty()
                        ? ("Không thể lưu dữ liệu sao lưu lên đám mây (HTTP " + code + ")")
                        : ("Lỗi lưu sao lưu: " + err));
            }
        } finally {
            resp.close();
        }
    }

    private AuthSession executePasswordAuth(String url, String email, String password) throws IOException {
        JsonObject payload = new JsonObject();
        payload.addProperty("email", email);
        payload.addProperty("password", password);
        payload.addProperty("returnSecureToken", true);

        Request req = new Request.Builder()
                .url(url)
                .post(RequestBody.create(JSON_MEDIA, payload.toString()))
                .header("Accept", "application/json")
                .build();

        Response resp = client.newCall(req).execute();
        try {
            int code = resp.code();
            String body = readBody(resp);
            if (code < 200 || code >= 300) {
                String errCode = extractFirebaseErrorCode(body);
                throw new IOException(mapFirebaseErrorMessage(errCode, "Không thể xác thực tài khoản (HTTP " + code + ")"));
            }
            return parsePasswordAuthResponse(body, System.currentTimeMillis());
        } finally {
            resp.close();
        }
    }

    static AuthSession parsePasswordAuthResponse(String json, long nowMs) throws IOException {
        JsonObject obj = parseJsonObject(json);
        String uid = getString(obj, "localId");
        String email = getString(obj, "email");
        String idToken = getString(obj, "idToken");
        String refreshToken = getString(obj, "refreshToken");
        long expiresInSec = parseLong(getString(obj, "expiresIn"), 3600L);

        if (uid.isEmpty() || idToken.isEmpty() || refreshToken.isEmpty()) {
            throw new IOException("Phản hồi đăng nhập từ máy chủ không đầy đủ.");
        }
        return new AuthSession(uid, email, toDisplayUsername(email), idToken, refreshToken,
                nowMs + (expiresInSec * 1000L));
    }

    static AuthSession parseRefreshTokenResponse(String json, String existingEmail, long nowMs) throws IOException {
        JsonObject obj = parseJsonObject(json);
        String uid = getString(obj, "user_id");
        String idToken = getString(obj, "id_token");
        String refreshToken = getString(obj, "refresh_token");
        long expiresInSec = parseLong(getString(obj, "expires_in"), 3600L);

        if (uid.isEmpty() || idToken.isEmpty() || refreshToken.isEmpty()) {
            throw new AuthExpiredException("Không làm mới được phiên đăng nhập. Vui lòng đăng nhập lại.");
        }
        String email = existingEmail != null ? existingEmail.trim() : "";
        return new AuthSession(uid, email, toDisplayUsername(email), idToken, refreshToken,
                nowMs + (expiresInSec * 1000L));
    }

    static String buildFirestoreDocumentJson(String uid, String username, String profileName,
                                             long updatedAtMs, String payloadJson) {
        String cleanUser = username != null ? username.trim() : "";
        if (cleanUser.isEmpty()) {
            cleanUser = "user";
        }
        if (cleanUser.length() > 64) {
            cleanUser = cleanUser.substring(0, 64);
        }
        String normProfile = SyncSnapshot.normalizeProfileName(profileName);
        long safeUpdatedAt = updatedAtMs > 0L ? updatedAtMs : System.currentTimeMillis();
        String safePayload = (payloadJson != null && payloadJson.length() >= 2) ? payloadJson : "{}";

        JsonObject fields = new JsonObject();
        fields.add("uid", stringField(uid));
        fields.add("username", stringField(cleanUser));
        fields.add("profileName", stringField(normProfile));
        fields.add("schemaVersion", integerField(SyncSnapshot.CURRENT_SCHEMA_VERSION));
        fields.add("updatedAt", integerField(safeUpdatedAt));
        fields.add("payloadJson", stringField(safePayload));

        JsonObject doc = new JsonObject();
        doc.add("fields", fields);
        return doc.toString();
    }

    static SyncSnapshot parseFirestoreBackupDocument(String json) {
        JsonObject doc = parseJsonObject(json);
        if (doc == null || !doc.has("fields") || !doc.get("fields").isJsonObject()) {
            return null;
        }
        JsonObject fields = doc.getAsJsonObject("fields");
        if (!fields.has("payloadJson") || !fields.get("payloadJson").isJsonObject()) {
            return null;
        }
        JsonObject payloadField = fields.getAsJsonObject("payloadJson");
        String payloadJson = getString(payloadField, "stringValue");
        if (payloadJson.isEmpty()) {
            return null;
        }
        return SyncSnapshot.fromJson(payloadJson);
    }

    static String buildBoundedPayloadJson(SyncSnapshot snapshot) {
        String json = SyncSnapshot.toJson(snapshot);
        if (utf8Length(json) <= MAX_PAYLOAD_BYTES || snapshot == null) {
            return json;
        }
        SyncSnapshot trimmed = SyncSnapshot.fromJson(json);
        if (trimmed.history == null) {
            trimmed.history = new ArrayList<>();
        }
        while (utf8Length(json) > MAX_PAYLOAD_BYTES && trimmed.history.size() > 20) {
            trimmed.history.remove(trimmed.history.size() - 1);
            json = SyncSnapshot.toJson(trimmed);
        }
        return json;
    }

    static String extractFirebaseErrorCode(String body) {
        if (body == null || body.trim().isEmpty()) {
            return "";
        }
        try {
            JsonObject obj = parseJsonObject(body);
            if (obj != null && obj.has("error")) {
                JsonElement errEl = obj.get("error");
                if (errEl.isJsonObject()) {
                    String msg = getString(errEl.getAsJsonObject(), "message");
                    if (!msg.isEmpty()) {
                        return msg;
                    }
                } else if (errEl.isJsonPrimitive()) {
                    return errEl.getAsString();
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    static String mapFirebaseErrorMessage(String rawCode, String fallback) {
        if (rawCode == null || rawCode.trim().isEmpty()) {
            return fallback;
        }
        String upper = rawCode.trim().toUpperCase(Locale.US);
        if (upper.startsWith("EMAIL_EXISTS")) {
            return "Tên tài khoản này đã được đăng ký. Hãy chọn Đăng nhập hoặc chọn tên tài khoản khác.";
        }
        if (upper.startsWith("INVALID_LOGIN_CREDENTIALS")
                || upper.startsWith("EMAIL_NOT_FOUND")
                || upper.startsWith("INVALID_PASSWORD")) {
            return "Sai tên tài khoản hoặc mật khẩu. Vui lòng kiểm tra lại.";
        }
        if (upper.startsWith("WEAK_PASSWORD")) {
            return "Mật khẩu quá yếu. Vui lòng dùng mật khẩu dài ít nhất 6 ký tự.";
        }
        if (upper.startsWith("INVALID_EMAIL")) {
            return "Tên tài khoản hoặc Email không hợp lệ.";
        }
        if (upper.startsWith("USER_DISABLED")) {
            return "Tài khoản này đã bị tạm khóa.";
        }
        if (upper.startsWith("TOO_MANY_ATTEMPTS_TRY_LATER")) {
            return "Bạn đã thử quá nhiều lần. Vui lòng chờ vài phút rồi thử lại.";
        }
        if (upper.startsWith("OPERATION_NOT_ALLOWED")) {
            return "Chế độ đăng nhập bằng mật khẩu chưa được bật trên máy chủ.";
        }
        if (upper.startsWith("TOKEN_EXPIRED")
                || upper.startsWith("INVALID_REFRESH_TOKEN")
                || upper.startsWith("USER_NOT_FOUND")) {
            return "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.";
        }
        return fallback;
    }

    private static void validatePasswordForSignUp(String password) {
        if (password == null || password.length() < 6) {
            throw new IllegalArgumentException("Mật khẩu cần ít nhất 6 ký tự.");
        }
        if (password.length() > 128) {
            throw new IllegalArgumentException("Mật khẩu quá dài (tối đa 128 ký tự).");
        }
    }

    private static String buildProfileDocUrl(String uid, String profileName) throws IOException {
        String normProfile = SyncSnapshot.normalizeProfileName(profileName);
        return FIRESTORE_DOC_BASE
                + "/users/" + URLEncoder.encode(uid, "UTF-8")
                + "/profiles/" + URLEncoder.encode(normProfile, "UTF-8");
    }

    private static JsonObject stringField(String val) {
        JsonObject field = new JsonObject();
        field.addProperty("stringValue", val != null ? val : "");
        return field;
    }

    private static JsonObject integerField(long val) {
        JsonObject field = new JsonObject();
        field.addProperty("integerValue", String.valueOf(val));
        return field;
    }

    private static JsonObject parseJsonObject(String json) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        try {
            JsonElement el = new JsonParser().parse(json.trim());
            return (el != null && el.isJsonObject()) ? el.getAsJsonObject() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String getString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) {
            return "";
        }
        try {
            return obj.get(key).getAsString().trim();
        } catch (Exception ignored) {
            return "";
        }
    }

    private static long parseLong(String value, long defaultVal) {
        if (value == null || value.trim().isEmpty()) return defaultVal;
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ignored) {
            return defaultVal;
        }
    }

    private static int utf8Length(String s) {
        if (s == null) return 0;
        try {
            return s.getBytes("UTF-8").length;
        } catch (Exception ignored) {
            return s.length();
        }
    }

    private static String readBody(Response resp) throws IOException {
        ResponseBody body = resp.body();
        return body != null ? body.string() : "";
    }
}
