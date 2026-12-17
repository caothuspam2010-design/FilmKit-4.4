# FilmKit v2.2.0 - Ứng dụng xem phim Online cho Android 4.4 KitKat & Android TV Box

Ứng dụng xem phim trực tuyến được thiết kế và tối ưu hóa chuyên sâu dành riêng cho hệ điều hành **Android 4.4 KitKat (API level 19)** trở lên và các dòng Android TV Box thế hệ cũ, hỗ trợ **tìm kiếm gộp song song 8 nguồn HLS**, **trình phát tối ưu RAM KitKat + điều khiển remote TV**, **đăng nhập & đồng bộ đa thiết bị qua Firebase (Strict TLS)**, và **tự động kiểm tra, xác thực SHA-256 và cài đặt bản cập nhật từ GitHub**.

---

## 📱 File APK mới nhất (v2.2.0)
* **GitHub Releases**: [https://github.com/caothuspam2010-design/FilmKit-4.4/releases/latest](https://github.com/caothuspam2010-design/FilmKit-4.4/releases/latest)
* **Link cập nhật tự động (gắn sẵn trong app)**: `https://raw.githubusercontent.com/caothuspam2010-design/FilmKit-4.4/main/version.json`
* **Tên file**: `FilmKit-v2.2.0-Android4.4.apk` (và bản sao `FilmKit-Android4.4.apk` tại thư mục gốc sau khi build)
* **Phiên bản**: Version Code: `33` - Version Name: `2.2.0`
* **SHA-256**: `c73e6dd81016e99fe80b849a09277c63d1e966169153c6fd2751c09bf9b58a92`

---

## 🚀 Các nâng cấp toàn diện trong phiên bản v2.2.0

* **Phương án A — Trải nghiệm Xem phim & Tìm kiếm gộp đa nguồn**:
  * **Tìm kiếm gộp song song 8 nguồn (`UnifiedSearchCoordinator`)**: Gõ tên phim 1 lần tìm đồng thời trên `PhimAPI`, `HHTM.shop`, `HH3DHay.shop`, `YanHH3D.you`, `Tu Tiên TV`, `Trạm HH3D`, `PhimMoi`, `TVHay`, tự gắn nhãn nguồn, loại trùng và ưu tiên phim khớp tên không dấu lên đầu; hỗ trợ nút chuyển nhanh giữa **🌐 8 nguồn** và **🎯 Server này**, **Lịch sử tìm kiếm gần đây** (SQLite) và **Tải thêm trang**.
  * **Nâng cấp Trình phát (`PlayerActivity`)**: Bộ đệm RAM thích ứng riêng cho Android 4.4 / máy RAM thấp (`DefaultLoadControl`), nút **Tốc độ phát (`0.75x – 2.0x`)**, **Bỏ qua Intro (`+85s`)**, chọn **Kênh âm thanh / Phụ đề HLS** (`DefaultTrackSelector`), **Khóa cảm ứng màn hình**, và **Đếm ngược 5 giây chuyển tập** hỗ trợ nút *Phát ngay* / *Hủy*.
* **Phương án B — Gia cố Bảo mật Strict TLS, Xác thực SHA-256 & Kiểm tra Nguồn**:
  * **Strict TLS trên Android 4.4 (`StrictTrustManager` + `res/raw/trusted_roots.pem`)**: Tích hợp 36 chứng chỉ gốc chính thức (Google Trust Services, DigiCert, Sectigo, ISRG/Let's Encrypt, GlobalSign, USERTrust, Amazon) kết hợp xác thực tên miền chuẩn cho toàn bộ lưu lượng **Firebase Auth, Cloud Firestore và GitHub Auto-Updater** (`ApiClient.getStrictOkHttpClient()`).
  * **Xác thực SHA-256 trong `AppUpdater`** trước khi cài đặt APK, tắt `android:allowBackup="false"` bảo vệ `refreshToken`, và thêm công cụ **🩺 Kiểm tra nguồn** đo ping & trạng thái trực tiếp cả 8 nguồn + Firebase ngay trong app (`SourceHealthChecker`).
* **Phương án C — Quản lý Tài khoản Firebase đầy đủ & Tập đã xem (`✓`)**:
  * Nâng cấp CSDL `DatabaseHelper` lên v2 bằng migration **không xóa dữ liệu cũ** (`watched_episodes`, `search_history`), tự động đánh dấu `✓` tập đã xem trên `MovieDetailActivity` và đồng bộ lên đám mây qua `SyncSnapshot.watchedEpisodes`, kèm nút **🔢 Nhảy nhanh tập phim**.
  * Bổ sung **Liệt kê / Chuyển / Xóa hồ sơ đám mây**, **Đổi mật khẩu**, **Quên mật khẩu (Email)** và **Xóa vĩnh viễn tài khoản đám mây**.
* **Phương án D & E — Giao diện Android TV Box & Tự động hóa CI**:
  * Tự động chuyển sang **Thanh điều hướng bên trái (`TV Navigation Rail`)** + **Lưới 4–6 cột thích ứng** trên TV/màn hình ngang, hiệu ứng phóng to nhẹ khi focus D-Pad, hỗ trợ phím remote TV (`0–9` nhập số tập nhảy nhanh, `CH+/CH-` chuyển tập, `MENU/INFO` mở menu nhanh).
  * Gia cố `app/proguard-rules.pro`, bật R8 cho bản `release`, và thêm sẵn mẫu cấu hình **GitHub Actions CI** (`ci/android-ci.yml`).

---

## 🚀 Các nâng cấp mới trong phiên bản v2.1.0

* **Đăng nhập & Đăng ký siêu đơn giản bằng Tài khoản + Mật khẩu ngay trong app (`FirebaseSyncClient`)**:
  * Chỉ cần nhập **Tên tài khoản** (VD: `nam123`) hoặc **Email** + **Mật khẩu** (tối thiểu 6 ký tự) ngay trong hộp thoại Tài khoản — bỏ hoàn toàn thao tác tạo GitHub Token phức tạp.
  * Sử dụng thuần **Firebase Auth + Cloud Firestore REST API** qua `OkHttp + Conscrypt TLS 1.3/1.2 + FallbackDns` (không cần Google Play Services — hoạt động mượt trên cả Android 4.4.2 TV Box cũ lẫn điện thoại Android đời mới), tự động làm mới `idToken` ngầm qua `refreshToken`, và bảo vệ từng tài khoản bằng `firestore.rules` riêng biệt.
  * Giữ tiện ích **📱 Nhập bằng điện thoại cho dễ (Wi-Fi mã PIN 6 số)** cho Android TV Box khi không muốn bấm remote TV, cùng bộ gộp lịch sử thông minh (`SyncMergeEngine`) và hỗ trợ nhiều hồ sơ xem.

---

## 🚀 Các nâng cấp mới trong phiên bản v2.0.0

* **Chế độ Đăng nhập & Đồng bộ lịch sử xem trên nhiều thiết bị (`com.filmkit.android44.sync`)**:
  * Sao lưu riêng tư toàn bộ **Lịch sử phim đang xem** (tập đang xem, vị trí giây, thời lượng) và **Phim yêu thích** lên **GitHub Private Gist** qua HTTPS thuần (`OkHttp + Conscrypt TLS 1.3/1.2`, không cần Google Play Services — chạy mượt trên cả Android 4.4.2 TV Box lẫn điện thoại mới).
  * **3 cách đăng nhập tiện lợi**:
    1. **Ghép nối TV bằng điện thoại qua Wi-Fi (`TvLoginPairingServer`)**: TV hiện địa chỉ nội bộ + mã PIN 6 số, mở trình duyệt điện thoại dán Token quyền `gist` là TV tự đăng nhập ngay (không phải gõ bằng remote TV).
    2. **Nhập Token trực tiếp trên điện thoại**: 1 chạm mở trang tạo Token GitHub đã tick sẵn quyền `gist`.
    3. **GitHub Device Flow (mã 8 ký tự)**: Đăng nhập từ xa qua `github.com/login/device`.
  * **Bộ gộp lịch sử thông minh (`SyncMergeEngine`)**: Giữ bản xem mới hơn giữa các thiết bị, ghi nhận xóa có mốc thời gian (tombstone) để không phục hồi nhầm phim đã xóa, tự lọc link có chữ ký ngắn hạn khi tải lên đám mây, hỗ trợ nhiều **Hồ sơ xem (Profile)** và giữ nguyên dữ liệu cục bộ khi đăng xuất.
  * **Tự động đồng bộ nền (`CloudSyncManager`)**: Đồng bộ khi mở app, khi tạm dừng/thoát trình phát, khi đổi tập, khi thêm/xóa yêu thích hoặc xóa lịch sử; cải tiến `MovieDetailActivity` tự dò khớp đúng tập & server khi mở tiếp trên thiết bị khác.
* **Kiểm tra & gia cố toàn bộ 8/8 nguồn phát HLS**:
  * Xác thực trực tiếp cả 8 nguồn đang bật (`PhimAPI/KKPhim`, `HHTM.shop`, `HH3DHay.shop`, `YanHH3D.you`, `Tu Tiên TV`, `Trạm HH3D`, `PhimMoi`, `TVHay`).
  * Bổ sung `hlshd01.site` (Trạm HH3D), `s6.kkphimplayer6.com` (TVHay), `api.github.com` và `gist.githubusercontent.com` vào `FallbackDns`, đồng thời thêm `Referer: https://play.tramhh3d.biz/` cho `hlshd01.site` trong `SourceUtils`.

---

## 🚀 Các nâng cấp mới trong phiên bản v1.9.2

* **Sửa triệt để lỗi nguồn YanHH3D (`YanHH3D.you` & mục lưu cũ `YanHH3D.ee`) không phát được**:
  * `SourceUtils.isDirectPlayableStream()`: Nhận diện chuẩn hai định dạng playlist `#EXTM3U` trực tiếp trên `streamrpt2.site` là `/stream/m3u8/*.m3u8` (từ luồng `1080-` `/o1/`) và `/file/.../master.m3u8` (từ luồng `1080+` `/embed/`) để chuyển thẳng vào **ExoPlayer + `PngTsDataSource`** thay vì bị nhận nhầm là trang web và đẩy sang Android 4.4 `WebView`.
  * `HHTMClient`: Tách hàm giải mã chuẩn `extractDirectStreamFromStreamPageHtml()` (giải URL tương đối theo origin máy chủ luồng, giữ tham số `storage`, giải mã `play-fb` -> MP4 trực tiếp `fbcdn.net`), tối ưu thứ tự ưu tiên thân thiện Android 4.4 TV (`1080` → `1080-` → `1080+` → `HD 720p MP4` → `4K`), bỏ qua sớm `player.abyssplayer.com` / `abysscdn` / `dailymotion` và tăng timeout lên 10s/15s.
  * `FallbackDns`: Bổ sung đầy đủ cụm `scontent-sin2-{2,3,4,6,7,8,9,10}-xx.streamrpt2.site` và các máy chủ phân đoạn `tiktokcdn.com` (`sf16/sf19-ads-format-sign`, `p16/p19-ad-site-sign-sg`).
  * `MainActivity`, `MovieDetailActivity`, `PlayerActivity`: Tự làm mới link có chữ ký hết hạn (`fbcdn.net`, `tiktokcdn.com`) khi phát tiếp lịch sử, hiển thị thông báo rõ khi bộ giải mã phần cứng không hỗ trợ độ phân giải, và tự chuyển tiếp mượt các phim yêu thích/lịch sử `yanhh3d_` cũ sang `YanHH3D.you`.

---

## 🚀 Các nâng cấp mới trong phiên bản v1.9.1

* **Khắc phục triệt để lỗi `SSL23_GET_SERVER_HELLO:sslv3 alert handshake failure` trên Android 4.4.2**:
  * Đóng gói `org.conscrypt:conscrypt-android:2.5.3` (BoringSSL TLS 1.3 + TLS 1.2 AEAD GCM/ChaCha20) và đăng ký ở vị trí Provider ưu tiên #1 trong `FilmApplication.onCreate()` trước khi khởi tạo `ApiClient` và `SSLContext`.
  * Nâng cấp `TLSSocketFactory` và `ApiClient` hỗ trợ `TLSv1.3` + `TLSv1.2`, SNI trực tiếp qua `Conscrypt.setHostname()` và `Protocol.HTTP_1_1`, giúp Android 4.4.2 kết nối ổn định tới GitHub (`raw.githubusercontent.com`, `github.com`, `release-assets.githubusercontent.com`) và toàn bộ CDN phát video hiện đại.

---

## 🔄 Cơ chế tự động cập nhật từ GitHub
* Mỗi khi mở ứng dụng, FilmKit tự động kiểm tra `version.json` trên GitHub bằng `OkHttpClient` hỗ trợ **TLS 1.2 + FallbackDns** (chạy ổn định ngay cả trên Android 4.4 KitKat).
* Khi phát hiện `versionCode` mới hơn phiên bản đang cài, ứng dụng **tự động tải file APK** (hiển thị tiến trình %, dung lượng MB, nội dung cập nhật, hỗ trợ hủy tải), kiểm tra tính toàn vẹn APK/package name và **tự động mở trình cài đặt** (hỗ trợ cả Android 4.4–6.0, `FileProvider` trên Android 7.0+ và tự động xin quyền `REQUEST_INSTALL_PACKAGES` trên Android 8.0+).
* Nút **Cập nhật** trên thanh tiêu đề hoặc **🔄 Kiểm tra & Cập nhật** trong tab **Tủ phim** cho phép kiểm tra thủ công hoặc đổi link `version.json` bất kỳ lúc nào.

### Cách phát hành bản cập nhật mới sau này
1. Tăng `versionCode` và `versionName` trong `app/build.gradle`, sau đó build APK bằng `.\build_apk.ps1`.
2. Tạo GitHub Release mới (ví dụ `v1.9.1`) và đính kèm file `FilmKit-v1.9.1-Android4.4.apk`.
3. Cập nhật `version.json` và `update/version.json` với `versionCode`, `versionName`, `apkUrl`, `changelog` mới rồi push lên nhánh `main` — các TV/điện thoại đang cài app sẽ tự động tải và cài bản mới khi mở app.

---

## 🚀 Các nâng cấp mới trong phiên bản v1.9.0

* **Tích hợp hệ thống tự động cập nhật từ GitHub (`AppUpdater`, `AppUpdatePrefs`, `FileProvider`)**:
  * Gắn sẵn link mặc định `https://raw.githubusercontent.com/caothuspam2010-design/FilmKit-4.4/main/version.json`, tự động kiểm tra khi khởi động, tự động tải APK có kiểm tra chữ ký ZIP & tên gói `com.filmkit.android44`, tái sử dụng cache APK đã tải và tự động mở trình cài đặt.
  * Khai báo quyền `REQUEST_INSTALL_PACKAGES` và `FileProvider` (`res/xml/file_paths.xml`), đồng thời cấp quyền đọc cho `PackageInstaller` trên Android 4.4–6.0.
* **Kiểm tra trực tiếp & gia cố 8 nguồn phát HLS ổn định**:
  * Xác thực trực tiếp đến tận phân đoạn video (`.ts` / PNG-TS) trên cả 8 nguồn đang bật: `PhimAPI / KKPhim`, `HHTM.shop`, `HH3DHay.shop`, `YanHH3D.you`, `Tu Tiên TV`, `Trạm HH3D`, `PhimMoi (vsmov.com)`, `TVHay (tvhay.buzz / tvhayd.pro)`.
  * Sửa lỗi `TVHayClient` không lấy được ảnh `og:image` do gọi `Matcher.find()` hai lần, sửa lỗi chuỗi fallback ứng viên bị cắt sớm khi gặp `holi.starzd.pro` 403, và bổ sung giải mã HTML entity cho luồng HLS trực tiếp `ondemandHls` trên `ok.ru`.
  * Hạ độ ưu tiên trang JWPlayer `play-fb` trong `HHTMClient.getQualityRank()` để vào thẳng luồng `.m3u8` trên `HHTM.shop` / `HH3DHay.shop`.
  * Bổ sung DNS dự phòng cho `v11..v16.streamvsmov.com` và các máy chủ GitHub (`github.com`, `raw.githubusercontent.com`, `objects.githubusercontent.com`, `release-assets.githubusercontent.com`).
* **Khắc phục lỗi mã nguồn toàn diện**:
  * `OkHttpMediaDataSource`: đóng `initialResponse` khi retry `401`/`403` tránh rò rỉ socket, kiểm tra `Referer`/`Origin` trên toàn bộ header, và trả đúng mã `ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE` cho HTTP `416`.
  * `MainActivity`: xóa cache `PlaybackDataHolder` khi phát tiếp lịch sử tránh lẫn danh sách tập của phim cũ, tự mở trang chi tiết khi URL lịch sử rỗng hoặc hết hạn token, bỏ gọi trùng `setupContinueWatching()`, và thêm `homeLoadGeneration` chống dữ liệu server cũ ghi đè khi đổi server nhanh.
  * Loại bỏ đường dẫn JDK cố định theo máy cũ khỏi `gradle.properties` và cập nhật `build_apk.ps1` tự động dò JDK 17 + Android SDK.

---

## 🚀 Các nâng cấp từ phiên bản v1.8.8

* **Kiểm tra trực tiếp toàn bộ nguồn đến phân đoạn video HLS & loại bỏ 5 nguồn không phát được**:
  * **8 nguồn phát trực tiếp ổn định được giữ lại**: `PhimAPI / KKPhim`, `HHTM.shop`, `HH3DHay.shop`, `YanHH3D.you`, `Tu Tiên TV (tutien.com.vn)`, `Trạm HH3D (tramhh3d.biz)`, `PhimMoi (vsmov.com)`, `TVHay (tvhay.buzz / tvhayd.pro)`.
  * **5 nguồn đã loại bỏ khỏi mục chọn Server**:
    * `Nguồn C (phim.nguonc.com)`: Không còn `m3u8`, chỉ trả `embed*.streamc.xyz` bị chặn `HTTP 403`.
    * `PhimChill (phimchill.org)`: Chỉ còn link giả placeholder `cdn.imgpile.com/f/dyfcDes.mp4`.
    * `YanHH3D.ee`, `HHKungFu (hhkungfu.ee)`, `Hoạt Hình 3D (hoathinh3d.ee)`: Chỉ trả iframe `streamfree.vip` dùng script làm rối + ES6 không chạy trên Android 4.4 KitKat.
  * Thay thế nguồn gợi ý 3D trong `load3DAnimationHomeData()` từ `YanHH3D.ee` sang `Tu Tiên TV` (M3U8 trực tiếp) và bổ sung IP tĩnh dự phòng `v10.streamvsmov.com` trong `FallbackDns`.

---

## 🚀 Các nâng cấp từ phiên bản v1.8.7

* **Khắc phục triệt để lỗi ExoPlayer `ERROR_CODE_IO_UNSPECIFIED` (`2000`) & gia cố tầng phát luồng**:
  * `OkHttpMediaDataSource` kế thừa `BaseDataSource` và triển khai `HttpDataSource` (cùng `BaseFactory`), ánh xạ chuẩn lỗi mạng/HTTP qua `HttpDataSourceException` và `InvalidResponseCodeException`, tự thử lại kết nối bị ngắt tạm thời với `Connection: close` và thử lại khi CDN ngoại domain trả `403`/`401` do `Referer`/`Origin`.
  * `ApiClient.getStreamingOkHttpClient()` sử dụng `Protocol.HTTP_1_1` với `readTimeout` 45s; `TLSSocketFactory` hỗ trợ cả `TLSv1.3` + `TLSv1.2`; `PngTsDataSource` mở rộng vùng dò lên `65536` byte tìm `IEND` và chuỗi đồng bộ `0x47` (188 byte), tự bỏ qua dò cho `.m3u8`/`.mp4`/`.m4s`/`.key`; `PlayerActivity` bật `DefaultLoadErrorHandlingPolicy(5)` và tự đảo HLS ↔ Progressive 1 lần khi URL không có đuôi media tường minh.
* **Kiểm tra toàn diện & bổ sung các nguồn phim độc lập mới**:
  * Thêm **[HH3DHay.shop](https://hh3dhay.shop/)** (`hh3dhay_`) và **[YanHH3D.you](https://yanhh3d.you/)** (`yanhh3dyou_`) qua `HHTMClient` tham số hóa theo từng domain, hỗ trợ cả `var $checkLink*` lẫn thuộc tính `data-src` trên `#sv_LINK*` để giải mã `streamrpt2.site`.
  * Tách riêng **Hoạt Hình 3D (`hoathinh3d.ee`)** (`hoathinh3d_`) khỏi **HHKungFu (`hhkungfu.ee`)**, sửa parse thuộc tính không phụ thuộc thứ tự trong thẻ `<a>`, chuẩn hóa `tap-X`, tự dò nút `#list_sv` và phân biệt server Thuyết Minh (`sv=2` -> `tiktm`/`vip4ktm`/`pro_tm`), đồng thời lọc bỏ `not-found.jpg`.
  * Thêm **Tu Tiên TV (`tutien.com.vn`)** (`TuTienClient`, REST JSON API `api.tutien.com.vn` + phát trực tiếp playlist M3U8 đa âm thanh từ `x3.tutien.com.vn`).
  * Thêm **Trạm HH3D (`tramhh3d.biz`)** (`TramHH3DClient`, trích `<body data-nonce>` gọi `cine/player.php` và bóc `.m3u8` từ `play.tramhh3d.biz` -> `hlsurl.site` / `hlshd02.site` qua `PngTsDataSource`).
  * Cập nhật `FallbackDns` (IP tĩnh cho toàn bộ domain nguồn & CDN mới + DoH qua `1.1.1.1` / `8.8.8.8` / `1.0.0.1` dùng `TLSSocketFactory`).

---

## 🚀 Các nâng cấp từ phiên bản v1.8.6

* **Sửa lỗi nguồn HHTM & YanHH3D thiếu tập Thuyết Minh mới (VD: Mục Thần Ký Tập 111 Thuyết Minh)**:
  * `HHTMClient` & `FallbackDns`: Cập nhật tên miền sống **`https://hhtm.shop`** thay cho tên miền cũ `hhtm.club` đã ngừng phản hồi, bổ sung IP fallback cho `hhtm.shop` và cụm máy chủ CDN `streamrpt2.site` (`scontent-sin2-{7,9,10}-xx.streamrpt2.site`), tự động chuyển đổi URL cũ `hhtm.club` sang `hhtm.shop`, lọc bỏ mục trailer chưa có luồng (`TL`), sắp xếp tập tăng dần theo số tập, và hỗ trợ bóc tách thuộc tính `data-stream="...m3u8/stream"` trên `streamrpt2.site` (trả về playlist `#EXTM3U` phát trực tiếp qua `PngTsDataSource` + ExoPlayer trên Android 4.4).
  * `YanHH3DClient` & `SourceUtils`: Nhận diện phim có thuyết minh qua tiêu đề/metadata (`hasYanThuyetMinhIndicator()`), tạo server `🎙️ YanHH3D Gốc (Thuyết Minh 4K)` song song với `🐉 YanHH3D Gốc (Vietsub 4K)`, ưu tiên xếp đầu server Thuyết Minh **đủ số tập nhất** (`prioritizeCompleteThuyetMinhServer()` — tránh để bản dự phòng `PhimAPI Thuyết Minh` bị dừng ở tập 91 che khuất Tập 92..111), sửa `resolveStreamUrl()` chuẩn hóa `chapter_st`, hỗ trợ giải mã `hhtm.shop` cả Thuyết Minh (`/tap-N`) lẫn Vietsub (`/sever2/.../tap-N`), và fallback `tiktm` cho AJAX YanHH3D.
  * `SourceUtils.isDirectPlayableStream()`, `HHKungFuClient`, `MovieDetailActivity`, `PlayerActivity`, `ApiClient`, `MainActivity`: Phân biệt đúng trang HTML wrapper `.m3u8` của `streamrpt2.site` với link playlist `.m3u8/stream`, đồng bộ nhận diện URL `HHTM` qua `SourceUtils.isHhtmUrl()`, bật `PngTsDataSource` cho `streamrpt2`, và cập nhật danh sách dự phòng 3D.
* **Chuẩn hóa tra cứu & bóc tách đa nguồn (`SourceUtils`, `FallbackDns`, `ApiClient`)**:
  * Trích xuất chuẩn số tập bằng cách ưu tiên cụm `Tập X` / loại nhãn `[4K]` `(1080p)`, không tự phát nhầm về Tập 1 khi nguồn dự phòng thiếu tập, phân biệt trang HTML trung gian `streamrpt1`/`streamrpt2` với luồng trực tiếp, bóc tách `streamvsmov` (`enableSignedUrl: false`), và tra cứu chéo `PhimAPI -> PhimMoi`.
  * Cập nhật `FallbackDns` hỗ trợ phân giải DNS dự phòng cho các tên miền nguồn (`yanhh3d.ee`, `phimapi.com`, `phim.nguonc.com`, `phimchill.org`, `hhtm.shop`, `hhtm.club`, `vsmov.com`, `tvhay.buzz`, `tvhayd.pro`, `hhkungfu.ee`, `hoathinh3d.ee` và cụm `streamrpt2.site`).
  * Bổ sung `getTheaterMovies()` và `getCategoryMovies()` cho `ApiClient`.
* **Khắc phục lỗi chuyên sâu từng nguồn phim**:
  * `PhimChillClient`: Sửa query tìm kiếm từ `/?s=` sang `/?search=`, thêm `getCategoryMovies()`, lọc card lưới chính `TPost B` và ảnh `rating_on.gif`, chặn link placeholder `cdn.imgpile.com/f/dyfcDes.mp4`, loại bỏ tab server rỗng khi không có tập, và bổ sung nguồn dự phòng `PhimMoi` bên cạnh `KKPhim`.
  * `HHKungFuClient` & `YanHH3DClient`: Sửa đường dẫn danh mục sang `/category/<slug>` và `/moi-cap-nhat`, chuẩn hóa URL poster tương đối theo `BASE_URL`, tắt tra cứu chéo lặp lại trong `HHTMClient.getMovieDetail(..., false, ...)` để giảm độ trễ mở phim 3D, và ưu tiên phát trực tiếp M3U8 trước `streamfree.vip`.
  * `TVHayClient`: Hỗ trợ song song cả `tvhay.buzz` lẫn giao diện dự phòng `tvhayd.pro` (bao gồm chuyển hướng tự động khi `tvhay.buzz` trả 200 OK nhưng 0 phim, duyệt qua mọi `link-item` hợp lệ sau link quảng cáo `/tvc?id=`, cắt `.html` khỏi slug, tìm kiếm `/search/?s=`, thể loại `/the-loai/phim-...`).
  * `HHTMClient`, `PhimMoiClient`, `NguonCClient`: Bổ sung `fetchAndDecodePlainM3U8` hỗ trợ `checkUrl` dạng `/tap-X` từ HHKungFu/YanHH3D; `PhimMoiClient.resolveStreamUrl()` trả `onError` thay vì rò rỉ link embed HTML vào `onSuccess`; tối ưu timeout nhanh cho `HHTMClient` và bổ sung `getCategoryMovies()` cho `NguonCClient`.
* **Gia cố Adapter, Model, Database, DataSource & Activity**:
  * Kiểm tra `RecyclerView.NO_POSITION` trên `ContinueWatchingAdapter` và `HistoryAdapter`, chống lặp emoji ở `ServerTabAdapter.formatServerTitle()`, và kiểm tra `null` ở `ErrorLogAdapter`.
  * Hỗ trợ tiền tố `//` trong `MovieItem.resolveImageUrl()` dùng chung với `MovieDetail.toMovieItem()`; đồng bộ `synchronized`, đóng `Cursor` trong `try ... finally` ở `DatabaseHelper.isFavorite()` và hủy `Call activeCall` trong `OkHttpMediaDataSource.close()`.
  * Gắn trực tiếp chip thể loại `SERVER_NGUONC`, `SERVER_PHIMCHILL` và PhimAPI/KKPhim trong `MainActivity`; nạp đủ hàng `animeTMAdapter` / `animeLTAdapter` ở 2 server Thuyết Minh / Lồng Tiếng, dùng `androidx.appcompat.app.AlertDialog`, `BuildConfig.VERSION_NAME`, và kiểm tra `RecyclerView.NO_POSITION` khi xóa lịch sử.
  * Sửa triệt để `PlayerActivity`: phân luồng trang web player (`kkphimplayer`, `streamvsmov/video/...`, `streamrpt1` HTML) qua `WebView` thay vì ExoPlayer, bổ sung `seekRelative()` tránh `C.TIME_UNSET` khi tua trên HLS, cấu hình `WAKE_MODE_NETWORK` & `AudioAttributes`, ghi lịch sử bất đồng bộ trên nền mỗi 10 giây chống khựng hình KitKat, giữ đúng số tập khi đổi server âm thanh, gỡ WebView khỏi parent trước `destroy()`, truyền dự phòng `EXTRA_SERVER_LIST` từ `MovieDetailActivity`, dùng `new JsonParser().parse()` tương thích Gson cũ ở `AppErrorLogger` và bỏ đọc trùng log trong `ErrorLogActivity`.

---

## 🚀 Các nâng cấp từ phiên bản v1.8.5

* **Gia cố tầng Client kết nối & phân giải nguồn phim (`ApiClient`, `HHKungFuClient`, `PhimChillClient`, `TVHayClient`, `HHTMClient`, `YanHH3DClient`, `NguonCClient`)**:
  * `ApiClient`: Đóng `Response` an toàn trong `finally` cho toàn bộ các callback, lưu mã trạng thái HTTP trước khi đóng stream, kiểm tra `response.body() != null`, và đưa mọi callback lỗi/thành công qua `mainHandler`.
  * `HHKungFuClient`: Tách cờ `allowFallback` cho tìm kiếm; đối chiếu `findBestTitleMatch()` khi ghép server HHTM/PhimAPI; bỏ qua yêu cầu AJAX khi `post_id=0` và quét trực tiếp trang xem; chuẩn hóa URL; đóng `Response` trong `finally`.
  * `PhimChillClient`: Tự động chuyển đổi tên miền dự phòng `phimmoichill.org` cho danh sách, chi tiết và giải mã stream; ưu tiên trích xuất `data-src`/`data-original` chống dính ảnh placeholder; đóng `Response` an toàn.
  * `TVHayClient`: Tự động chuyển đổi tên miền dự phòng `tvhayd.pro` cho chi tiết phim, danh sách tập và giải mã luồng phát; xử lý `resolveEmbedPlayer()` bóc tách luồng trực tiếp trước khi fallback; đối chiếu tên phim trước khi ghép PhimAPI; đóng `Response` an toàn.
  * `HHTMClient`: Tách cờ `allowFallback` để `searchMovies()` trả danh sách rỗng thay vì đổ danh sách phim tuyển chọn khi không tìm thấy kết quả; chuẩn hóa tiền tố tên tập; kiểm tra `Content-Type` và chữ ký `#EXTM3U` trong `fetchAndDecodePlainM3U8()` để phân biệt playlist stream thật với trang HTML bọc `data-obf`; đối chiếu chính xác tên phim trước khi ghép server PhimAPI; đóng `Response` trong `finally`.
  * `YanHH3DClient`: Tắt `allowFallback` cho tìm kiếm; chỉ ghép chéo server HHTM/PhimAPI khi tên phim thực sự khớp chuẩn; sửa lỗi `finalizeQualities()` không gán `resolved = true` cho URL rỗng và tự động giải mã luồng đầu tiên; đóng `Response` trong `finally`.
  * `NguonCClient`: Không gán nhầm URL trang web embed vào `linkM3u8` giúp ExoPlayer không bị lỗi nguồn phát (Source Error); đối chiếu tiêu đề phim trước khi liên kết luồng dự phòng từ KKPhim/PhimAPI; kiểm tra an toàn cấu trúc JSON và đóng `Response` an toàn.
* **Tối ưu tầng mạng & luồng phát video (`OkHttpMediaDataSource`, `PngTsDataSource`, `PhimMoiClient`)**:
  * `OkHttpMediaDataSource`: Đóng `Response` an toàn trong mọi nhánh lỗi chống rò rỉ socket, bật `isNetwork = true` cho `DefaultBandwidthMeter` đo băng thông HLS chính xác, bổ sung cơ chế `skipInternal()` khi server bỏ qua header `Range` (trả về 200 OK thay vì 206 Partial Content).
  * `PngTsDataSource`: Trả đúng `C.RESULT_END_OF_INPUT` (-1) khi upstream kết thúc sớm để triệt tiêu vòng lặp vô hạn gây treo ExoPlayer, cờ `upstreamEof`, cố định bộ đệm dò header ở 4096 bytes giảm áp lực GC/RAM trên KitKat 4.4, chỉ dò header khi bắt đầu từ offset 0, và xác thực sync byte `0x47` chu kỳ 188 bytes chuẩn xác.
  * `PhimMoiClient`: Đặt đúng prefix slug trong `getMovieDetail()` chống ghi đè lịch sử/yêu thích, đóng `Response` trong `finally`, kiểm tra an toàn `response.body()`, chuẩn hóa URL stream và đồng bộ callback về `mainHandler`.
* **Hệ thống ghi Nhật ký lỗi ứng dụng (`AppErrorLogger`)**:
  * Tự động lưu bền vững các lỗi **Crash ứng dụng (`CRASH`)**, **Lỗi nguồn phim / API (`SOURCE`)** và **Lỗi trình phát ExoPlayer / WebView (`PLAYBACK`)** vào bộ nhớ trong (`filmkit_error_logs.json`) theo cơ chế vùng đệm vòng tối đa 80 bản ghi gần nhất và chống trùng lặp trong 3 giây.
  * Tích hợp vào `FilmApplication` (bắt ngoại lệ toàn cục & lỗi khởi tạo TLS 1.2), `MovieDetailActivity`, `PlayerActivity` và `MainActivity`.
* **Màn hình Xem Nhật Ký Lỗi (`ErrorLogActivity`)**:
  * Cho phép lọc lỗi theo nhóm (`Tất cả`, `Crash`, `Nguồn phim`, `Trình phát`), nhấn vào từng dòng để xem chi tiết thời gian, tóm tắt và stack trace đầy đủ.
  * Hỗ trợ **Sao chép toàn bộ**, **Chia sẻ qua Intent**, và **Xóa nhật ký**, tương thích điều khiển bằng remote D-Pad trên Android TV 4.4 KitKat.
  * Truy cập nhanh từ nút **`📋 Nhật ký lỗi`** trong tab **Thư viện** (`MainActivity`) hoặc nút **`📋 Xem lỗi`** ngay trên màn hình báo lỗi của **Trình phát** (`PlayerActivity`).

---

## 🚀 Các nâng cấp từ phiên bản v1.8.4

* **Vượt qua 100% kiểm tra Android Lint (`lintDebug` - 0 lỗi)**: Xử lý lỗi `InvalidSetHasFixedSize` ở `rvEpisodes` (giúp danh sách tập tự động co giãn chiều cao chuẩn xác khi đổi phân đoạn 50 tập -> 4 tập cuối).
* **Khắc phục rò rỉ bộ nhớ SQLite Cursor**: Đóng `Cursor` trong khối `try/finally` tại `DatabaseHelper` (`getAllFavorites`, `getHistoryBySlug`, `getAllHistory`).
* **Sửa lỗi Trình phát (`PlayerActivity`)**:
  * Đồng bộ phân giải stream **YanHH3D** (`postId` dạng `postId:index`) và **HHTM Thuyết Minh 4K** (`hhtm.club`) khi tự chuyển tập tiếp theo hoặc chọn tập trong trình phát.
  * Sửa lỗi đổi server âm thanh (`switchServerAudio`) chưa gọi phân giải M3U8 cho các nguồn dynamic (`YanHH3D`, `HHTM`, `HHKungFu`, `PhimChill`, `TVHay`, `PhimMoi`).
  * Gia cố `isActivitySafe()` cho toàn bộ callback bất đồng bộ trong `MovieDetailActivity` và `PlayerActivity`, cộng kiểm tra `RecyclerView.NO_POSITION` ở các Adapter.
* **Tối ưu điều khiển Remote Android TV 4.4 KitKat**: Bổ sung `android:focusable="true"` và selector `bg_nav_focus` / `state_focused` trên `bg_chip` cho thanh công cụ trên, nút xóa tìm kiếm, thanh tab dưới và chip bộ lọc.

---

## 🚀 Các nâng cấp từ phiên bản v1.8.3

### 1. 🔍 Khắc phục lỗi crash / báo dừng khi mở phim Conan và các bộ phim siêu dài tập (1000+ tập):
* **Nguyên nhân cốt lõi**:
  1. Phim **Thám Tử Lừng Danh Conan** có tới **1.204 tập** (Vietsub) và **1.013 tập** (Lồng Tiếng).
  2. Khi danh sách 1.204 tập nạp vào `RecyclerView` nằm trong `NestedScrollView`, hệ thống buộc phải inflate và đo kích thước toàn bộ 1.204 thẻ tập cùng một lúc:
     - Chiều cao giao diện bị kéo dài tới hơn **12.000 dp (~20.000 pixels)**, vượt quá giới hạn Texture tối đa của GPU Android 4.4 KitKat (2048x2048 hoặc 4096x4096), dẫn đến crash OpenGL Renderer.
     - 1.204 đối tượng View cùng lúc gây tràn bộ nhớ Dalvik Heap (`OutOfMemoryError`).
  3. Khi bấm phát phim (`launchPlayer`), ứng dụng trước đây đã tuần tự hóa (serialize) toàn bộ danh sách 2.217 tập phim vào Intent Extras. Kích thước dữ liệu vượt quá giới hạn **1MB của Android Binder IPC**, làm hệ điều hành ném lỗi `TransactionTooLargeException` và lập tức dừng app.
* **Giải pháp đã xử lý**:
  - **Phân đoạn tập phim thông minh (Episode Chunking)**: Khi một phim có trên 50 tập, giao diện tự động chia thành các phân đoạn 50 tập (ví dụ: `Tập 1 - 50`, `Tập 51 - 100`, ..., `Tập 1001 - 1050`, `Tập 1201 - 1204`). Mỗi lần chỉ nạp tối đa 50 tập vào bộ nhớ, giảm 95% mức chiếm dụng RAM, loại bỏ hoàn toàn nguy cơ tràn texture OpenGL.
  - **Khởi tạo Singleton `PlaybackDataHolder`**: Toàn bộ dữ liệu tập phim được lưu trữ và truy xuất trực tiếp trong bộ nhớ RAM của cùng tiến trình app, không nhồi nhét vào Intent Extras. Kích thước Intent từ 1.5MB giảm xuống chỉ còn vài trăm bytes, triệt tiêu 100% lỗi `TransactionTooLargeException`.
  - **Kích hoạt `android:largeHeap="true"`** trong `AndroidManifest.xml`, cấp phát vùng nhớ tối đa cho máy KitKat cấu hình thấp.
  - **Tối ưu tự động chọn nguồn Lồng Tiếng**: Ưu tiên chọn nguồn Lồng Tiếng khi người dùng bấm phim từ mục Hoạt Hình Lồng Tiếng.
  - **Hộp thoại chọn tập phân đoạn trong Player**: Khi xem phim dài tập, hộp thoại chọn tập cho phép chọn nhanh phân đoạn tập thay vì cuộn qua hàng nghìn dòng trên Remote TV Box.

---

### 2. 🛡️ Thừa hưởng đầy đủ các bản vá từ v1.8.2 & v1.8.1:
* Khắc phục lỗi Vector XML `drawableStartCompat` và `android:src` gây `InflateException` trên KitKat.
* Bọc `try-catch` và kiểm tra null an toàn 100% cho toàn bộ Activity.
* Tối ưu viền sáng Focus (trắng/đỏ/cyan) và phím điều hướng Remote TV Box D-Pad cho toàn bộ thẻ phim và Banner nổi bật.
* Bộ nạp video `OkHttpMediaDataSource` tích hợp TLS 1.2 và Fallback DNS cho ExoPlayer.
* Bộ giải mã phần mềm dự phòng `Decoder Fallback` cho Android TV Box chip Amlogic, Rockchip, Allwinner.
* Đầy đủ 12 Servers phong phú với kho phim bom tấn, chiếu rạp và hoạt hình 3D đỉnh cao.

---

## 🛠 Hướng dẫn Build từ mã nguồn:

```powershell
powershell -ExecutionPolicy Bypass -File build_apk.ps1
```
File APK đầu ra nằm tại: `app\build\outputs\apk\debug\FilmKit-v2.0.0-Android4.4.apk` và được sao chép tự động ra thư mục gốc: `FilmKit-v2.0.0-Android4.4.apk` & `FilmKit-Android4.4.apk`.
