# Phase 10.1 — Hướng dẫn kiểm thử thiết bị thật

Ngày03/12/2026. Candidate637ddeb /1.10.0-rc: **NOT READY**. Đây là quy trình cho lần kiểm thử được chủ máy cho phép, không phải kết quả đã đạt. Không tự cài/gỡ, đổi startup/firewall, rút thiết bị đang làm việc, sleep, chạy macro thật hoặc điều khiển phần cứng ngoài phạm vi cho phép.

Trong phiên này, chủ máy chỉ cho phép âm lượng/mute và độ sáng an toàn rồi khôi phục. Âm lượng/mute đã có readback và khôi phục; độ sáng chưa được ghi vì discovery lỗi RA-101-004. Các trường kết quả còn trống bên dưới là **CHƯA CHẠY**. Không điền PASS từ cột kỳ vọng. Không dùng bản release unsigned để cài. Chỉ dùng VM/máy/user thử nghiệm cho cài đặt, startup, nâng cấp và gỡ. Không chụp token, QR còn hiệu lực, serial, tên máy hoặc dữ liệu cá nhân.

Mỗi ca phải ghi revision, SHA-256 artifact, OS/WebView, loại kết nối, thời gian bắt đầu/kết thúc, kết quả thực tế và bằng chứng đã che dữ liệu riêng. Dừng khi Host identity không khớp, ownership không rõ, âm thanh/màn hình không khôi phục được, hoặc thiết bị có dấu hiệu bất thường. Dùng điều khiển Windows vật lý để phục hồi; không cố retry lệnh có kết quả chưa rõ.

## Đợt1 — Cài đặt và khởi động (PHY-01)

- **Phần cứng:** VM Windows11 x64 hoặc PC thử nghiệm riêng, màn hình và bàn phím.
- **Điều kiện:** Có phê duyệt cài đặt; snapshot/backup; xác minh hash và nguồn installer; chưa dùng dữ liệu Host thật. Runtime Java21, ASP.NET Core10, Desktop10, PowerShell7.4+ từ nguồn chính thức. Installer hiện chưa ký nên chỉ đánh giá trong môi trường cô lập.
- **Bước an toàn:** (1) Chụp danh sách runtime và ứng dụng thử trước cài. (2) Cài bằng user thường, không chọn autostart. (3) Mở Tray/Setup, kiểm tra dependency, khởi tạo Host mới, Start. (4) Kiểm tra backend/Agent sẵn sàng và dashboard đóng gói mở khi không có Node/dev server. (5) Start lần nữa, xác nhận không có stack lặp. (6) Chỉ trong user thử nghiệm, chọn bật startup rõ ràng, đăng xuất/đăng nhập rồi kiểm tra một Tray/một stack. (7) Tắt startup.
- **Kỳ vọng:** Lỗi dependency rõ ràng; dữ liệu ở thư mục user; không yêu cầu chỉnh source, SYSTEM/admin hoặc cloud; chỉ task đúng chủ sở hữu bị thay đổi. **RA-101-002 phải được sửa trước bước startup.**
- **Quan sát:** Tray → Setup/Status, Task Manager và Task Scheduler của user thử nghiệm.
- **Khôi phục:** Stop bằng Tray; tắt task thuộc đúng bản cài; trả snapshot. Không xóa Java/.NET/ADB dùng chung.
- **Bằng chứng:** Hash, ảnh Setup/Status/task action đã che user, số tiến trình, log đã vệ sinh.
- **Kết quả thực tế:** __________
- **PASS / FAIL / BLOCKED:** __________

## Đợt2 — Ghép Wi-Fi và bảo mật (PHY-02)

