# Cài thử EXE/APK và kết nối DEVDECK

Áp dụng cho bản thử nghiệm1.10.0-rc.4, Android versionCode15. Chưa phải bản phát hành ổn định. Build và smoke test ZIP đã đạt; xem LOCALIZATION_REPORT.md. Installer/APK mới chưa được cài kiểm thử trên máy thật; SHA256SUMS.txt phải khớp file nhận được.

Đổi ngôn ngữ: Windows Host → Language / Ngôn ngữ → Tiếng Việt; có thể chọn trong Setup hoặc menu Tray. Android/Dashboard → Settings → Appearance and device → Language / Ngôn ngữ → Tiếng Việt. Chưa pairing thì dùng lựa chọn này ngay trong Connection. Tùy chọn được lưu riêng trên từng thiết bị; thuật ngữ CPU, GPU, RAM, USB, Wi-Fi, TLS, Macro, Widget và tên do bạn đặt được giữ nguyên.

## 1. Build từ source (chỉ trên máy phát triển)

Cần Java21, Maven3.9.x, Node22+, .NET SDK10.0.404, PowerShell7.4+, Android SDK36/Build Tools36/Platform Tools và Inno Setup đã cài từ nguồn chính thức. Không cần các SDK/build tool này trên máy chỉ cài Host.

Tại thư mục repository, chạy trong PowerShell7:

```powershell
./scripts/check-release-version.ps1
./scripts/build-release.ps1 -IsccPath '<approved path to ISCC.exe>'
```

Pipeline chạy test và build frontend/backend/Agent/Tray/Android/installer, không tự ký, cài hay publish. Kết quả thành công nằm trong `dist/release/1.10.0-rc.4/`. Không ghi đè thư mục candidate đã tồn tại; giữ lại bản trước khi chủ động build lại. Snapshot và log riêng nằm dưới `.tools/`.

## 2. Cài thử trên Windows

- Dùng Windows11 x64 với tài khoản đăng nhập thông thường. Cài Java21 x64, ASP.NET Core Runtime10, .NET Desktop Runtime10 và PowerShell7.4+ từ các liên kết chính thức trong runtime-dependencies.json. Không cần Node, Maven hay .NET SDK để chạy Host đã cài.
- Dùng `DEVDECK-Setup-v1.10.0-rc.4.exe`. Đây là installer chưa ký; không tắt SmartScreen hay các bảo vệ Windows để chạy. Chỉ tiếp tục theo chính sách của máy sau khi đã kiểm tra nguồn và checksum.
- Nếu đang dùng DEVDECK, đóng stack qua Tray → Stop rồi Exit trước khi nâng cấp. Giữ nguyên thư mục dữ liệu; không xóa pairing để vượt lỗi cập nhật. Installer/nâng cấp trên máy sạch chưa được xác minh đầy đủ.
- Mở DEVDECK Host trong Start Menu để vào cửa sổ quản lý native; bấm đúp Tray cũng mở cửa sổ này. Trong Setup / Compatibility: Check dependencies → Initialize Host → Start Host → Detect capabilities. Initialize tạo mới hoặc giữ đúng danh tính hiện có, không dùng profile riêng của người khác.
- Dữ liệu riêng nằm trong `%LOCALAPPDATA%/DEVDECK/production`; không chia sẻ file khóa, DPAPI, pairing hoặc QR còn hiệu lực. Không bật khởi động cùng Windows nếu chưa chủ động muốn dùng.

## 3. Cài thử trên Android

- Chọn `DEVDECK-1.10.0-rc.4-debug.apk` để test. APK `release-unsigned.apk` chỉ là kết quả build, không cài trực tiếp được. Chưa có APK ký phát hành chính thức.
- Android khai báo tối thiểu7.0/API24 nhưng giao diện cần Android System WebView111+. Bằng chứng máy thật hiện chỉ có Android14 từ checkpoint trước; APK mới và máy Android cũ chưa được xác nhận.
- Chép APK debug sang điện thoại, mở bằng trình quản lý file và làm theo quy trình cài đặt Android cho nguồn tin cậy. Không bỏ qua bảo vệ Android. Nếu chữ ký không khớp bản cũ, dừng lại và kiểm tra signing; không gỡ app chỉ để vượt lỗi vì sẽ mất dữ liệu ghép đôi.
- Không cần root. Giao diện có landscape và portrait; Home/Deck/Apps/Connect nằm dưới cùng khi portrait. Chưa có Host thì dùng màn hình setup/pairing.

