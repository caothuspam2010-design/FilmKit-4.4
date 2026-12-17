package com.filmkit.android44.sync;

import com.filmkit.android44.BuildConfig;
import com.filmkit.android44.network.ApiClient;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;

import okhttp3.CacheControl;
import okhttp3.FormBody;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Pure HTTPS REST client for GitHub Private Gist cloud backup and optional GitHub Device Flow.
 * Runs over ApiClient's Conscrypt TLS 1.3/1.2 + FallbackDns OkHttpClient (zero Play Services).
 */
public final class GitHubSyncClient {
    public static final String GIST_DESCRIPTION = "FilmKit 4.4 Cloud Backup (Private - Do Not Delete)";
    public static final String CREATE_TOKEN_URL =
            "https://github.com/settings/tokens/new?scopes=gist&description=FilmKit%204.4%20Sync";
    public static final String DEVICE_VERIFY_URL = "https://github.com/login/device";

    private static final String API_BASE = "https://api.github.com";
    private static final String GITHUB_WEB_BASE = "https://github.com";
    private static final String API_VERSION = "2022-11-28";
    private static final String USER_AGENT = "FilmKit/" + BuildConfig.VERSION_NAME + " (Android)";
    private static final MediaType JSON_MEDIA = MediaType.parse("application/json; charset=utf-8");

    public static final class AccountInfo {
        public final String username;
        public final String displayName;
        public final String scopes;

        public AccountInfo(String username, String displayName, String scopes) {
            this.username = username;
            this.displayName = displayName;
            this.scopes = scopes;
        }
    }

    public static final class RemoteBackup {
        public final String gistId;
        public final SyncSnapshot snapshot;

        public RemoteBackup(String gistId, SyncSnapshot snapshot) {
            this.gistId = gistId;
            this.snapshot = snapshot;
        }
    }

    public static final class DeviceCodeResponse {
        public final String deviceCode;
        public final String userCode;
        public final String verificationUri;
        public final int expiresInSec;
        public final int intervalSec;

        public DeviceCodeResponse(String deviceCode, String userCode, String verificationUri,
                                  int expiresInSec, int intervalSec) {
            this.deviceCode = deviceCode;
            this.userCode = userCode;
            this.verificationUri = verificationUri;
            this.expiresInSec = expiresInSec;
            this.intervalSec = intervalSec;
        }
    }

    public static final class DevicePollResult {
        public final String accessToken;
        public final String errorCode;
        public final int nextIntervalSec;

        public DevicePollResult(String accessToken, String errorCode, int nextIntervalSec) {
            this.accessToken = accessToken;
            this.errorCode = errorCode;
            this.nextIntervalSec = nextIntervalSec;
        }
    }

    private final OkHttpClient httpClient;

    public GitHubSyncClient() {
        this(ApiClient.getInstance().getOkHttpClient());
    }

