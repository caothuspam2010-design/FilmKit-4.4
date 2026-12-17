package com.filmkit.android44.sync;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.security.SecureRandom;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Ephemeral local Wi-Fi HTTP pairing server for Android TV Box (KitKat API 19+).
 * Lets the user open a simple mobile page on the same Wi-Fi, enter the 6-digit PIN
 * displayed on the TV, and type their FilmKit Username/Email + Password comfortably
 * from their phone instead of using a TV remote.
 */
public final class TvLoginPairingServer {
    public static final int PREFERRED_PORT = 8765;
    private static final int MAX_REQUEST_BYTES = 16 * 1024;
    private static final int SOCKET_TIMEOUT_MS = 5000;
    private static final int MAX_PIN_ATTEMPTS = 5;

    public interface PairingListener {
        void onCredentialsReceived(String account, String password, String profileName, boolean registerNew);
    }

    private final PairingListener listener;
    private final String pin;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicInteger failedAttempts = new AtomicInteger(0);
    private ServerSocket serverSocket;
    private Thread acceptThread;
    private int boundPort = -1;

    public TvLoginPairingServer(PairingListener listener) {
        this(listener, generateSixDigitPin());
    }

    TvLoginPairingServer(PairingListener listener, String pin) {
        this.listener = listener;
        this.pin = pin;
    }

    public static String generateSixDigitPin() {
        SecureRandom rng = new SecureRandom();
        int val = rng.nextInt(1000000);
        return String.format(Locale.US, "%06d", val);
    }

    public synchronized String start() throws IOException {
        return start(PREFERRED_PORT);
    }

    public synchronized String start(int preferredPort) throws IOException {
        if (running.get() && boundPort > 0) {
            return buildPairingUrl();
        }
        ServerSocket sock;
        try {
            sock = new ServerSocket(preferredPort);
        } catch (IOException busy) {
            sock = new ServerSocket(0);
        }
        this.serverSocket = sock;
        this.boundPort = sock.getLocalPort();
        this.running.set(true);
        this.failedAttempts.set(0);

        final ServerSocket activeSock = sock;
        acceptThread = new Thread(new Runnable() {
            @Override
            public void run() {
                while (running.get() && !activeSock.isClosed()) {
                    Socket client = null;
                    try {
                        client = activeSock.accept();
                        handleClient(client);
                    } catch (IOException ignored) {
                        if (!running.get()) {
                            break;
                        }
                    } finally {
                        if (client != null) {
                            try {
                                client.close();
                            } catch (IOException ignored) {
                            }
                        }
                    }
                }
            }
        }, "FilmKit-TvPairingServer");
        acceptThread.setDaemon(true);
        acceptThread.start();
        return buildPairingUrl();
    }

