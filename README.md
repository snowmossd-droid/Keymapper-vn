# Keymapper VN — Chơi game bằng bàn phím/chuột trên Android

## Đây là gì?
Mã nguồn Android Studio đầy đủ cho một app "keymapper": gán phím trên bàn phím
rời (Bluetooth/USB) thành các nút chạm ảo (kể cả joystick ảo cho WASD) để chơi
game full nút trên điện thoại.

**Quan trọng — đọc trước khi dùng:** mình (Claude) không thể build/biên dịch
APK ngay trong đoạn chat này vì môi trường sandbox không truy cập được kho
Android SDK/Google Maven (`dl.google.com`, `maven.google.com`...). Vì vậy đây
là **mã nguồn để bạn tự build ra file APK** bằng Android Studio trên máy tính —
không phải file APK cài đặt sẵn. Đây cũng là bản nền tảng (base) tập trung
đúng cơ chế cốt lõi, chưa được build/test thực tế trên thiết bị, nên có thể
cần bạn chỉnh sửa nhỏ khi chạy thử.

## Cách build ra file APK

1. Cài **Android Studio** (bản mới nhất) trên máy tính.
2. Mở Android Studio → **Open** → chọn thư mục `KeymapperVN` (thư mục chứa
   file `settings.gradle`).
3. Chờ Android Studio tự động tải Gradle + các thư viện (cần Internet, lần
   đầu có thể mất vài phút). Nếu thiếu file `gradlew`, Android Studio sẽ tự
   tạo khi bạn bấm "Sync Project with Gradle Files".
4. Cắm điện thoại Android (bật **USB debugging**) hoặc dùng máy ảo.
5. Bấm **Run ▶** hoặc **Build → Build Bundle(s)/APK(s) → Build APK(s)** để
   xuất file `.apk` trong `app/build/outputs/apk/debug/`.