    public GitHubSyncClient(OkHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    public static String buildBackupFileName(String profileName) {
        return "filmkit_backup_" + SyncSnapshot.normalizeProfileName(profileName) + ".json";
    }

    public static boolean hasGistScopeIfReported(String scopesHeader) {
        if (scopesHeader == null || scopesHeader.trim().isEmpty()) {
            // Fine-grained PATs do not emit X-OAuth-Scopes; allow and let Gist API verify
            return true;
        }
        String[] parts = scopesHeader.split(",");
        for (String p : parts) {
            if ("gist".equalsIgnoreCase(p.trim())) {
                return true;
            }
        }
        return false;
    }

    public AccountInfo verifyToken(String rawToken) throws IOException {
        String token = sanitizeToken(rawToken);
        if (token.isEmpty()) {
            throw new IOException("Mã Token GitHub không được để trống");
        }
        Request req = baseApiRequest(API_BASE + "/user", token).get().build();
        Response resp = null;
        try {
            resp = httpClient.newCall(req).execute();
            int code = resp.code();
            String scopes = resp.header("X-OAuth-Scopes", "");
            String body = readBodyString(resp);
            if (code == 401) {
                throw new IOException("Token GitHub không hợp lệ hoặc đã hết hạn (HTTP 401)");
            }
            if (!resp.isSuccessful()) {
                throw new IOException("Không xác thực được tài khoản GitHub (HTTP " + code + ")");
            }
            AccountInfo info = parseUserJson(body, scopes);
            if (info == null || info.username.isEmpty()) {
                throw new IOException("Không đọc được thông tin tài khoản GitHub");
            }
            if (!hasGistScopeIfReported(scopes)) {
                throw new IOException("Token thiếu quyền 'gist'. Vui lòng tạo lại Token có tick ô gist.");
            }
            return info;
        } finally {
            closeQuietly(resp);
        }
    }

    public RemoteBackup fetchBackup(String rawToken, String cachedGistId, String profileName) throws IOException {
        String token = sanitizeToken(rawToken);
        String fileName = buildBackupFileName(profileName);

        if (cachedGistId != null && !cachedGistId.trim().isEmpty()) {
            RemoteBackup direct = fetchGistById(token, cachedGistId.trim(), fileName);
            if (direct != null) {
                return direct;
            }
        }

        Request listReq = baseApiRequest(API_BASE + "/gists?per_page=100", token).get().build();
        Response listResp = null;
        String foundGistId = null;
        try {
            listResp = httpClient.newCall(listReq).execute();
            int code = listResp.code();
            String body = readBodyString(listResp);
            if (code == 401 || code == 403) {
                throw new IOException("Token GitHub không có quyền đọc Gist (HTTP " + code + ")");
            }
            if (!listResp.isSuccessful()) {
                throw new IOException("Lỗi tải danh sách sao lưu GitHub (HTTP " + code + ")");
            }
            foundGistId = findBackupGistIdFromListJson(body, fileName);
        } finally {
            closeQuietly(listResp);
        }

        if (foundGistId == null || foundGistId.isEmpty()) {
            return new RemoteBackup("", null);
        }
        RemoteBackup fetched = fetchGistById(token, foundGistId, fileName);
        return fetched != null ? fetched : new RemoteBackup(foundGistId, null);
    }

    public String saveBackup(String rawToken, String existingGistId, String profileName, SyncSnapshot snapshot)
            throws IOException {
        String token = sanitizeToken(rawToken);
        String fileName = buildBackupFileName(profileName);
        String jsonContent = SyncSnapshot.toJson(snapshot);

        JsonObject fileObj = new JsonObject();
        fileObj.addProperty("content", jsonContent);
        JsonObject filesObj = new JsonObject();
        filesObj.add(fileName, fileObj);

        JsonObject payload = new JsonObject();
        payload.addProperty("description", GIST_DESCRIPTION);
        payload.add("files", filesObj);

        if (existingGistId != null && !existingGistId.trim().isEmpty()) {
            String patchUrl = API_BASE + "/gists/" + existingGistId.trim();
            Request patchReq = baseApiRequest(patchUrl, token)
                    .patch(RequestBody.create(JSON_MEDIA, payload.toString()))
                    .build();
            Response patchResp = null;
            try {
                patchResp = httpClient.newCall(patchReq).execute();
                int code = patchResp.code();
                String body = readBodyString(patchResp);
                if (patchResp.isSuccessful()) {
                    String returnedId = extractGistId(body);
                    return !returnedId.isEmpty() ? returnedId : existingGistId.trim();
                }
                if (code != 404) {
                    throw new IOException("Không lưu được bản sao lưu GitHub (HTTP " + code + ")");
                }
            } finally {
                closeQuietly(patchResp);
            }
        }

        payload.addProperty("public", false);
        Request createReq = baseApiRequest(API_BASE + "/gists", token)
                .post(RequestBody.create(JSON_MEDIA, payload.toString()))
                .build();
        Response createResp = null;
        try {
            createResp = httpClient.newCall(createReq).execute();
            int code = createResp.code();
            String body = readBodyString(createResp);
            if (!createResp.isSuccessful()) {
                if (code == 401 || code == 403) {
                    throw new IOException("Token thiếu quyền ghi Private Gist (HTTP " + code + ")");
                }
                throw new IOException("Không tạo được kho sao lưu GitHub Gist (HTTP " + code + ")");
            }
            String newId = extractGistId(body);
            if (newId.isEmpty()) {
                throw new IOException("GitHub không trả về mã Gist sau khi lưu");
            }
            return newId;
        } finally {
            closeQuietly(createResp);
        }
    }

    public DeviceCodeResponse requestDeviceCode(String clientId) throws IOException {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IOException("Thiếu GitHub OAuth Client ID");
        }
        RequestBody form = new FormBody.Builder()
                .add("client_id", clientId.trim())
                .add("scope", "gist")
                .build();
        Request req = new Request.Builder()
                .url(GITHUB_WEB_BASE + "/login/device/code")
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .post(form)
                .build();
        Response resp = null;
        try {
            resp = httpClient.newCall(req).execute();
            String body = readBodyString(resp);
            if (!resp.isSuccessful()) {
                throw new IOException("GitHub Device Flow lỗi HTTP " + resp.code());
            }
            DeviceCodeResponse parsed = parseDeviceCodeJson(body);
            if (parsed == null) {
                throw new IOException("Không lấy được mã đăng nhập thiết bị từ GitHub");
            }
            return parsed;
        } finally {
            closeQuietly(resp);
        }
    }