- **Phần cứng:** Host thử nghiệm, điện thoại được chọn, Wi-Fi riêng được phép kiểm thử; không dùng mạng công cộng.
- **Điều kiện:** Chủ mạng/máy đồng ý, HTTPS và private adapter được phê duyệt; hai bên nhìn được QR qua màn hình Windows đáng tin. Không dùng credentials người dùng thật.
- **Bước an toàn:** (1) Không cắm USB, mở app chưa ghép trong profile thử. (2) Chọn discovery/manual chỉ làm gợi ý, chưa gửi credentials. (3) Mở Pair trên Windows, quét QR, đối chiếu Host/identity, tạo pending. (4) Chưa approve: thử đọc/control vô hại, phải bị từ chối. (5) Reject rồi thử dùng lại QR, không được cấp quyền. (6) Tạo QR mới, approve MONITOR_ONLY, xem telemetry; thử control trong fixture không gây tác dụng, phải bị chặn. (7) Đổi BASIC/FULL trong owner UI, xác nhận chỉ quyền tương ứng và không có quyền quản trị pairing. (8) Thu hồi thiết bị test khi SSE đang mở; thử kết nối lại. (9) QR hết hạn/replay phải bị từ chối; không gửi hàng loạt yêu cầu trên máy làm việc. (10) Sau phê duyệt riêng của quản trị mạng, đổi DHCP của Host thử và kiểm tra cùng identity; Host khác/discovery giả không được tự tin cậy.
- **Kỳ vọng:** Chỉ owner cục bộ approve; revoke ngắt stream/test token; TLS hostname+SPKI giữ nguyên, không trust-all; không tự chọn Host mới.
- **Quan sát:** Trusted Devices trên Windows, màn hình Connection Android, log status không chứa secrets.
- **Khôi phục:** Revoke đúng identity test, đóng Pair, tắt listener LAN test; khôi phục adapter theo chủ mạng. Không revoke điện thoại đang dùng thật.
- **Bằng chứng:** Timeline pending/approve/revoke, lỗi HTTPS đã che địa chỉ, thời điểm stream dừng, cấu hình transport không chứa token.
- **Kết quả thực tế:** __________
- **PASS / FAIL / BLOCKED:** __________

## Đợt3 — USB và chuyển tuyến tự động (PHY-03, CON-01–24)

- **Phần cứng:** Điện thoại đã được chọn rõ, cáp dữ liệu tốt, cáp chỉ sạc, hub và điện thoại thứ hai nếu có; Host/mạng thử riêng.
- **Điều kiện:** Cho phép bật USB debugging và xác nhận RSA đúng máy; chỉ Agent quản lý mapping; lưu trạng thái mạng/transport ban đầu. Không restart ADB dùng chung khi chưa được cho phép.
- **Bước an toàn:** Thực hiện từng dòng dưới đây; sau mỗi dòng chờ trạng thái ổn định, đọc telemetry/health vô hại, ghi active route và timestamp. Không chạy macro/launch để đo failover. Chỉ rút cáp/hub thử, không rút ổ dữ liệu. Chỉ mở conflicts qua fixture có ownership rõ, không ghi đè mapping lạ. Pause commands trong lúc chuyển; không retry side effect mơ hồ.

| Ca | Thao tác / kỳ vọng cần quan sát | Kết quả thực tế / PASS-FAIL |
| --- | --- | --- |
| CON-01 | Tắt Wi-Fi trên phone thử rồi USB; xác minh HTTPS Host và tunnel đã chọn, USB hoạt động | __________ |
| CON-02 | Không USB, Wi-Fi riêng; xác minh trusted Host qua TLS, Wi-Fi hoạt động | __________ |
| CON-03 | Có cả hai; USB được ưu tiên, chỉ một stream của client | __________ |
| CON-04 | Rút USB khi Wi-Fi tốt; UI báo chuyển/offline trung thực | __________ |
| CON-05 | Đợi fallback; ghi thời gian đến telemetry thật, không đếm biểu tượng Wi-Fi là connected | __________ |
| CON-06 | Cắm lại USB khi đang Wi-Fi; không dispatch lệnh trong chuyển tuyến | __________ |
| CON-07 | USB được phục hồi theo preference; stream cũ đóng, không phát lại lệnh | __________ |
| CON-08 | Dùng cáp chỉ sạc; không gắn nhãn USB connected giả | __________ |
| CON-09 | Phone test chưa authorize ADB; hướng dẫn xác nhận, không tự bỏ bảo vệ | __________ |
| CON-10 | Cắm USB lạ; không tự chọn/ghi nhớ thiết bị đó | __________ |
| CON-11 | Hai phone test; chỉ phone operator chọn có mapping DEVDECK | __________ |
| CON-12 | Fixture tạo conflict có ownership rõ; fail closed, không xóa mapping bên khác | __________ |
| CON-13 | Fixture ngắt giữa lưu intent/tạo mapping; phục hồi không chiếm mapping không rõ | __________ |
| CON-14 | Chỉ khi không ai dùng ADB và được duyệt: restart ADB, xác minh intent/tunnel recovery | __________ |
| CON-15 | Restart backend riêng qua lifecycle manager; UI mất/kết nối lại đúng, không lặp process | __________ |
| CON-16 | Restart Agent riêng; tunnel đúng phone phục hồi, listener không ra LAN | __________ |
| CON-17 | Sau lưu công việc và duyệt sleep: sleep/resume Host, kiểm tra identity/route | __________ |
| CON-18 | Home/background rồi foreground Android; stream/awake/brightness lifecycle đúng | __________ |
| CON-19 | Đóng/mở app bình thường; giữ layout/Host, không tự approve Host khác | __________ |
| CON-20 | Mạng riêng không Internet; Wi-Fi local vẫn dùng được, assets khởi động offline | __________ |
| CON-21 | Đổi DHCP trên mạng thử được duyệt; hint mới không thay trust identity | __________ |
| CON-22 | Revoke identity test rồi reconnect; cả access/refresh không tái cấp quyền | __________ |
| CON-23 | Tắt cả hai route trên phone thử; UI offline/controls disabled, không fake telemetry | __________ |
| CON-24 | Endpoint trỏ Host test khác; không gửi credentials cũ, yêu cầu ghép rõ ràng | __________ |