    public synchronized void stop() {
        running.set(false);
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
            serverSocket = null;
        }
        boundPort = -1;
    }

    public String getPin() {
        return pin;
    }

    public int getPort() {
        return boundPort;
    }

    public String buildPairingUrl() {
        String ip = detectLocalIpv4Address();
        return "http://" + ip + ":" + boundPort;
    }

    public static String detectLocalIpv4Address() {
        String fallbackPrivate = null;
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface iface = ifaces.nextElement();
                if (iface == null || !iface.isUp() || iface.isLoopback() || iface.isVirtual()) {
                    continue;
                }
                Enumeration<InetAddress> addrs = iface.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (!(addr instanceof Inet4Address) || addr.isLoopbackAddress() || addr.isLinkLocalAddress()) {
                        continue;
                    }
                    String host = addr.getHostAddress();
                    if (host == null) continue;
                    if (host.startsWith("192.168.")) {
                        return host;
                    }
                    if (fallbackPrivate == null && (host.startsWith("10.") || host.startsWith("172."))) {
                        fallbackPrivate = host;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return fallbackPrivate != null ? fallbackPrivate : "127.0.0.1";
    }

    private void handleClient(Socket socket) throws IOException {
        socket.setSoTimeout(SOCKET_TIMEOUT_MS);
        InputStream in = new BufferedInputStream(socket.getInputStream());
        OutputStream out = socket.getOutputStream();

        byte[] raw = readHttpRequest(in);
        if (raw.length == 0) {
            return;
        }
        String reqText = new String(raw, "UTF-8");
        int headerEnd = reqText.indexOf("\r\n\r\n");
        String headerPart = headerEnd >= 0 ? reqText.substring(0, headerEnd) : reqText;
        String bodyPart = headerEnd >= 0 ? reqText.substring(headerEnd + 4) : "";

        String[] lines = headerPart.split("\r\n");
        if (lines.length == 0) {
            return;
        }
        String[] reqLine = lines[0].split(" ");
        if (reqLine.length < 2) {
            writeHtml(out, 400, "Bad Request", buildStatusPage("Yêu cầu không hợp lệ", false));
            return;
        }
        String method = reqLine[0].toUpperCase(Locale.US);
        String path = reqLine[1];
        int qIdx = path.indexOf('?');
        if (qIdx >= 0) {
            path = path.substring(0, qIdx);
        }

        if ("GET".equals(method) && ("/".equals(path) || "/index.html".equals(path))) {
            writeHtml(out, 200, "OK", buildFormPage());
            return;
        }

        if ("POST".equals(method) && "/pair".equals(path)) {
            if (failedAttempts.get() >= MAX_PIN_ATTEMPTS) {
                writeHtml(out, 403, "Forbidden",
                        buildStatusPage("Đã nhập sai mã PIN quá 5 lần. Hãy đóng và mở lại mục Đăng nhập trên TV để tạo mã mới.", false));
                return;
            }
            Map<String, String> params = parseFormUrlEncoded(bodyPart);
            String submittedPin = params.get("pin") != null ? params.get("pin").trim() : "";
            String submittedAccount = params.get("account") != null ? params.get("account").trim() : "";
            String submittedPassword = params.get("password") != null ? params.get("password") : "";
            String submittedProfile = params.get("profile") != null ? params.get("profile").trim() : "default";
            String submittedMode = params.get("mode") != null ? params.get("mode").trim() : "login";
            boolean registerNew = "register".equalsIgnoreCase(submittedMode);

            if (!pin.equals(submittedPin)) {
                int left = Math.max(0, MAX_PIN_ATTEMPTS - failedAttempts.incrementAndGet());
                writeHtml(out, 403, "Forbidden",
                        buildStatusPage("Mã PIN 6 số không đúng (còn " + left + " lần thử). Hãy kiểm tra lại mã hiển thị trên màn hình TV.", false));
                return;
            }
            if (submittedAccount.isEmpty() || submittedPassword.isEmpty()) {
                writeHtml(out, 400, "Bad Request",
                        buildStatusPage("Vui lòng nhập đầy đủ Tên tài khoản và Mật khẩu.", false));
                return;
            }
            if (registerNew && submittedPassword.length() < 6) {
                writeHtml(out, 400, "Bad Request",
                        buildStatusPage("Mật khẩu đăng ký mới cần dài ít nhất 6 ký tự.", false));
                return;
            }

            writeHtml(out, 200, "OK",
                    buildStatusPage("Đã gửi thông tin tới TV! Vui lòng xem kết quả đăng nhập & đồng bộ trên màn hình TV.", true));
            if (listener != null) {
                listener.onCredentialsReceived(
                        submittedAccount,
                        submittedPassword,
                        SyncSnapshot.normalizeProfileName(submittedProfile),
                        registerNew);
            }
            return;
        }

        writeHtml(out, 404, "Not Found", buildStatusPage("Không tìm thấy trang", false));
    }

    private static byte[] readHttpRequest(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        int contentLength = -1;
        int headerEndPos = -1;

        while (bos.size() < MAX_REQUEST_BYTES) {
            int n = in.read(buf, 0, Math.min(buf.length, MAX_REQUEST_BYTES - bos.size()));
            if (n == -1) break;
            bos.write(buf, 0, n);
            byte[] current = bos.toByteArray();
            if (headerEndPos < 0) {
                headerEndPos = findHeaderEnd(current);
                if (headerEndPos >= 0) {
                    contentLength = extractContentLength(new String(current, 0, headerEndPos, "UTF-8"));
                }
            }
            if (headerEndPos >= 0) {
                int bodyReceived = current.length - (headerEndPos + 4);
                if (contentLength <= 0 || bodyReceived >= contentLength) {
                    break;
                }
            }
        }
        return bos.toByteArray();
    }

    private static int findHeaderEnd(byte[] data) {
        for (int i = 0; i <= data.length - 4; i++) {
            if (data[i] == '\r' && data[i + 1] == '\n' && data[i + 2] == '\r' && data[i + 3] == '\n') {
                return i;
            }
        }
        return -1;
    }

    private static int extractContentLength(String headers) {
        String[] lines = headers.split("\r\n");
        for (String line : lines) {
            int colon = line.indexOf(':');
            if (colon > 0 && "content-length".equalsIgnoreCase(line.substring(0, colon).trim())) {
                try {
                    return Math.max(0, Integer.parseInt(line.substring(colon + 1).trim()));
                } catch (NumberFormatException ignored) {
                    return 0;
                }
            }
        }
        return 0;
    }

    static Map<String, String> parseFormUrlEncoded(String body) {
        Map<String, String> map = new HashMap<>();
        if (body == null || body.trim().isEmpty()) {
            return map;
        }
        String[] pairs = body.split("&");
        for (String pair : pairs) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            try {
                String k = URLDecoder.decode(pair.substring(0, eq), "UTF-8").trim();
                String v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
                map.put(k, v);
            } catch (Exception ignored) {
            }
        }
        return map;
    }

    private static void writeHtml(OutputStream out, int code, String status, String html) throws IOException {
        byte[] bodyBytes = html.getBytes("UTF-8");
        String headers = "HTTP/1.1 " + code + " " + status + "\r\n"
                + "Content-Type: text/html; charset=utf-8\r\n"
                + "Content-Length: " + bodyBytes.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n\r\n";
        out.write(headers.getBytes("UTF-8"));
        out.write(bodyBytes);
        out.flush();
    }

    private static String buildFormPage() {
        return "<!DOCTYPE html><html lang=\"vi\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>FilmKit 4.4 - Đăng nhập TV</title>"
                + "<style>body{font-family:sans-serif;background:#0F1015;color:#fff;margin:0;padding:18px;}"
                + ".card{max-width:440px;margin:0 auto;background:#1A1C24;border-radius:12px;padding:18px;border:1px solid #2A2E3D;}"
                + "h2{margin:0 0 8px;color:#E50914;}p{color:#CCC;font-size:14px;line-height:1.5;}"
                + "label{display:block;margin-top:13px;font-weight:bold;font-size:13px;}"
                + "input,select{width:100%;box-sizing:border-box;margin-top:6px;padding:11px;border-radius:8px;border:1px solid #3A3F52;background:#0F1015;color:#fff;font-size:15px;}"
                + ".btn{display:block;width:100%;box-sizing:border-box;text-align:center;margin-top:18px;padding:12px;border-radius:8px;border:0;font-weight:bold;font-size:15px;cursor:pointer;background:#E50914;color:#fff;}"
                + ".hint{font-size:12px;color:#9E9E9E;margin-top:6px;}</style></head><body>"
                + "<div class=\"card\"><h2>FilmKit 4.4 • Đăng nhập TV</h2>"
                + "<p>Gõ <b>Tài khoản + Mật khẩu</b> ngay tại đây để TV tự đăng nhập và đồng bộ lịch sử phim đang xem trên mọi thiết bị.</p>"
                + "<form method=\"POST\" action=\"/pair\">"
                + "<label>1. Mã PIN 6 số đang hiển thị trên TV</label>"
                + "<input name=\"pin\" type=\"tel\" inputmode=\"numeric\" maxlength=\"6\" placeholder=\"VD: 482913\" required>"
                + "<label>2. Chế độ</label>"
                + "<select name=\"mode\">"
                + "<option value=\"login\">Đăng nhập tài khoản đã có</option>"
                + "<option value=\"register\">Đăng ký tài khoản mới</option>"
                + "</select>"
                + "<label>3. Tên tài khoản (hoặc Email)</label>"
                + "<input name=\"account\" type=\"text\" autocomplete=\"username\" placeholder=\"VD: nam123 hoặc email@gmail.com\" required>"
                + "<label>4. Mật khẩu (tối thiểu 6 ký tự)</label>"
                + "<input name=\"password\" type=\"password\" autocomplete=\"current-password\" placeholder=\"Nhập mật khẩu...\" required>"
                + "<label>Tên hồ sơ xem (tùy chọn)</label>"
                + "<input name=\"profile\" type=\"text\" value=\"default\" placeholder=\"default\">"
                + "<div class=\"hint\">Mặc định để <b>default</b> để đồng bộ chung giữa TV và điện thoại.</div>"
                + "<button class=\"btn\" type=\"submit\">Gửi tới TV &amp; Đồng bộ ngay</button>"
                + "</form></div></body></html>";
    }

    private static String buildStatusPage(String message, boolean success) {
        String color = success ? "#00C853" : "#E50914";
        return "<!DOCTYPE html><html lang=\"vi\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>FilmKit 4.4</title>"
                + "<style>body{font-family:sans-serif;background:#0F1015;color:#fff;margin:0;padding:24px;}"
                + ".card{max-width:440px;margin:0 auto;background:#1A1C24;border-radius:12px;padding:20px;border:1px solid #2A2E3D;text-align:center;}"
                + "h2{color:" + color + ";}p{color:#DDD;line-height:1.5;}a{color:#2979FF;}</style></head><body>"
                + "<div class=\"card\"><h2>" + (success ? "Thành công" : "Chưa hoàn tất") + "</h2>"
                + "<p>" + message + "</p>"
                + (success ? "" : "<p><a href=\"/\">← Quay lại nhập lại</a></p>")
                + "</div></body></html>";
    }
}