    public DevicePollResult pollDeviceToken(String clientId, String deviceCode) throws IOException {
        RequestBody form = new FormBody.Builder()
                .add("client_id", clientId.trim())
                .add("device_code", deviceCode.trim())
                .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                .build();
        Request req = new Request.Builder()
                .url(GITHUB_WEB_BASE + "/login/oauth/access_token")
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .post(form)
                .build();
        Response resp = null;
        try {
            resp = httpClient.newCall(req).execute();
            String body = readBodyString(resp);
            if (!resp.isSuccessful()) {
                throw new IOException("Lỗi kiểm tra xác nhận thiết bị (HTTP " + resp.code() + ")");
            }
            return parseDevicePollJson(body);
        } finally {
            closeQuietly(resp);
        }
    }

    private RemoteBackup fetchGistById(String token, String gistId, String fileName) throws IOException {
        Request req = baseApiRequest(API_BASE + "/gists/" + gistId, token).get().build();
        Response resp = null;
        try {
            resp = httpClient.newCall(req).execute();
            int code = resp.code();
            if (code == 404) {
                return null;
            }
            String body = readBodyString(resp);
            if (code == 401 || code == 403) {
                throw new IOException("Token GitHub không có quyền truy cập Gist (HTTP " + code + ")");
            }
            if (!resp.isSuccessful()) {
                throw new IOException("Lỗi tải bản sao lưu Gist (HTTP " + code + ")");
            }

            JsonObject root = parseObject(body);
            if (root == null) {
                return new RemoteBackup(gistId, null);
            }
            JsonObject files = root.has("files") && root.get("files").isJsonObject()
                    ? root.getAsJsonObject("files") : null;
            if (files == null || !files.has(fileName) || !files.get(fileName).isJsonObject()) {
                return new RemoteBackup(gistId, null);
            }

            JsonObject fileObj = files.getAsJsonObject(fileName);
            boolean truncated = fileObj.has("truncated") && fileObj.get("truncated").isJsonPrimitive()
                    && fileObj.get("truncated").getAsBoolean();
            String content = getJsonStr(fileObj, "content");
            if (truncated) {
                String rawUrl = getJsonStr(fileObj, "raw_url");
                if (!rawUrl.isEmpty()) {
                    content = fetchRawFile(token, rawUrl);
                }
            }
            SyncSnapshot snapshot = content.isEmpty() ? null : SyncSnapshot.fromJson(content);
            return new RemoteBackup(gistId, snapshot);
        } finally {
            closeQuietly(resp);
        }
    }

    private String fetchRawFile(String token, String rawUrl) throws IOException {
        Request req = baseApiRequest(rawUrl, token).get().build();
        Response resp = null;
        try {
            resp = httpClient.newCall(req).execute();
            if (!resp.isSuccessful()) {
                throw new IOException("Không tải được nội dung sao lưu Gist (HTTP " + resp.code() + ")");
            }
            return readBodyString(resp);
        } finally {
            closeQuietly(resp);
        }
    }

    private Request.Builder baseApiRequest(String url, String token) {
        return new Request.Builder()
                .url(url)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", API_VERSION)
                .header("Authorization", "Bearer " + token);
    }

    static AccountInfo parseUserJson(String json, String scopes) {
        JsonObject obj = parseObject(json);
        if (obj == null) return null;
        String login = getJsonStr(obj, "login");
        String name = getJsonStr(obj, "name");
        if (login.isEmpty()) return null;
        return new AccountInfo(login, name.isEmpty() ? login : name, scopes != null ? scopes : "");
    }

