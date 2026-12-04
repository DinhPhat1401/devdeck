Ngôn ngữ (từ rc.4): chọn **Language / Ngôn ngữ → Tiếng Việt** trong Host Windows, Setup hoặc Tray; trên Android/dashboard chọn ở Cài đặt hoặc Kết nối (kể cả trước khi ghép đôi). CPU/GPU/RAM, USB/Wi-Fi, token, Macro/Widget/Profile và tên bạn đặt được giữ nguyên. Không đổi ngôn ngữ của hệ điều hành. Xem LOCALIZATION_REPORT.md cho kết quả build thực tế.

Hướng dẫn build, cài bản test1.10.0-rc.2 và kết nối USB/Wi-Fi: [TEST_INSTALL_GUIDE_VI.md](TEST_INSTALL_GUIDE_VI.md). Trạng thái build thực tế: [UI_REFRESH_REPORT.md](UI_REFRESH_REPORT.md).

# Bắt đầu với DEVDECK

Bản 1.10.0-rc hiện dành cho đánh giá nội bộ, chưa sẵn sàng phát hành công khai. Chưa có APK release được ký bằng danh tính phát hành chính thức; APK unsigned không cài trực tiếp được.

1. Trên Windows11 x64, cài Java21, ASP.NET Core Runtime10, .NET Desktop Runtime10 và PowerShell7.4+ từ nguồn chính thức. DEVDECK không tự tải/chạy bộ cài phụ thuộc.
2. Cài DEVDECK Host theo tài khoản Windows của bạn. Mở biểu tượng khay hệ thống → Setup / Compatibility, kiểm tra phụ thuộc, Initialize Host rồi Start Host. Mỗi lần cài độc lập có danh tính và khóa riêng.
3. Cài APK đã ký hợp lệ từ nguồn bạn tin cậy. Giữ dữ liệu khi cập nhật; đừng gỡ ứng dụng để vượt lỗi chữ ký. Điện thoại cần WebView111+; Android14 đã được dùng chạy test, máy Android cũ hơn chưa được xác nhận.
4. Dùng USB: bật Developer options/USB debugging, dùng cáp truyền dữ liệu, chỉ cho phép máy tính của bạn. Trong Tray chọn adb.exe của Platform Tools chính thức rồi Register USB Phone và chọn đúng điện thoại. Wi-Fi-only không cần bật USB debugging.
5. Trong Tray chọn Pair Android Device. Điện thoại quét QR từ cửa sổ Windows đáng tin cậy, so sánh giá trị xác minh trên hai máy, sau đó bạn chấp thuận trên Windows. Thiết bị tìm thấy qua mạng không tự được tin cậy.
6. Nếu dùng Wi-Fi, chủ máy bật LAN trên đúng adapter mạng riêng qua giao diện Tray. Không mở cổng ra Internet, không tắt Firewall hay kiểm tra TLS. USB-only vẫn dùng HTTPS loopback riêng và không cần LAN.
7. Chọn Auto (USB first), USB only hoặc Wi-Fi only trong Connection. Disconnect giữ ghép đôi nhưng dừng tự kết nối; Reconnect tiếp tục. Change computer mở quy trình ghép đôi máy thay thế; không gửi khóa của máy cũ sang máy mới. Chỉ một Host hoạt động tại một thời điểm.
8. Dùng Dashboard để chọn/chỉnh widget. Ứng dụng cần chủ Windows phê duyệt trong Approved Applications. G-Helper là tùy chọn riêng ASUS; máy không có pin, cảm biến hay điều khiển độ sáng phù hợp sẽ hiện trạng thái không hỗ trợ/không có dữ liệu.

Trusted Devices trên Windows cho phép đổi quyền và thu hồi điện thoại. Mất điện thoại: thu hồi quyền trên Host. Không chia sẻ QR, token, khóa, file DPAPI hoặc log riêng tư.

Khởi động cùng Windows là tùy chọn phải bật rõ ràng. Thoát Tray trước khi cập nhật/gỡ cài đặt; mặc định gỡ cài đặt giữ dữ liệu riêng. Chỉ xác nhận xóa khi muốn mất danh tính, thiết bị tin cậy, macro và tùy chọn của Host đó. Không xóa Java/.NET/ADB dùng chung.

Xem INSTALLATION.md, PAIRING.md, TROUBLESHOOTING.md và COMPATIBILITY.md cho chi tiết và những mục chưa kiểm thử.
