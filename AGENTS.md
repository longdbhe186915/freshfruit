# AGENTS.md — Hướng dẫn cho AI agent

Dự án: FreshFruit (SWP BL5 Group 6) | Cập nhật: 2026-12-09

Trước mỗi phiên, đọc: file này → `.sdd/constitution.md` → `.sdd/shared_context.md` → `.sdd/constraints/business.md` → spec đang làm (`.sdd/specs/feat-*/SPEC.md`) → `plan.md`.

## 0. Bắt buộc: ponytail

Mọi agent phải cài và dùng skill ponytail (https://github.com/DietrichGebert/ponytail), mức `full`.

- Claude Code: mở repo và đồng ý cài plugin khi được hỏi (đã khai báo trong `.claude/settings.json`). Nếu không được hỏi, gõ hai lệnh riêng: `/plugin marketplace add DietrichGebert/ponytail`, rồi `/plugin install ponytail@ponytail`.
- Agent khác: cài theo `INSTALL.md` trong repo ponytail.
- Trước khi mở PR: chạy `/ponytail-review branch`.
- Shortcut có giới hạn phải ghi `// shortcut: <giới hạn>, <khi nào nâng cấp>`.
- ponytail không phải lý do để bỏ validation, xử lý lỗi, bảo mật hay test cho logic có nhánh, tiền.

## 1. Stack (không tự đổi)

Java 25 · Spring Boot 4.2.0 · Thymeleaf (theo Spring Boot) · HTML, CSS, JS · MySQL 9.7 · Maven · JUnit 5 + MockMvc.

## 2. Cấu trúc

Một project Spring Boot, không tách thư mục frontend/backend:

- Backend: `src/main/java/com/group6/freshfruit/<feature>/` gồm `*Controller`, `*Service`, `*Repository`, entity, DTO.
- Frontend: `src/main/resources/templates/<feature>/*.html` (Thymeleaf), `static/css`, `static/js`. Mọi trang theo `docs/ui/STYLE-GUIDE.md` (dùng layout, class trong `main.css`, không tự thiết kế lại).
- Test: `src/test/java`, cùng package với class được test.

Package theo người: `cart`, `checkout`, `order`, `payment`, `admin` (Long) · `auth`, `account`, `address`, `notification` (Hiếu) · `inventory` (Tấn) · `voucher`, `loyalty` (Khánh) · `delivery`, `complaint` (Ngọc). Chỉ tạo package khi có code.

## 3. Đặt tên

- Class PascalCase, method và biến camelCase, bảng và cột snake_case (theo DB có sẵn).
- URL tiếng Việt không dấu, kebab-case: `/api/gio-hang/san-pham`.
- Tiền dùng `long` (đồng) hoặc `BigDecimal`, không dùng `double`. Giờ theo `Asia/Ho_Chi_Minh`.
- `fetch` thay đổi dữ liệu gọi qua `postJson()` trong `static/js/main.js` (có CSRF).

## 4. Definition of Done

- [ ] `mvn verify` qua.
- [ ] Logic có nhánh, tiền hoặc bảo mật có test.
- [ ] Endpoint mới đã ghi trong `docs/api/` trước khi code.
- [ ] Đã chạy `/ponytail-review branch`.
- [ ] Đã cập nhật `plan.md`.

## 5. Git

- Nhánh: `spec/<feature>` (viết spec), `agent/<feature>` (code), `fix/<việc>`.
- Commit: `feat(cart): ...`, `fix(order): ...`, `spec(checkout): ...`, `docs: ...`, `chore: ...`.
- Không push thẳng `main`, `develop`. PR cần 1 người khác duyệt.

## 6. Quyền của agent

Không bao giờ:

- Đọc hay in `application-local.yml`, mật khẩu DB, khóa cổng thanh toán; commit bí mật.
- Chạy `DROP`, `TRUNCATE`, `DELETE` hàng loạt trên DB.
- Tắt CSRF hay kiểm tra chữ ký IPN để test chạy được.
- Push `main`, `develop`, force push.

Phải hỏi người trước:

- Xóa file, thêm dependency vào `pom.xml`, sửa schema DB.
- Sửa `.sdd/constitution.md`, `.sdd/shared_context.md`, `SPEC.md` đã duyệt.

Phải làm:

- Ghi kế hoạch ngắn vào `plan.md` trước khi code.
- Gặp trường hợp spec không nói tới thì dừng và hỏi, không tự đoán.

## 7. Lần đầu mở repo (onboard)

Khi người dùng nói "onboard tôi" hoặc là thành viên mới, làm theo thứ tự và không sửa file nào:

1. Hỏi người dùng phụ trách feature hoặc package nào, nếu họ chưa nói.
2. Đọc `.sdd/constitution.md`, `.sdd/shared_context.md`, `.sdd/constraints/business.md`, `docs/api/`, `plan.md`.
3. Kiểm tra máy: `java -version` phải là 25; `mvn -v` chạy được; ponytail đã bật chưa; file `application-local.yml` có tồn tại không (chỉ kiểm tra có file, không đọc nội dung).
4. Chạy `mvn verify`. Nếu lỗi, nêu nguyên nhân: sai JDK, chưa có database, sai mật khẩu DB, hay lỗi code.
5. Tóm tắt cho người dùng:
   - Cấu trúc codebase và package của họ.
   - Hàm họ phải gọi sang người khác, hàm người khác gọi họ (theo `shared_context.md`).
   - Câu hỏi còn mở liên quan đến họ.
6. Liệt kê việc người dùng phải tự làm: cài công cụ còn thiếu, cài ponytail bằng `/plugin`, tạo `application-local.yml`, tạo database.

## 8. Quy trình làm một feature

Agent làm đúng thứ tự. Chưa xong bước trước thì không sang bước sau.

**A. Trước khi code (nhánh `spec/<feature>`)**

1. Đọc yêu cầu của feature (màn, transaction đã chốt của nhóm) và `.sdd/constraints/business.md`.
2. Kiểm tra `.sdd/shared_context.md`: feature gọi hàm của ai, ai gọi feature này. Hàm cần mà chưa có trong file thì dừng, báo người dùng hỏi người sở hữu.
3. Tạo `.sdd/specs/feat-<feature>/SPEC.md` từ `_template.md` (chọn mức ngắn hoặc đầy đủ).
4. Thêm hoặc sửa endpoint trong `docs/api/`.
5. Tự soát spec theo checklist cuối `_template.md`. Liệt kê câu hỏi còn mở cho người dùng, không tự trả lời.
6. Dừng. Người dùng mở PR spec, một thành viên khác duyệt và merge. Spec đã duyệt mới được code.

**B. Lập kế hoạch (nhánh `agent/<feature>` tạo từ `develop`)**

1. Đọc lại `SPEC.md` đã duyệt và code đang có trong package liên quan. Tái dùng thứ đã có trước khi viết mới (ponytail).
2. Viết `PLAN.md`: class sẽ tạo hoặc sửa, bảng đọc/ghi, câu cập nhật có điều kiện, chỗ cần `@Transactional`, test sẽ viết.
3. Viết `TASKS.md`: mỗi task đủ nhỏ để xong và test trong một lần.
4. Ghi task đang làm vào `plan.md`.
5. Dừng, đưa `PLAN.md` cho người dùng duyệt.

**C. Code**

1. Làm từng task trong `TASKS.md`. Xong task nào thì tích task đó và cập nhật `plan.md`.
2. Mỗi task: `mvn verify` phải qua trước khi sang task sau.
3. Gặp trường hợp spec không nói tới thì dừng và hỏi.

**D. Trước khi mở PR**

1. Đối chiếu từng acceptance criteria trong `SPEC.md` với code và test.
2. Chạy `/ponytail-review branch`, xử lý góp ý.
3. Báo người dùng: đã làm gì, bỏ qua gì, rủi ro gì. Người dùng tự mở PR và điền checklist.