## 4. Kết nối USB-first

1. Cắm cáp USB truyền dữ liệu. Bật Developer options/USB debugging; mở khóa điện thoại và chỉ chấp thuận RSA của máy tính của bạn.
2. Trong Windows Setup chọn USB tools location và chỉ đến adb.exe của Android Platform Tools chính thức.
3. Tray → Register USB Phone: chủ động chọn đúng điện thoại rồi Approve selected USB phone. Không tự chọn thiết bị, không bật wireless debugging, không tự chạy lệnh adb reverse bên ngoài Agent.
4. Tray → Pair Android Device mở QR ngắn hạn. Trên Android chọn Scan QR Code, quét từ đúng cửa sổ Windows, so sánh giá trị xác minh hai bên, rồi chấp thuận trên Windows với quyền cần thiết. Chỉ quét QR chưa cấp quyền điều khiển nếu chưa được Windows duyệt.
5. Android Connection chọn Auto (USB first) hoặc USB only. Chờ trạng thái Host đã xác thực và route USB hợp lệ; đang sạc hoặc có tunnel chưa đủ chứng minh kết nối.

USB dùng HTTPS loopback riêng (mặc định8444), không phải địa chỉ HTTP backend10000 và không phải cổng Agent8765. Không tự nhập `http://127.0.0.1:10000` trên điện thoại để thay cho pairing.

## 5. Wi-Fi và tự chuyển kết nối

- Cả máy tính và điện thoại dùng mạng riêng tin cậy. Tray → Private LAN / USB Only: chọn/duyệt đúng adapter PRIVATE, bật LAN có TLS. Địa chỉ DHCP/discovery chỉ là gợi ý; danh tính Host được tin từ QR cục bộ.
- Chỉ cấu hình quy tắc firewall cho địa chỉ/interface mạng riêng và cổng TLS cần thiết (mặc định8443), theo INSTALLATION.md. Không tắt Firewall, không mở port Internet, không mở Agent/ADB ra LAN.
- Ghép đôi bằng QR khi endpoint Wi-Fi được cấu hình. Nếu phiên pairing trước chưa chứa endpoint hiện tại, dùng luồng Pair/Change computer rõ ràng từ Windows; không tắt kiểm tra chứng chỉ hay gửi credential tới Host tìm thấy bất kỳ.
- Chọn Wi-Fi only nếu không dùng USB. Auto (USB first) dùng USB khi hợp lệ và dự kiến fallback Wi-Fi đã ghép đôi; kiểm tra trạng thái route thực tế. USB-only không cần bật LAN.
- Chuyển USB/Wi-Fi thực tế, DHCP và sleep/resume của bản mới còn cần kiểm thử máy thật. Không coi test loopback là bằng chứng failover vật lý.

## 6. Kiểm tra và xử lý lỗi

- Host và Agent phải healthy trước; có thể dùng Tray status/logs. Browser tùy chọn: Host → Open dashboard → Create temporary browser access → Open local dashboard. Bấm Copy temporary token và dán vào Settings / Device access trên đúng dashboard loopback. Token ngắn hạn không tự gia hạn; clipboard có thể bị ứng dụng khác hoặc lịch sử clipboard đọc. Android dùng pairing, không dùng token browser.
- Điện thoại không hiện trong đăng ký USB: kiểm tra cáp, mở khóa, RSA, Platform Tools và driver hãng. Chỉ chọn lại thiết bị sau khi xác minh đúng máy.
- TLS/pairing lỗi: kiểm tra giờ hệ thống, QR hết hạn, đúng Host và adapter; không tắt xác minh TLS. Giữ nguyên danh tính đã ghép đôi hoặc thay Host qua quy trình rõ ràng.
- Offline/unauthorized: không thử slider/launch liên tục. Kết nối và quyền phải hợp lệ trước; số liệu không có sẽ hiện unavailable, không phải0.
- Không có cảm biến/độ sáng/G-Helper: xem capability; không phải mọi máy hỗ trợ mọi tính năng. Chưa thực hiện test phần cứng chỉ vì build thành công.
- Thu hồi điện thoại tại Windows Trusted Devices. Disconnect giữ pairing; Forget/Unpair cần kiểm tra thu hồi phía Host nếu điện thoại offline.

Xem thêm QUICKSTART_VI.md, PAIRING.md, TROUBLESHOOTING.md, UI_REFRESH_REPORT.md và RELEASE_READINESS.md. Chưa tự cài artifact, đổi startup/firewall, push hay publish trong checkpoint giao diện.