    static String findBackupGistIdFromListJson(String json, String targetFileName) {
        if (json == null || json.trim().isEmpty()) return null;
        try {
            JsonElement parsed = new JsonParser().parse(json.trim());
            if (parsed == null || !parsed.isJsonArray()) return null;
            JsonArray arr = parsed.getAsJsonArray();
            String descriptionMatchId = null;
            for (int i = 0; i < arr.size(); i++) {
                JsonElement el = arr.get(i);
                if (el == null || !el.isJsonObject()) continue;
                JsonObject gist = el.getAsJsonObject();
                String id = getJsonStr(gist, "id");
                if (id.isEmpty()) continue;

                JsonObject files = gist.has("files") && gist.get("files").isJsonObject()
                        ? gist.getAsJsonObject("files") : null;
                if (files != null) {
                    if (files.has(targetFileName)) {
                        return id;
                    }
                    for (Map.Entry<String, JsonElement> entry : files.entrySet()) {
                        String key = entry.getKey();
                        if (key != null && key.toLowerCase(Locale.US).startsWith("filmkit_backup_")) {
                            descriptionMatchId = id;
                            break;
                        }
                    }
                }
                if (descriptionMatchId == null) {
                    String desc = getJsonStr(gist, "description");
                    if (GIST_DESCRIPTION.equalsIgnoreCase(desc) || desc.toLowerCase(Locale.US).contains("filmkit 4.4 cloud backup")) {
                        descriptionMatchId = id;
                    }
                }
            }
            return descriptionMatchId;
        } catch (Exception ignored) {
            return null;
        }
    }

    static DeviceCodeResponse parseDeviceCodeJson(String json) {
        JsonObject obj = parseObject(json);
        if (obj == null) return null;
        String deviceCode = getJsonStr(obj, "device_code");
        String userCode = getJsonStr(obj, "user_code");
        String verifyUri = getJsonStr(obj, "verification_uri");
        if (verifyUri.isEmpty()) verifyUri = DEVICE_VERIFY_URL;
        int expiresIn = getJsonInt(obj, "expires_in", 900);
        int interval = Math.max(5, getJsonInt(obj, "interval", 5));
        if (deviceCode.isEmpty() || userCode.isEmpty()) return null;
        return new DeviceCodeResponse(deviceCode, userCode, verifyUri, expiresIn, interval);
    }

    static DevicePollResult parseDevicePollJson(String json) {
        JsonObject obj = parseObject(json);
        if (obj == null) {
            return new DevicePollResult("", "invalid_response", 5);
        }
        String token = getJsonStr(obj, "access_token");
        String error = getJsonStr(obj, "error");
        int interval = Math.max(5, getJsonInt(obj, "interval", 5));
        return new DevicePollResult(token, error, interval);
    }

    private static String extractGistId(String json) {
        JsonObject obj = parseObject(json);
        return obj != null ? getJsonStr(obj, "id") : "";
    }

    private static JsonObject parseObject(String json) {
        if (json == null || json.trim().isEmpty()) return null;
        try {
            JsonElement el = new JsonParser().parse(json.trim());
            return (el != null && el.isJsonObject()) ? el.getAsJsonObject() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String getJsonStr(JsonObject obj, String key) {
        if (obj == null || !obj.has(key)) return "";
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) return "";
        String val = el.getAsString();
        return val != null ? val.trim() : "";
    }

    private static int getJsonInt(JsonObject obj, String key, int defVal) {
        if (obj == null || !obj.has(key)) return defVal;
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) return defVal;
        try {
            return el.getAsInt();
        } catch (Exception ignored) {
            return defVal;
        }
    }

    private static String sanitizeToken(String raw) {
        if (raw == null) return "";
        return raw.trim().replaceAll("\\s+", "");
    }

    private static String readBodyString(Response resp) throws IOException {
        if (resp == null) return "";
        ResponseBody body = resp.body();
        return body != null ? body.string() : "";
    }

    private static void closeQuietly(Response resp) {
        if (resp != null) {
            try {
                resp.close();
            } catch (Exception ignored) {
            }
        }
    }
}