- **Quan sát:** Connection diagnostics Android, Agent tunnel status, subscriber count và timeline. Reverse mapping toàn cục không chứng minh chính xác HTTP client là phone vật lý nào.
- **Khôi phục:** Cắm cáp tốt ban đầu, khôi phục Wi-Fi/preference, dừng fixture qua Agent, chỉ dọn mapping đã xác minh thuộc fixture. Không tự bật wireless debugging.
- **Bằng chứng:** Timeline route/timestamp/stream count và RTT vô hại; che serial/endpoint/token. Giữ kết quả từng CON, không gộp24 PASS khi chỉ một ca đạt.
- **Kết quả thực tế của đợt:** __________
- **PASS / FAIL / BLOCKED:** __________

## Đợt4 — Monitoring (PHY-04)

- **Phần cứng:** Laptop/desktop thử, GPU/monitor/battery thực tế; không cần có mọi sensor.
- **Điều kiện:** Công cụ đối chiếu được cài sẵn hoặc chủ máy cho phép; không tự cài utility/driver hoặc nâng quyền. Giữ workload ổn định.
- **Bước an toàn:** (1) Ghi timestamp, CPU/logical/physical cores, RAM total/available, disk capacity/usage, network rates, uptime, battery. (2) So Windows Task Manager/Settings ở cùng cửa sổ thời gian. (3) Nếu có reference sẵn, so CPU/GPU temp/load/memory/fan/clock/power trên từng GPU/sensor. (4) Ghi sensor không hỗ trợ là unavailable; không ghi0 thay null. (5) Dừng demand/PAUSED và xem tài nguyên được nhả; không ép dGPU thức chỉ để làm đẹp số.
- **Kỳ vọng:** Dữ liệu thật/timestamp/stale rõ; sai khác cửa sổ CPU/free-vs-available được giải thích; không có disk activity thì ghi NOT EXPOSED. Không xác nhận dGPU sleep nếu thiếu reference tin cậy.
- **Quan sát:** System Monitor, diagnostics, công cụ Windows; không dùng chính API làm reference độc lập cho mọi metric.
- **Khôi phục:** Trả monitoring preference, đóng công cụ đối chiếu thử; không đổi power plan.
- **Bằng chứng:** Bảng hai nguồn/timestamp/đơn vị/status, ảnh đã che thông tin máy.
- **Kết quả thực tế:** Phiên này RAM total khớp16788467712 bytes; CPU so gần thời gian chưa đủ precision pass; sensor độc lập chưa có.
- **PASS / FAIL cho toàn đợt:** __________

## Đợt5 — Hardware controls (PHY-05A / PHY-05B)

