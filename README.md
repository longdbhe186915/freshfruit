# FreshFruit — SWP BL5 Group 6

Cửa hàng trái cây trực tuyến, giao trong Hà Nội. Làm theo quy trình Spec-Driven + Agent-Driven Development; AI agent bắt buộc dùng skill ponytail.

Stack: Java 25 · Spring Boot 4.2.0 · Thymeleaf · HTML/CSS/JS · MySQL 9.7 · Maven.

## Demo giao hàng và hoàn tiền

- Kho/chủ shop: Giao hàng → phân công → bàn giao → giao lại hoặc nhận hàng hoàn. Biên bản nhận hoàn lưu thực nhận/đạt/hỏng/thiếu; chỉ hàng đạt được cộng lại tồn.
- Chủ shop: `/shop-owner/hoan-tien` → duyệt hoàn cho đơn đủ điều kiện → sau khi chuyển khoản bên ngoài, nhập mã giao dịch và bằng chứng để xác nhận. Mỗi đơn một lần hoàn, không chuyển tiền tự động. Khách xem trạng thái trong chi tiết đơn.
- Khiếu nại: khách vào `/khieu-nai` để chọn đơn đã giao còn trong hạn, dòng hàng/số lượng, lý do và ảnh; theo dõi, bổ sung theo yêu cầu hoặc rút khi còn mở. Chủ shop vào `/shop-owner/khieu-nai` để tiếp nhận, yêu cầu bổ sung, từ chối có lý do hoặc chuyển sang hoàn tiền. Toàn bộ lưu DB và có lịch sử/thông báo; hướng dẫn tại [NGOC-COMPLAINTS.md](docs/NGOC-COMPLAINTS.md).
- DB Railway dùng chung đã có migration nhận hoàn/hoàn tiền. DB riêng cần chạy migration trước bản code mới; hướng dẫn và giới hạn tại [HOAN-TIEN-DEMO.md](docs/HOAN-TIEN-DEMO.md). Không commit cấu hình DB hoặc bằng chứng thật.

## Chạy trên máy

1. Cài JDK 25, Maven, MySQL 9.7.
2. Tạo database `crms` bằng script SQL của nhóm: `mysql -uroot -p < crms-full-clean.sql`.
3. Chép `application-local.example.yml` thành `application-local.yml`, điền mật khẩu DB.
4. Chạy `mvn spring-boot:run`, mở http://localhost:8080.

Chạy test: `mvn verify`.

Khi `DEMO_ACCOUNTS=true` (mặc định), ứng dụng tạo tài khoản mẫu và bổ sung vùng
`Hà Nội (demo)` cho shop đang hoạt động đầu tiên nếu shop chưa có vùng giao.
Phí demo 25.000đ, miễn phí từ 500.000đ, chuẩn bị 1 ngày; khung 08:00–12:00,
tối đa 20 đơn/ngày/khung nếu shop chưa có khung giờ. Chạy lại không tạo trùng
hoặc mở lại cấu hình đã đóng. Đặt `DEMO_ACCOUNTS=false` khi triển khai thật.
Test đặt hàng tự tạo vùng/khung giờ trong transaction và rollback sau khi chạy.

Tài khoản demo bổ sung: Farm Owner `0900000006` / `farmowner@freshfruit.test`,
Field Staff `0900000007` / `fieldstaff@freshfruit.test`; mật khẩu chung `FreshFruit@123`.
Farm Owner vào `/farm-owner/mua-vu`, Field Staff vào `/field-staff/mua-vu`. Chỉ Delivery Staff vào `/field-staff/giao-hang`. Dữ liệu canh tác lấy từ MySQL qua API.

## Dùng AI agent

Đọc `AGENTS.md`. Claude Code: mở repo, đồng ý cài plugin ponytail khi được hỏi. Trước khi mở PR chạy `/ponytail-review branch`.

Người mới: sau khi clone, gõ cho agent "onboard tôi". Agent kiểm tra máy, chạy build và tóm tắt phần việc của bạn (mục 7 của `AGENTS.md`).

## Cấu trúc