6. Copy file APK đó qua điện thoại và cài đặt (bật "Cài từ nguồn không xác
   định" nếu được hỏi).

## Cách dùng app sau khi cài

1. Mở app **Keymapper VN** → bấm **"1. Bật dịch vụ Accessibility"** → tìm
   "Keymapper VN" trong danh sách Settings → bật lên (Android sẽ cảnh báo về
   quyền, đây là quyền bắt buộc để app đọc phím và mô phỏng chạm — ứng dụng
   không gửi dữ liệu ra ngoài).
2. Quay lại app, bấm **"2. Chọn game và bắt đầu gán phím"** → chọn game.
3. App tự mở game và bật **chế độ chỉnh sửa**: một thanh công cụ nhỏ hiện ra
   ở góc màn hình với 3 nút: **"+ Nút"**, **"+ Joystick"**, **"Lưu & Thoát"**.
4. Bấm **"+ Nút"** để thêm một nút ảo (mặc định ở giữa màn hình) → **kéo** nút
   đến vị trí mong muốn → **bấm (tap)** vào nút đó → app sẽ hiện thông báo
   "Nhấn 1 phím bất kỳ..." → gõ phím trên bàn phím rời (ví dụ phím **J** để
   bắn) → phím đó được gán cho nút.
5. Bấm **"+ Joystick"** để thêm joystick ảo (mặc định gán sẵn W/A/S/D).
6. Xong xuôi, bấm **"Lưu & Thoát"** để lưu cấu hình. Lần sau mở lại game này,
   overlay sẽ tự hiện lại đúng cấu hình đã lưu và các phím sẽ hoạt động ngay.

## Build APK bằng GitHub (không cần cài Android Studio)

Bản này đã có sẵn file `.github/workflows/build-apk.yml` — GitHub sẽ tự build
APK giúp bạn trên máy chủ của họ (miễn phí với repo cá nhân). Các bước:

**1. Tạo repository trên GitHub**
- Vào https://github.com → **New repository** → đặt tên (VD: `KeymapperVN`)
  → chọn **Private** hoặc **Public** đều được → **Create repository**.

**2. Đưa code lên GitHub**

Cách dễ nhất, không cần cài Git:
- Trên trang repo vừa tạo, bấm **"uploading an existing file"** (hoặc
  Add file → Upload files).
- Giải nén file `KeymapperVN.zip` bạn tải từ đây ra máy tính trước.
- Kéo **toàn bộ nội dung bên trong thư mục `KeymapperVN`** (không kéo cả
  thư mục `KeymapperVN` bọc ngoài) thả vào khung upload của GitHub —
  gồm cả thư mục ẩn `.github` (nếu trình duyệt của bạn ẩn thư mục bắt đầu
  bằng dấu chấm khi kéo-thả, dùng cách Git bên dưới sẽ chắc chắn hơn).
- Cuộn xuống, bấm **Commit changes**.

Cách chắc chắn hơn (dùng Git, nếu máy bạn có cài):
```bash
cd KeymapperVN
git init
git add .
git commit -m "Keymapper VN"
git branch -M main
git remote add origin https://github.com/TEN-BAN/KeymapperVN.git
git push -u origin main
```

**3. Xem GitHub build**
- Vào tab **Actions** trên trang repo → sẽ thấy job **"Build APK"** đang
  chạy (mất khoảng 3-6 phút cho lần đầu).
- Nếu không tự chạy, bấm vào workflow **"Build APK"** ở cột trái → **Run
  workflow** → **Run workflow** (nút màu xanh) để chạy thủ công.

**4. Tải APK về**
- Sau khi job chạy xong (dấu ✅ xanh), bấm vào lượt chạy đó → cuộn xuống
  mục **Artifacts** → tải file **KeymapperVN-debug-apk** (file .zip chứa
  APK bên trong) → giải nén ra là có file `.apk` → copy qua điện thoại cài.

**Lưu ý:** đây là bản build **debug** (tự cài & test trên máy bạn được bình
thường), chưa ký bằng khoá phát hành chính thức nên không đăng lên Play
Store được — nhưng cài trực tiếp trên điện thoại (sideload) thì không vấn
đề gì. Workflow build bằng lệnh `gradle` có sẵn trên máy chủ GitHub (không
dùng file `gradlew` đi kèm trong repo, vì mình chưa có cách tự sinh đúng
file nhị phân `gradle-wrapper.jar` trong môi trường mình đang chạy) — nếu
sau này bạn mở project bằng Android Studio ở máy riêng, Android Studio sẽ
tự hỏi và tạo lại file đó giúp bạn khi Sync lần đầu.

## Ngắm bằng chuột (kiểu GG Mouse Pro)

Bản cập nhật này thêm tính năng "mouse look" — dùng chuột rời để xoay góc
nhìn/ngắm bắn như trên PC, không cần root. Cơ chế: dùng **Pointer Capture
API** của Android (`View.requestPointerCapture()`, có từ Android 8.0), cho
phép 1 view đang có focus nhận chuyển động chuột dưới dạng **delta tương
đối** (không phải toạ độ tuyệt đối) trong khi con trỏ bị ẩn — đây chính là kỹ
thuật mà GG Mouse Pro / Octopus / Panda Mouse dùng.

Cách bật trong app:
1. Vào chế độ chỉnh sửa của 1 game (như hướng dẫn ở trên).
2. Bấm **"🖱 Chuột"** trên thanh công cụ nổi.
3. Bấm dòng **"Ngắm bằng chuột: ĐANG TẮT"** để bật lên → xuất hiện 1 vòng
   tròn màu cam (điểm neo) — kéo nó đến vị trí bạn muốn "vuốt nhìn" (thường
   là nửa phải màn hình, giống FPS di động).
4. Chỉnh **độ nhạy** (0.3x–3.0x) và **đảo trục Y** nếu cần bằng các dòng
   tương ứng trong bảng.
5. Bấm **"Chuột trái → gán nút"** / **"Chuột phải → gán nút"** để chọn nút đã
   tạo sẵn (ví dụ nút "BẮN") làm hành động khi bấm chuột trái/phải.
6. Lưu & thoát — vào game, cắm chuột rời, di chuột để xoay góc nhìn.

**Vì sao vẫn cần đọc kỹ trước khi tin tưởng 100%:** đây là kỹ thuật hợp lệ
(không khai thác lỗ hổng, không đọc bộ nhớ game), nhưng để capture được con
trỏ, toàn màn hình overlay phải chuyển sang "touchable + focusable" — nghĩa
là lúc bật tính năng này, chạm tay trực tiếp vào màn hình sẽ không xuyên
xuống game nữa (chấp nhận được vì lối chơi này dùng chuột + bàn phím thay
ngón tay). Ngoài ra mình chưa build/test trực tiếp trên thiết bị thật nên độ
mượt của việc "xoay vô hạn" (nhấc-đặt lại điểm ảo khi vuốt quá xa điểm neo)
có thể cần bạn tinh chỉnh `lookRadiusDp` hoặc độ nhạy sau khi thử thực tế.

## Bản cập nhật mới: mẫu phím dựng sẵn + macro + tuỳ chỉnh điểm ngắm

Để trải nghiệm "chọn game → có ngay bộ phím" giống GG Mouse Pro, bản này thêm:

- **Mẫu phím dựng sẵn:** khi chọn 1 app chưa có cấu hình, app hỏi "Bắt đầu từ
  đâu?" → chọn **"Mẫu Free Fire"** hoặc **"Mẫu PUBG Mobile"** là có ngay đủ bộ
  nút (Bắn, Nhảy, Ngồi/Nằm, Nạp, Ngắm, Lựu đạn...), joystick WASD, và ngắm
  bằng chuột đã bật sẵn (chuột trái = Bắn, chuột phải = Ngắm) — vẫn kéo/sửa
  lại thoải mái sau đó. Xem mã mẫu ở `data/PresetTemplates.kt`.
- **Macro (+ Macro trên thanh công cụ):** gán 1 phím để tự chạy 1 chuỗi các
  nút đã có theo đúng thứ tự bạn chọn (ví dụ: Ngồi → đợi → Nạp đạn → đợi →
  Đứng dậy). Đây là macro thao tác người dùng tự định nghĩa từ các nút có
  sẵn — không đọc màn hình, không tự động ngắm.
- **Độ nhạy hiển thị kiểu "DPI"** cho quen mắt (chỉ là quy đổi hiển thị, con
  số thực chất vẫn là hệ số nhân trong `mouseSensitivity`).
- **Tuỳ chỉnh điểm ngắm (crosshair):** đổi hình tròn/vuông và màu ngay trong
  bảng "🖱".

Lưu ý nhỏ: bảng chọn nút cho macro có thể còn hiển thị lại sau khi bạn đã
nhấn phím kích hoạt xong (một lỗi giao diện nhỏ, không ảnh hưởng chức năng) —
bấm ra ngoài hoặc "Lưu & Thoát" là được.

## Logo nổi giống GG Mouse Pro (mới thêm)

Sau khi xem ảnh chụp màn hình GG Mouse Pro thật, mình đã thêm đúng cơ chế đó:

- **Lúc đang chơi** (không phải lúc sửa phím), một **logo tròn nhỏ chữ "G"**
  nổi trên góc màn hình — kéo được đến vị trí bất kỳ.
- **Bấm vào logo** → bung ra menu nhỏ: **"✎ Sửa keymap"** (quay lại chế độ
  chỉnh sửa mà không cần thoát game) và **"👁 Ẩn/hiện nút ảo"** (tạm ẩn hình
  các nút cho đỡ vướng mắt, phím vẫn hoạt động bình thường).
- Phần màn hình còn lại (ngoài logo/menu) vẫn "xuyên" xuống game bình
  thường — dùng kỹ thuật vùng chạm giới hạn
  (`setOnComputeInternalInsetsListener` kiểu "chat head"/Assistive Touch),
  không phải chặn toàn màn hình như overlay bình thường.

Việc đổi độ nhạy chuột / màu điểm ngắm / thêm nút mới vẫn thực hiện trong
**chế độ chỉnh sửa** (bấm "✎ Sửa keymap" từ logo trước) — giống cách GG
Mouse Pro cũng mở bảng cấu hình từ màn hình chỉnh sửa keymap, không sửa
được trực tiếp khi đang chơi.

**Lưu ý kỹ thuật (chưa test trên máy thật):** cơ chế "vùng chạm giới hạn"
này dùng đúng API Android hỗ trợ (không phải hack), nhưng độ chính xác của
vùng chạm quanh logo/menu là ước lượng — nếu bấm trượt/không ăn, bạn có thể
cần chỉnh lại kích thước vùng chạm trong `OverlayController.kt`
(`setTouchableRect`).

## Độ phân giải ảo riêng cho từng game (mới thêm — cần ROOT)

Bấm **"📐"** trên thanh công cụ lúc chỉnh sửa để mở bảng này:

- Bật **"Độ phân giải ảo"**, chỉnh chiều rộng/cao (px) và mật độ điểm ảnh
  (DPI) riêng cho game đó.
- **Vào lại game này** → app tự chạy `wm size WxH` + `wm density D`.
- **Thoát ra ngoài** (về màn hình chính hoặc mở app khác) → app tự chạy
  `wm size reset` + `wm density reset`, màn hình trả về pixel bình thường
  ngay — đúng như bạn mô tả.

**Vì sao bắt buộc phải root:** `wm size`/`wm density` là lệnh cấp hệ thống,
Android chặn không cho app thường (kể cả có quyền Accessibility) gọi trực
tiếp. Bảng cài đặt sẽ tự báo "⚠ Chưa phát hiện root" nếu máy bạn chưa root —
lúc đó bật công tắc lên cũng sẽ không có tác dụng gì (app không giả vờ thành
công). Xem `util/ResolutionManager.kt`.

Nếu bạn không muốn root máy mà vẫn muốn tính năng này, cách hợp pháp không
cần root là **Shizuku** (shizuku.rikka.app — mã nguồn mở, cấp quyền kiểu ADB
mà không cần root). Mình chưa tích hợp Shizuku trong bản này vì cần thêm thư
viện + 1 service AIDL riêng, phức tạp hơn mình có thể viết chắc chắn mà
không test được — nếu bạn muốn, nhắn mình làm tiếp phần đó riêng.

## Menu "Thêm thành phần" dạng lưới (mới thêm)

Nút **"🧩 Thêm"** trên thanh công cụ giờ mở lưới các loại thành phần (dựng
lại bố cục từ ảnh bạn gửi, không sao chép icon gốc của họ). 3 mục đầu hoạt
động thật: **Chạm** (nút bấm thường), **Joystick**, **Macro**. Các mục còn
lại (Vuốt, Cuộn chuột, Chế độ xem FPS, Nhìn tự do, Chọn chuột, Nhóm nhấn
giữ, Bóng nổi) hiển thị đúng vị trí cho quen mắt nhưng báo "chưa hỗ trợ" khi
bấm vào — đây là các loại thao tác phức tạp hơn (vuốt liên tục, cuộn chuột,
nhóm nút) mà bản này chưa code, không phải app bị lỗi.

## Chống bị hệ thống "dọn" app khi chơi game nặng (mới thêm)

Game nặng ngốn nhiều RAM, Android (và đặc biệt các hãng như Xiaomi/Oppo/
Vivo/Huawei) hay tự tắt các app chạy nền để giải phóng bộ nhớ — kể cả app
dùng Accessibility. Bản này thêm 2 lớp phòng vệ:

1. **Foreground service**: dịch vụ Accessibility giờ tự chạy kèm 1 thông
   báo nhỏ, gần như im lặng ("Keymapper VN đang hoạt động") — việc này báo
   cho hệ thống biết tiến trình đang "làm việc thật", được ưu tiên giữ lại
   cao hơn app nền bình thường khi máy thiếu RAM. Đây là API chính thức
   (`startForeground`), không phải mẹo.
2. **Nút "2. Bỏ qua tối ưu hoá pin"** trên màn hình chính: mở hộp thoại hệ
   thống xin không bị tự động tối ưu hoá pin (một tính năng Android hay tự
   tắt app ít dùng) — bấm "Cho phép" khi hộp thoại hiện ra.

**Vẫn có giới hạn cần biết thẳng:** nhiều hãng máy (Xiaomi/MIUI, Oppo/
ColorOS, Vivo/FuntouchOS...) có thêm lớp quản lý pin RIÊNG của hãng, nằm
ngoài API chuẩn Android — app không thể tự bật hộ được. Bạn nên vào thêm:
**Cài đặt máy → Pin/Ứng dụng → tìm "Keymapper VN" → bật "Tự khởi động" /
"Không tối ưu hoá pin" / khoá app trong danh sách đa nhiệm** (thường là bấm
giữ hoặc kéo xuống thẻ app trong màn hình Recent Apps rồi bấm biểu tượng ổ
khoá). Cách gọi chính xác khác nhau theo từng hãng máy.

## Cài đặt nâng cao cho Nhìn tự do + Joystick (mới thêm)

Dựa theo các bảng cấu hình bạn gửi ảnh, mình thêm các tuỳ chọn nâng cao:

**Bảng "🖱" (Nhìn tự do) giờ có thêm:**
- Phím bật/tắt nhanh chế độ ngắm bằng chuột (không cần vào lại chế độ sửa)
- Phím tắt "đặt lại góc nhìn" (đưa ngón ảo về đúng điểm neo ngay lập tức)
- Độ nhạy ngang/dọc **tách riêng** (không còn 1 số chung)
- "Chỉ nhả ngón ảo khi chạm biên": BẬT = tự nhấc & đặt lại khi vuốt hết bán
  kính (mượt, xoay vô hạn); TẮT = đứng yên ở biên, không tự nhấc
- Chỉnh bán kính vùng nhìn ngay trong bảng (không cần sửa code)

**Bấm vào Joystick lúc đang sửa** giờ mở bảng "Cấu hình — Joystick" riêng:
- **Loại điều khiển**: WASD / Mũi tên / Tuỳ chỉnh (Tuỳ chỉnh cho gán lại từng
  phím lên/xuống/trái/phải)
- **Bán kính** joystick chỉnh trực tiếp bằng nút −/+
- **Dừng khi bấm hướng ngược lại**: BẬT = giữ 2 phím đối nhau thì đứng yên;
  TẮT (mặc định) = phím bấm sau cùng thắng, thiết thực hơn cho hầu hết game
- **Chế độ chuyển đổi bán kính** (Không có/Nhấn giữ/Nhấn) + **phím nóng** +
  **bán kính phụ** — ví dụ giữ phím Shift để joystick tạm to ra khi cần né
  nhanh, thả ra thì về bán kính bình thường

## Giới hạn cần biết

- Một số game có cơ chế chống giả lập chạm (anti-cheat) có thể chặn
  `dispatchGesture`, đặc biệt game online cạnh tranh — cân nhắc rủi ro banned
  tài khoản trước khi dùng cho game nhiều người chơi.
- Đây là bản nền tảng để bạn tiếp tục phát triển (thêm sửa kích thước nút,
  nhiều trang cấu hình, xoá joystick, nhập/xuất cấu hình, v.v.) — không phải
  sản phẩm hoàn thiện 100% đã kiểm thử.

## Cấu trúc mã nguồn
```
app/src/main/java/com/vnkeymapper/app/
├── MainActivity.kt              # Danh sách cấu hình, bật dịch vụ, chọn game, chọn mẫu
├── ProfileAdapter.kt            # Adapter RecyclerView
├── model/                       # MappedButton, JoystickConfig, MacroConfig, GameProfile
├── data/
│   ├── ProfileRepository.kt     # Lưu/đọc cấu hình dạng JSON
│   └── PresetTemplates.kt       # Mẫu phím dựng sẵn (Free Fire, PUBG Mobile)
├── service/
│   └── KeyMapperAccessibilityService.kt   # Bắt phím + giả lập chạm + macro + ngắm chuột (lõi chính)
├── overlay/
│   ├── OverlayController.kt     # Vẽ nút ảo, kéo-thả, thanh công cụ, bảng cài đặt
│   └── MouseAimView.kt          # Pointer Capture cho ngắm bằng chuột
└── util/KeyNames.kt
```