- **Phần cứng:** Audio endpoint, màn hình trong/ngoài; optional USB audio và màn hình DDC/CI được chọn rõ.
- **Điều kiện:** Đồng ý từng control; không có cuộc họp/ghi âm, không đeo tai nghe âm lượng lớn. Ghi volume/mute/brightness gốc và chuẩn bị phím Windows phục hồi. **Chưa chạy brightness cho đến khi RA-101-004 được sửa và kiểm chứng.**
- **Bước an toàn:** (1) Đọc đúng default endpoint. (2) Nếu volume>1, giảm1 điểm, chờ debounce và readback thật; không tăng âm lượng. (3) Nếu ban đầu unmuted, bật mute rồi đọc lại. (4) Khôi phục đúng volume/mute gốc và readback. (5) Sau sửa discovery và phê duyệt, chọn từng display ID, đổi brightness tối đa2 điểm trong vùng an toàn trên safe minimum, đọc lại, khôi phục ngay. (6) Per-app volume/mic/media/G-Helper/hotplug là ca riêng: chỉ chạy sau phê duyệt cụ thể; dùng audio test, không call thật. G-Helper chỉ xác nhận command-sent nếu không đọc được profile.
- **Kỳ vọng:** UI theo actual state, unsupported rõ; không false success, không làm tối đến mất khả năng phục hồi; thiết bị khác không bị đổi.
- **Quan sát:** Public API readback + Windows volume/display panel, nghe/nhìn xác nhận của người dùng nếu có.
- **Khôi phục:** finally trả toàn bộ trạng thái gốc, nếu API lỗi dùng Windows Settings/phím vật lý. Không retry liên tục.
- **Bằng chứng:** Device loại/ID đã băm, before/request/after/restored; tách API readback với quan sát cảm nhận.
- **Kết quả thực tế:** PHY-05A volume100→99, mute false→true, restore100/false **PASS qua readback**. PHY-05B discovery503 **FAIL**; không ghi brightness. Mic/per-app/media/profile/hotplug **CHƯA CHẠY**.
- **PASS / FAIL toàn đợt:** FAIL — discovery; không suy ra mọi control đều lỗi.

## Đợt6 — Macro và workspace (PHY-06)

- **Phần cứng:** Host user thử, controller test.
- **Điều kiện:** Phê duyệt macro vô hại; app được owner allowlist; không nhận executable/args/shell từ Android. Không chọn macro thật chứa dữ liệu cá nhân.
- **Bước an toàn:** (1) Dùng template inactive để kiểm tra missing app. (2) Owner duyệt app thử và chuỗi read-only/wait/launch disposable app. (3) Chạy một lần, kiểm tra thứ tự/progress. (4) Ca riêng thử cancel/timeout/failure. (5) Gửi cùng operation ID qua fixture, xác nhận không chạy hai lần. (6) Ngắt route chỉ trong ca được duyệt; query trạng thái operation, không retry ambiguous command. (7) Restart backend riêng, kiểm tra recovery không tái launch. (8) Chỉ Stop managed process có ownership verified.
- **Kỳ vọng:** IDs allowlist, unknown thay success giả, client không đăng ký path/command, không kill process không thuộc DEVDECK.
- **Quan sát:** Execution progress, status lookup, PID/start/path của process test; log sanitized.
- **Khôi phục:** Cancel job test, stop đúng process được sở hữu, bỏ definition test sau backup; không xóa cấu hình thật.
- **Bằng chứng:** Operation ID giả/test, bước+timestamp+trạng thái, số lần launch; không ghi nội dung riêng.
- **Kết quả thực tế:** __________ (phiên audit chỉ automated/mock, không macro thật).
- **PASS / FAIL / BLOCKED:** __________

## Đợt7 — Resource optimization (PHY-07)

- **Phần cứng:** Host/phone thử, mạng/cáp tốt; công cụ counter có sẵn.
- **Điều kiện:** Production build đúng hash, workload/nguồn pin được ghi; lưu preference; benchmark cũ đang lỗi RA-101-001, không hạ authentication để chạy.
- **Bước an toàn:** (1) Ghi baseline trước Host. (2) Sau start ổn định, đo STANDBY/ECO/ACTIVE/PAUSED mỗi mode ít nhất5 phút, bao gồm Tray+supervisor+Agent+JVM. (3) Đo30+ health/read-only RTT mỗi route thật, p50/p95/p99, không lặp macro/launch/control. (4) Đo chuyển tuyến bằng timestamp sau khi được cho phép. (5) Thử một/hai subscriber; background/foreground phone. (6) Workload IDE và nguồn pin là các ca riêng được duyệt, không rút nguồn làm mất công việc.
- **Kỳ vọng:** So với targets CPU standby<0.5%, active<2%, privateWS<500MB; RTT USB<20ms/Wi-Fi<50ms, failover3–5s là mục tiêu, không tự PASS. Không lặp sampler/process; dGPU unknown nếu thiếu reference.
- **Quan sát:** Tổng CPU/privateWS/privatebytes/heap/handles/threads/process count/disk writes/telemetry interval; phân biệt loopback với phone RTT.
- **Khôi phục:** Preference/nguồn/route ban đầu, đóng subscriber thử, Stop stack test.
- **Bằng chứng:** Raw counter sanitized, số mẫu/cửa sổ/đơn vị, tổng gồm các process nào, percentile method.
- **Kết quả thực tế:** Có số đo ngắn ba process và soak184giây trong BENCHMARK.md; chưa gồm Tray, chưa đo RTT route thật.
- **PASS / FAIL cho đầy đủ targets:** __________