```text
freshfruit/
├── .sdd/
│   ├── constitution.md        # Luật cố định
│   ├── shared_context.md      # Ai làm gì, hàm gọi chéo, trạng thái đơn
│   ├── constraints/business.md# Quy tắc nghiệp vụ
│   ├── specs/                 # _template.md, feat-<ten>/SPEC.md ...
│   └── rfcs/                  # Quyết định kiến trúc
├── docs/api/                  # Danh sách API
├── src/main/java/...          # Backend, chia package theo feature
├── src/main/resources/
│   ├── templates/             # Frontend: trang Thymeleaf
│   └── static/                # Frontend: css, js, ảnh
├── src/test/java/             # Test
├── AGENTS.md, CLAUDE.md       # Luật cho AI agent
├── plan.md                    # Việc đang làm
└── pom.xml
```

## Làm một feature (chi tiết: mục 8 của `AGENTS.md`)

1. Nhánh `spec/<feature>`: viết `.sdd/specs/feat-<feature>/SPEC.md` từ `_template.md`, thêm API vào `docs/api/`, nhờ một người duyệt, merge.
2. Nhánh `agent/<feature>` từ `develop`: code theo spec, `mvn verify`, `/ponytail-review branch`.
3. Mở PR vào `develop`, điền checklist, người review xem demo rồi merge.

### Truy xuất lô thu hoạch

Field Staff mở Lô thu hoạch, bàn giao một lần cho mỗi lô và xác nhận kg đạt. Giờ bàn giao được ghi tự động. Nếu có kg không đạt, ghi lý do, kể cả khi loại một phần. Nếu loại toàn bộ, nhập 0 kg đạt. Shop Owner xem lô nguồn Thu hoạch ở /shop-owner/lo và nhập giá vốn tại đó. Không lập thêm phiếu mua ngoài cho lô này. Farm Owner chọn Duyệt ảnh trên từng lô, bật QR rồi chọn Xem và in QR. Mở trang bằng địa chỉ mà điện thoại truy cập được trước khi in, vì tem dùng địa chỉ website hiện tại. Nhật ký công khai hiển thị giai đoạn, hoạt động và ảnh đã duyệt. Chủ đơn đăng nhập để xem thông tin giao hàng riêng. Phiếu minh chứng có thể in hoặc lưu PDF từ trình duyệt. Phiếu này không thay thế chứng nhận VietGAP.

### Lập mùa vụ

Bổ sung mật độ cây/m² cho giống cũ và chọn quy trình mặc định cùng loại cây. Mỗi kế hoạch sử dụng cả nhà kính. Số cây được tính bằng diện tích nhân mật độ và làm tròn xuống. Có thể chọn nhiều nhà kính trống cùng lúc. Khai báo nhà cung cấp và nơi sản xuất khi tạo vụ, có thể đổi riêng nguồn hoặc mã lô cho từng nhà. Kế hoạch cũ chưa có nguồn cần bổ sung trước khi duyệt.

### Theo dõi canh tác

Mỗi giai đoạn cho đặt tối đa bốn hướng dẫn. Để theo dõi theo kỳ, chọn việc, điền số ngày mỗi kỳ và nội dung cụ thể. Kỳ đầu tính từ ngày bắt đầu dự kiến của giai đoạn. Nhật ký đúng việc và giai đoạn trong kỳ mới được tính. Nhật ký ghi bù dùng giờ thực hiện, hồ sơ vẫn giữ giờ ghi hệ thống. Chọn nhiều vụ trong Nhật ký để ghi chung việc cùng giai đoạn, ảnh tách riêng.

Sự cố chưa xử lý sau 7 ngày không cập nhật được ưu tiên trong danh sách Sự cố. Chủ vườn ghi kết quả xử lý hoặc kết thúc mất mùa. Khi mất mùa, hệ thống giải phóng nhà kính và giữ nguyên các lô đã thu.

### Tìm kiếm trong danh sách canh tác

Nhập từ khóa có dấu hoặc không dấu. Có thể kết hợp nhiều từ như “dua nha 2” hoặc dùng #101 để tìm đúng mã vụ ở các màn có mùa vụ. Chọn nhiều điều kiện để thu hẹp kết quả. Ngày lọc tính cả hai đầu, theo giờ Việt Nam. Màn Nhật ký dùng ngày ghi gần nhất có giai đoạn, màn Mùa vụ dùng ngày bắt đầu. Xóa bộ lọc để về danh sách ban đầu. Từ khóa và bộ lọc được giữ trên URL, hãy kiểm tra nội dung trước khi chia sẻ đường dẫn.