## Đợt8 — Sleep/resume và ổn định (PHY-08)

- **Phần cứng:** Host/phone thử, điện/cáp ổn định.
- **Điều kiện:** Lưu toàn bộ công việc; phê duyệt sleep; không download/meeting/ghi đĩa quan trọng; profile disposable và backup. Không cố gây crash trên user đang làm việc.
- **Bước an toàn:** (1) Soak ít nhất2giờ, sau đó ca8giờ nếu cho phép, ghi counter mỗi5–10giây và checkpoint. (2) Trong ca riêng sleep/resume bình thường3 lần. (3) Background/foreground/khóa/mở phone bằng thao tác người dùng. (4) Kiểm tra một active stream/client, freshness, route và identity; không lặp lệnh mơ hồ. (5) Xoay640×360/800×360/360×640 hoặc kích thước thật, xem touch/overflow; haptics/awake/dimming chỉ trong foreground, pause trả override.
- **Kỳ vọng:** Không false connected/stale success/process lặp, không tăng tài nguyên kéo dài không giải thích; không kết luận leak từ vài mẫu. Layout/pairing còn nguyên.
- **Quan sát:** Status Android/Tray, Windows counter, native lifecycle và history bounded.
- **Khôi phục:** Wake bằng phím vật lý, trả awake/brightness và orientation/preference; Stop đúng stack test nếu bất thường.
- **Bằng chứng:** Timeline resume/reconnect, đồ thị counter dài hạn, ảnh UI sanitized, lý do mọi khoảng thiếu mẫu.
- **Kết quả thực tế:** __________ (184giây audit không thay thế ca này).
- **PASS / FAIL / BLOCKED:** __________

## Đợt9 — Nâng cấp và gỡ trong môi trường cô lập (PHY-09)

- **Phần cứng:** VM/PC/user thử riêng, controller test; snapshot trước mỗi ca.
- **Điều kiện:** Được phép install/upgrade/uninstall; cùng signing identity hợp lệ cho APK; không dùng unsigned release hoặc uninstall để che signature mismatch. Sửa RA-101-002 trước thử cleanup task.
- **Bước an toàn:** (1) Tạo hai installation/profile độc lập, so server UUID/SPKI/credentials bằng equality/hashes không xuất secrets; credentials A phải bị B từ chối. (2) Trong A, tạo layout/macro inactive/pairing test/preference. (3) Stop và backup nhất quán, upgrade candidate; kiểm tra retention/validated migration và identity không đổi. (4) Dùng fixture cấu hình invalid/schema mới, xác nhận không thay file cũ. (5) Cập nhật APK đúng chữ ký, kiểm tra dữ liệu được giữ; nếu mismatch dừng. (6) Uninstall lựa chọn giữ data; chỉ application/tasks/shortcuts/mapping owned bị dọn, runtime dùng chung còn. (7) Ca snapshot khác chọn xóa user data rõ ràng. (8) Đặt foreign task/process/mapping fixture, xác nhận không bị xóa.
- **Kỳ vọng:** Upgrade fail có recovery, độc lập identity, không mất pairing/layout; uninstall không xóa shared runtime/tài nguyên bên khác.
- **Quan sát:** Installer/tray, file hash/schema/backup, Task Scheduler, ứng dụng và app-data thử.
- **Khôi phục:** Trả snapshot hoặc khôi phục cặp application+profile cùng phiên bản; không trộn private keys hai Host.
- **Bằng chứng:** Hash before/after, migration result, lựa chọn giữ/xóa data, danh sách owned resources sanitized.
- **Kết quả thực tế:** __________ (profile/mocks pass, clean OS/GUI upgrade chưa chạy).
- **PASS / FAIL / BLOCKED:** __________

Khi hoàn thành từng đợt, gửi kết quả thực tế đã che dữ liệu riêng để cập nhật TEST_MATRIX/RELEASE_GATE_REPORT. Không công bố READY hoặc sang Phase11 chỉ dựa vào checklist được viết ra.
