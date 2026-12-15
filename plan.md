# plan.md — Việc đang làm

## Hoàn tiền thủ công và nhận hoàn tối giản (15/12/2026)
- [x] Người dùng giao quyền chốt luồng demo, code, kiểm tra và push future/ngoc, sau cùng tắt máy. Đã thêm shipment_returns/order_refunds trên DB chung, backup riêng ngoài Git trước migration; không thay dữ liệu cũ.
- [x] Kho nhận hàng returning: kiểm đúng số xuất, chỉ nhập lại hàng đạt/lô còn bán được, toàn bộ hỏng vẫn lưu biên bản; đổi returned và đơn delivery_failed cùng transaction với return_in. Chủ shop duyệt hoàn cho đơn đã thu tiền, đủ điều kiện trả hàng/hủy hoặc khiếu nại; xác nhận chuyển khoản bên ngoài có bằng chứng, chống trùng, mỗi đơn một lần.
- [x] Giao diện theo actor, khách xem trạng thái hoàn tiền; Maven verify BUILD SUCCESS 208 test; sau chỉnh lọc dòng khiếu nại chạy lại nhóm HoanTien (11 test, gồm 2 test unit mới). Node 20 test qua. HTTP thật: trang/API chủ shop 200, staff/customer 403, hoàn tiền âm 400; có 4 trường hợp demo đủ điều kiện. Không chuyển tiền thật, không nhập fixture vào DB chung, test DB rollback.
- [x] Đã soát các file stage: không có application-local.yml, .env, backup, ảnh upload hoặc mẫu token/khóa riêng; staged diff check qua. Nhánh đích future/ngoc, không force push/main/develop. Commit/push, đối chiếu remote và shutdown theo yêu cầu được thực hiện sau kiểm tra này, kết quả báo trong phản hồi cuối.

## Ngọc: giao diện giao hàng cho chủ shop & kiểm tra điều kiện nhận hàng hoàn (15/12/2026)
- [x] Task 1 — Bổ sung `/shop-owner/giao-hang`: tạo fragment `templates/shared/giao-hang.html`, JS dùng chung `static/js/shared/giao-hang-quan-ly.js`, view `templates/shop-owner/delivery/giao-hang.html`, route `GiaoHangDemoController` và mục menu `Giao hàng` trong `layout/admin.html` (`owner-`). Giữ nguyên phân quyền `/staff/**` và quyền API hiện có của `SHOP_OWNER`.
- [x] Task 1 — Kiểm thử: bổ sung test render, menu theo actor và phân quyền route `/shop-owner/giao-hang` vs `/staff/giao-hang` trong `GiaoHangDemoControllerTest`, quyền API `SHOP_OWNER` trong `GiaoHangHoanKhoControllerTest`, cập nhật `giao-hang-ui.test.cjs` dùng `shared/giao-hang-quan-ly.js`.
- [x] Task 2 — Rà soát tích hợp nhận hàng hoàn (`returning → returned`, `return_in`): dừng triển khai code ghi tồn vì chưa có hàm/hợp đồng `return_in` trong `KhoService` (`shared_context.md`, `feat-kho/SPEC.md`) và schema hiện tại (`stock_documents`, `stock_document_lines`, `shipments`) chưa có cấu trúc lưu số lượng thực nhận, đạt, hỏng, chênh lệch và `returned_by`; đã ghi chi tiết phần cần Tấn/Long/nhóm chốt trong `docs/NGOC-DELIVERY-RETURN.md`. Chưa commit/push.

## Ngọc: yêu cầu hoàn kho sau giao thất bại (15/12/2026)
- [x] Backend: thêm `YeuCauHoanKhoRequest`, matcher `POST /api/quan-tri/van-don/*/hoan-kho` (`SHOP_OWNER`, `STAFF`, `WAREHOUSE_STAFF` + CSRF) trong `BaoMatConfig`; `GiaoHangRepository.requestReturn` cập nhật có điều kiện `failed -> returning` theo `lan_giao` snapshot và không có lần giao mở; `GiaoHangService.requestReturn` gửi thông báo `order_status` (`delivery_return_requested`) cho người giao trong cùng `@Transactional`; bổ sung `yeu_cau_hoan_*` trong `SHIPMENT`.
- [x] Frontend: `staff/giao-hang.js` thêm trạng thái/lọc `Chờ hoàn kho` (`returning`), chỉ hiện nút `Yêu cầu hoàn kho` cho `failed`, modal xác nhận có mã vận đơn, người giao, ô lý do có label, chặn rỗng, khóa nút khi gửi và báo lỗi rõ; `field-staff/giao-hang.js` hiện `Chờ hoàn kho`, lý do hoàn và hướng dẫn mang hàng về kho, ẩn nút bắt đầu/kết quả cho `returning`; `giao-hang-chi-tiet.js` hiển thị thời điểm, người yêu cầu và lý do hoàn kho đã escape, giữ lịch sử giao/COD.
- [x] Kiểm thử & tài liệu: thêm `GiaoHangHoanKhoControllerTest`, `GiaoHangHoanKhoServiceTest`, các ca test DB rollback và lỗi thông báo trong `GiaoHangBanGiaoDbTest`, và test JS trong `giao-hang-ui.test.cjs` + `giao-hang-chi-tiet.test.cjs`; cập nhật `docs/api/CRMS-API.md`, `docs/NGOC-DELIVERY-RETURN.md` (gồm hợp đồng bàn giao cho Tấn). Chưa commit/push.

## Ngọc: xác nhận COD thực thu (15/12/2026)
- [x] Thêm cod_thu vào request hoàn tất; server so với tổng đơn từ DB, chặn thiếu/sai tiền và thiếu ảnh trước khi ghi; online/thất bại không thu COD. Kiểm CAS vận đơn để rollback nếu trạng thái đã đổi.
- [x] Form giao thành công hiển thị số phải thu, ô thực thu trống bắt buộc nhập; cập nhật caller/importer theo API mới và giữ nguyên các thay đổi đang ở máy. javac kiểm importer qua, không chạy nhập lại.
- [x] Maven verify BUILD SUCCESS: 182 test Java qua; 11 test JS qua. DB fixture kiểm tiền đúng/sai, gửi trùng, rollback khi bước đổi trạng thái đơn lỗi. API thật trả 400 cho thiếu/âm/sai COD và thiếu ảnh; so sánh trước/sau dữ liệu vận đơn không đổi. Chưa kiểm tra trực quan mobile; chưa commit/push.

## Cập nhật develop và giữ phần Ngọc đang làm (15/12/2026)
- [x] Fast-forward future/ngoc tới develop `76c6d09` (3 commit mới); lưu tạm và khôi phục cả file chưa tracked.
- [x] Gộp thông báo mới với kiểm trạng thái phân công/bàn giao; giữ nút quay lại và các hook đọc thông báo (`data-read-all`, `notificationDetail`). Điều chỉnh unit test cho ThongBaoService mới.
- [x] Maven verify BUILD SUCCESS: 170 test Java qua; 9 test JS giao hàng qua, không còn conflict. Khôi phục đủ 12 file từng chưa tracked; giữ các thay đổi cục bộ chưa commit/push.

## Sửa bàn giao khi phân công đã đổi (15/12/2026)
- [x] Gửi ID người giao và mốc phân công đang hiển thị từ hộp xác nhận; kiểm chúng trong cùng UPDATE bàn giao, lệch trả 409. DTO dùng Instant, so sánh DATETIME UTC và giữ độ chính xác mốc trả từ API.
- [x] Cập nhật mọi caller/test/importer theo hợp đồng mới; kiểm thiếu hoặc sai payload, A đổi B và A đổi B rồi về A; fixture DB rollback. javac biên dịch importer thành công, không chạy nhập dữ liệu.
- [x] Maven verify BUILD SUCCESS: 157 test Java; 9 test JS qua. API thật trả 400 cho thiếu/sai body, 409 cho mốc phân công cũ; vận đơn và mốc bàn giao không thay đổi. git diff --check qua. Chưa commit/push.

## Ngọc: tách xác nhận bàn giao khỏi bắt đầu giao hàng (15/12/2026)
- [x] Backend: thêm `POST /api/quan-tri/van-don/{id}/ban-giao` (`SHOP_OWNER`, `STAFF`, `WAREHOUSE_STAFF` trong `BaoMatConfig`), `UPDATE` có điều kiện `assigned -> handed_over` ghi `handed_over_at = NOW(3)` không ghi đè; sửa `GiaoHangService.start()` chỉ nhận `handed_over` hoặc `failed` có dấu bàn giao hợp lệ, bỏ `markHandedOver()`, kiểm số dòng cập nhật trước khi tạo `delivery_attempt`, giữ `shipped_out -> delivering` trong transaction.
- [x] Frontend: `staff/giao-hang.js` thêm trạng thái `Đã bàn giao`, nút `Xác nhận bàn giao` khi đủ điều kiện có modal xác nhận, khóa nút khi gửi qua `postJson()`, tải lại/báo lỗi; `field-staff/giao-hang.js` hiện `Chờ kho bàn giao` cho `assigned`, nút `Bắt đầu giao` cho `handed_over`, giữ `Giao lại` cho `failed` và ghi kết quả cho `in_transit`; giữ màn chi tiết `giao-hang-chi-tiet.js` và thay đổi nút quay lại đang có.
- [x] Kiểm thử & tài liệu: bổ sung `GiaoHangBanGiaoControllerTest`, `GiaoHangBanGiaoServiceTest` (gồm race 2 luồng và rollback AOP), `GiaoHangBanGiaoDbTest` (fixture + rollback trên DB thật), cập nhật `DonHangLuongTest`, `giao-hang-chi-tiet.test.cjs` và `giao-hang-ui.test.cjs`; cập nhật `docs/api/CRMS-API.md` và `docs/NGOC-DELIVERY-HANDOVER.md`. Chưa commit hoặc push.

## Ngọc: chi tiết vận đơn và lịch sử lần giao (15/12/2026)
- [x] Thêm GET chi tiết cho kho và người giao; kiểm phân công trong SQL trước khi đọc lịch sử/dòng hàng. Tái sử dụng schema và quyền hiện có.
- [x] Thêm Xem chi tiết, giao diện đọc DB với trạng thái tải/rỗng/lỗi và Quay lại danh sách; bảo toàn thay đổi nút quay lại đang ở máy.
- [x] Maven verify BUILD SUCCESS: 140 test Java; 4 test JS qua (escape, URL ảnh, múi giờ, rỗng, lỗi/retry). DB test tạo fixture và rollback. API thật kiểm tra 5 trạng thái vận đơn, sai người/thiếu vận đơn 404, sai quyền kho 403; hai trang HTML nhúng script mới. Không đánh giá trực quan mobile trong lượt này.
- [x] Cập nhật API và docs/NGOC-DELIVERY-DETAIL.md. Chưa commit hoặc push phần mới.

## Bổ sung nút quay lại trên toàn bộ màn hình (14/12/2026)
- [x] Rà soát toàn bộ 57 template và 36 file JS: bổ sung nút/link quay lại cho màn hình xác thực (`dang-nhap`, `dang-ky`, `xac-nhan-otp`), cửa hàng & giỏ/thanh toán (`san-pham`, `san-pham-chi-tiet`, `gio-hang`, `dat-hang-thanh-cong`, `ket-qua-thanh-toan`), khách hàng (`don-hang`, `ho-so`, `diem-thuong`, `kho-voucher`, `thong-bao`, `thong-bao/chi-tiet`, `khieu-nai`, `danh-gia`), nhân viên giao hàng (`field-staff/thong-bao`, nút Hủy trong modal `field-staff/giao-hang.js`), và back-office (`shop-owner/don-hang`, `shop-owner/doanh-thu`, các trang `thong-bao` của admin/shop-owner/staff), kèm xử lý trạng thái lỗi trong `customer/don-hang.js`, `demo/cua-hang.js` và `demo/khieu-nai-danh-gia.js`.
- [x] Kiểm tra: `node --check` 4 file JS sửa, kiểm tra quy ước giao diện (không icon/inline style), bổ sung kiểm tra render MockMvc trong `TrangChuControllerTest`, `DuongDanActorTest`, `XacThucControllerTest`, `GiaoHangDemoControllerTest`; `mvn -o verify -DexcludedGroups=db` qua (117 test, 0 lỗi, 0 bỏ qua). Chưa chạy kiểm tra trực quan trên trình duyệt và chưa chạy nhóm test `db`.

## Sắp xếp header thống nhất (14/12/2026)
- [x] Gộp logo/menu/tìm kiếm/tài khoản vào một hàng desktop; bỏ dải nav xanh đậm, nhấn xanh ở logo/active/giỏ hàng, độ cao 44px; tablet/mobile tách tìm kiếm và menu thu gọn.
- [x] GiaoHangDemoControllerTest và DuongDanActorTest qua; HTTP trang chủ/sản phẩm/đăng nhập/CSS trả 200. Đăng nhập khách và giỏ hàng trả 200, trạng thái tài khoản đúng, nav không trùng. Browser host vẫn không kết nối được nên chưa xác minh trực quan/responsive. Chưa commit/push.

## Hero một ảnh đồng nhất (14/12/2026)
- [x] Thay collage bằng ảnh giỏ trái cây tạo riêng, bố cục xanh nhạt/chữ xanh đậm, CTA xanh; chỉnh responsive trong phạm vi hero.
- [x] GiaoHangDemoControllerTest và DuongDanActorTest qua; git diff --check qua. Homepage/ảnh mới trả HTTP 200, xác nhận CSS mới và không còn collage trong HTML. Chưa kiểm tra trực quan browser do công cụ không kết nối ở lượt trước; chưa commit/push.

## Tăng nhận diện xanh cho homepage (14/12/2026)
- [x] Hero xanh đậm, nav xanh, danh mục/voucher xanh nhạt, footer homepage xanh; chỉnh typography, CTA phụ, focus và khoảng cách, giữ thay đổi FE đang có.
- [x] Maven offline verify (loại nhóm db) qua; HTTP homepage/sản phẩm/đăng nhập/CSS và 3 ảnh hero trả 200, xác nhận CSS/HTML mới đang được phục vụ. Công cụ browser/native không kết nối được nên chưa kiểm tra trực quan desktop/mobile. Chưa commit/push.

## Thiết kế lại giao diện trang chủ & khung khách hàng FreshFruit (14/12/2026)
- [x] Thiết kế lại `templates/layout/customer.html` và `static/css/main.css`: header sáng 2 tầng căn lề `.container` (Logo trái, thanh tìm kiếm 44px thống nhất ở giữa, `Tài khoản` dropdown / `Đăng nhập` + `Giỏ hàng` phải; nav `Trang chủ`, `Sản phẩm`, `Voucher`), footer sáng 4 cột gọn (bỏ link `#`), vùng bấm `>= 44px` trên mobile, `top: 100%` cho menu thu gọn.
- [x] Thiết kế lại `templates/guest/home/index.html` và CSS giới hạn trong `body[data-page="home"]`: Hero sáng gọn với 1 CTA chính `Mua sắm ngay`, danh mục ngang tự cân đối kèm số lượng sản phẩm, lưới sản phẩm 4/3/2 cột đồng đều chiều cao (`4 / 3`, tên tối đa 2 dòng, giá và đơn vị không gãy hàng), khối combo tự ẩn khi trống, khối voucher có đủ trạng thái loading/rỗng/lỗi; bỏ section 3 thẻ thừa ở cuối trang.
- [x] Cập nhật `static/js/shared/ui.js`, `static/js/demo/cua-hang.js`, `static/js/customer/combo-cong-khai.js`, `static/js/customer/voucher-cong-khai.js`, `templates/customer/voucher/kho-voucher.html`: đồng bộ `aria-expanded`, fallback ảnh lỗi qua listener không dùng `onerror=`, sửa lỗi `updateCartBadge()` fetch `/api/gio-hang` trên `/dang-nhap`, giữ trạng thái loading/rỗng/lỗi kèm nút thử lại.
- [x] Kiểm tra: `node --check`, `mvn -o verify -DexcludedGroups=db` (114 test qua), và kiểm tra trình duyệt trực tiếp ở 1440px, 768px, 375px (cả khách chưa đăng nhập và `khach@freshfruit.test`), trang `/san-pham`, `/san-pham/44`, `/gio-hang`, `/dang-nhap`. Chưa commit/push.

## Cải thiện frontend homepage FreshFruit (14/12/2026)
- [x] Cập nhật `templates/guest/home/index.html`: chỉnh thứ tự script vào trong `<body>`, phân cấp hero/danh mục/sản phẩm/combo/voucher rõ ràng, bỏ cam kết chưa xác nhận, thêm trạng thái tải/rỗng/lỗi.
- [x] Cập nhật `templates/layout/customer.html` và `static/css/main.css`: bật thanh tìm kiếm header ở 375px/768px không chồng menu, thêm style giới hạn trong `body[data-page="home"]` cho hero, lưới danh mục, thẻ sản phẩm/combo đồng nhất và responsive 375px/768px/1440px.
- [x] Cập nhật `static/js/demo/cua-hang.js`, `static/js/customer/combo-cong-khai.js`, `static/js/customer/voucher-cong-khai.js`: thêm trạng thái loading/rỗng/lỗi, ảnh fallback có sẵn, nút chữ "Thêm vào giỏ", đồng bộ `money()` và badge giỏ hàng (`cart:changed`), hỗ trợ lưu voucher trực tiếp khi đã đăng nhập.
- [x] Kiểm tra thực tế: `mvn -o verify -DexcludedGroups=db` (114 test qua), `node --check`, và kiểm tra trình duyệt tại `http://localhost:8080` ở 1440px, 768px, 375px (không tràn ngang, không lỗi Console/Network). Chưa có dữ liệu combo mở bán và voucher công khai đang phát trên DB hiện tại nên 2 trạng thái có dữ liệu của khối đó chưa kiểm tra trực tiếp; chưa kiểm tra phiên đã đăng nhập trên trình duyệt. Chưa commit/push theo yêu cầu.

## Tài khoản demo theo yêu cầu Quốc Thái (14/12/2026)
- [x] Bổ sung farm_owner và tài khoản Farm Owner/Field Staff vào seed demo trong transaction; giữ quyền mặc định hiện có.
- [x] mvn verify: 120 test qua; chạy lại TaiKhoanDemoTest sau khi thêm transaction cũng qua. Kiểm role, BCrypt và seed chạy lại không tạo trùng.
- [x] HTTP đăng nhập Farm Owner về /, Field Staff về /field-staff/giao-hang; cả hai bị chặn trang Admin (403). Farm Owner chưa có module quản lý riêng trên nhánh này.

## Chạy thử với Railway (13/12/2026)
- [x] Ghi delivery_staff_id của nhân viên đã xác thực vào lần giao; test kiểm người giao được lưu.
- [x] Sửa INSERT dòng đơn SKU/combo thiếu net_paid_snapshot theo schema; test luồng xác nhận snapshot tiền thực trả.
- [x] Test đặt hàng tạo vùng/khung giờ riêng trong transaction; seed vùng Hà Nội demo idempotent theo DEMO_ACCOUNTS; kiểm tra rollback và chạy lại.
- [x] mvn verify: 119 test qua, 0 lỗi, 0 bỏ qua; HTTP đăng nhập khách và API vùng/khung giờ demo hoạt động. git diff --check qua.
- [x] Cập nhật future/ngoc bằng fast-forward từ origin/develop.
- [x] Bỏ ánh xạ packaging_code không tồn tại trong schema và giá trị gán cố định không được dùng.
- [x] Khởi động với Railway; trang chủ localhost:8080 trả HTTP 200.
- [x] Khắc phục lỗi ban đầu thiếu vùng giao, net_paid_snapshot và delivery_staff_id; không sửa schema/SQL.

Agent cập nhật sau mỗi bước.

## Kế hoạch

- [ ] Duyệt SPEC quản lý tài khoản Admin và amendment OTP; chưa code cho tới khi reviewer duyệt/merge.
- [x] Seed dữ liệu demo idempotent qua service: catalog, kho, vùng/slot Hà Nội và một đơn COD có vận đơn đã phân công; module chưa có backend để trống.
- [x] Demo frontend phần Ngọc theo workbook CRMS dòng 157–173: giao hàng, khiếu nại, đánh giá; tái sử dụng layout và main.css. Dữ liệu localStorage riêng, không API nghiệp vụ hay DB.
- [x] Kiểm tra trình duyệt các trang mới ở 375px/1280px; luồng phân công, bàn giao, bắt đầu giao; cảnh báo COD sai, thiếu ảnh khiếu nại và đánh giá trùng.

- [x] Dựng codebase theo SDD-ADD, cấu hình ponytail.
- [x] Viết quy ước giao diện `docs/ui/STYLE-GUIDE.md`, nạp `main.js` (postJson) trong layout.
- [ ] Mỗi thành viên chạy được `mvn spring-boot:run`, mở được trang chủ.
- [ ] Cả nhóm duyệt `.sdd/constitution.md`, `.sdd/shared_context.md`.
- [ ] Viết spec đầu tiên cho từng feature.
- [x] Viết lại giao diện back-office thành 12 trang tại `/shop-owner/**`, `/staff/**` (nhánh `rewrite-frontend`). Chỉ FE; hợp đồng API đề xuất ở `docs/api/product-inventory.md`.
- [x] Chuyển template về thư mục theo actor, giữ nguyên URL.
- [x] Tách JS demo vào `static/js/demo/` (xóa khi backend xong).
- [ ] Backend cho các API trên, phân quyền Shop Owner / Staff.

## Vướng mắc

- (ghi điều cần người quyết)


## Sửa FE theo luật mới (TanPTH)

- [x] Template: bỏ `style`, `<style>`, `<script>` nội tuyến, `on...`; icon; popup nhiều giao dịch.
- [x] JS: không sinh `style=`/`onclick=`; comment giải thích luồng.
- [x] Đổi đường dẫn API back-office theo `docs/api/CRMS-API.md`.
- Giữ nguyên URL trang và màn `admin/`; không đổi backend, database.
- [ ] Chốt API chưa có trong CRMS-API.md: gia, phieu-nhat, phieu-mua/dong, lo/{id}/tem; xem trong trình duyệt các màn /staff, /shop-owner (cần đăng nhập) và bề rộng 375px.

## Chia màn theo actor (TanPTH)

- [x] admin: tài khoản, khách hàng, cấu hình. shop-owner: tổng quan, duyệt đơn, ngoại lệ, khiếu nại, đánh giá, voucher, doanh thu. staff: giao hàng. field-staff: /field-staff/giao-hang.
- [x] Đã xóa admin/san-pham.html, danh-muc.html, kho.html, route và JS demo tương ứng.

## Đăng nhập, đăng ký (làm theo yêu cầu trực tiếp, chưa có SPEC; package `auth` của Hiếu)

- [x] Form đăng nhập / đăng ký / đăng xuất nối DB (`users`, `roles`, `user_roles`), không đổi schema.
- [x] Cả web phải đăng nhập; phân quyền URL theo vai trò.
- [x] Tài khoản mẫu do app tạo khi khởi động (`freshfruit.demo-accounts`).

## OTP đăng ký Customer (TanPTH)

- [x] Viết SPEC nháp .sdd/specs/feat-auth-otp/SPEC.md.
- [x] Trả lời câu hỏi mở, Hiếu duyệt SPEC.
- [x] PLAN, TASKS.
- [x] Duyệt PLAN, code (mvn verify qua).
- [ ] Cấu hình SMTP, thử gửi mail thật; /ponytail-review branch.

## Tách thông báo theo actor (TanPTH, package `notification` của Hiếu)

- [x] Trang riêng `/admin|/shop-owner|/staff|/field-staff/thong-bao`, dữ liệu mẫu; link menu theo khu vực đang xem.

## Backend nghiệp vụ, trừ khuyến mãi / voucher / combo (TanPTH, làm theo yêu cầu trực tiếp, chưa có SPEC)

- [x] 1. Danh mục, sản phẩm, ảnh, biến thể, giá, nhà cung cấp (package `catalog`) + dữ liệu mẫu.
- [ ] 2. Phiếu mua, lô, kho, phiếu kho (`inventory`) + màn staff, shop-owner.
- [ ] 3. Cửa hàng công khai, giỏ, checkout, đơn hàng; nối màn khách (đang chạy localStorage).
- [ ] 4. Duyệt đơn, xuất kho, vận đơn, giao hàng.
- [ ] 5. Khiếu nại, đánh giá, thông báo.
- [ ] 6. Tài khoản, địa chỉ, cấu hình, báo cáo.
- [ ] 7. Thanh toán VNPay (cần khóa sandbox).
- [ ] 8. Mùa vụ, canh tác, thu hoạch, truy xuất (chưa có màn hình).

## Bỏ dữ liệu demo sản phẩm, cửa hàng đọc DB (TanPTH, theo yêu cầu trực tiếp)

- [x] `GET /api/san-pham` công khai; trang chủ, danh sách, chi tiết, giỏ đọc từ DB.
- [x] Xóa `util/DemoCatalog`; giữ lại việc tạo loại cây mặc định.
- [x] Bỏ `PRODUCTS`, `CATEGORIES` viết cứng trong `demo/cua-hang.js`.
- [x] Ghi SQL dọn dữ liệu mẫu vào `plans/reports/`, người dùng tự chạy.
- Chưa làm: tồn kho khả dụng, chọn biến thể ở trang chi tiết (làm cùng bước kho).

## Làm sạch dữ liệu giả để test luồng (TanPTH, theo yêu cầu trực tiếp)

- [x] Bỏ dữ liệu mẫu trong JS và template; ngừng bán sản phẩm mẫu, ẩn danh mục (không xóa DB).
- [ ] Người dùng chạy SQL trong `plans/reports/cleanup-261212-0012-sample-catalog-report.md` nếu muốn xóa hẳn.

## Kho: phiếu mua, lô, tồn, phiếu kho (TanPTH, bước 2, theo yêu cầu trực tiếp, chưa có SPEC)

- [x] Phiếu mua: danh sách, chi tiết, lập phiếu, kiểm chất lượng từng dòng (lô sinh khi kiểm).
- [x] Lô: danh sách, chi tiết, giá nhập.
- [x] Tồn kho, tổng quan; phiếu kho: đóng gói, hao hụt, hủy, điều chỉnh; danh sách, chi tiết.
- Để bước 4: xuất kho, hoàn hàng (cần đơn hàng thật). Không làm: ảnh QR (cần thêm thư viện), khóa lô hết hạn tự động.

## Luồng khách -> kho -> giao hàng (TanPTH, bước 3 và 4)

- [x] Địa chỉ, vùng giao, khung giờ: DiaChiController/Service/Repository.
- [x] Giỏ hàng lưu DB: GioHangController/Service/Repository, customer/gio-hang.js.
- [x] Đặt đơn từ giỏ, giữ tồn theo lô, hủy, duyệt, từ chối, xác nhận đã nhận: DonHangController/Service/Repository, customer/thanh-toan.js, customer/don-hang.js, shop-owner/don-hang.js.
- [x] Xuất kho quét QR, vận đơn, phân công, giao, giao lại: XuatKhoService, GiaoHangService, staff/xuat-kho.js, staff/giao-hang.js, field-staff/giao-hang.js.
- [x] Test luồng DB thật: DonHangLuongTest.
- [ ] Thanh toán online VNPay (cần khóa sandbox), hoàn hàng nhập kho, hết hạn giữ hàng tự hủy, tự hoàn tất sau giao.
- [ ] Khiếu nại, đánh giá, thông báo, tài khoản, cấu hình bán hàng, báo cáo: còn dùng JS mẫu.

## Khuyến mãi, voucher, điểm, combo, chiến dịch (TanPTH, theo yêu cầu trực tiếp, chưa có SPEC)

- [x] Đợt 1 - Tài khoản Admin: lời mời đặt mật khẩu qua OTP, khóa/mở, đổi quyền, tạo Shop Owner, thu hồi phiên; màn dmin/account/tai-khoan.html + static/js/admin/tai-khoan.js.
- [x] Đợt 2 - Khách: kho voucher, điểm thưởng, tính lại tiền ở thanh toán (voucher + điểm), lịch sử mua gồm đơn guest; voucher công khai cho khách chưa đăng nhập ở trang sản phẩm.
- [x] Đợt 3 - Shop: VoucherShopService/Controller + shop-owner/voucher/khuyen-mai.html + shop-owner/khuyen-mai.js; lọc theo trạng thái tính theo giờ, sửa có điều kiện, đổi trạng thái, thống kê da_luu/da_dung/con_lai/tong_giam, cấp voucher bồi thường (SL 1 + ghi customer_vouchers).
- [x] Đợt 4 - Quy tắc điểm (CauHinhDiemService/Controller, màn dmin/config/cau-hinh-diem.html), combo (ComboService/Controller, màn shop-owner/catalog/combo.html), chiến dịch (ChienDichService/Controller, màn shop-owner/catalog/chien-dich.html). Combo đã có đơn thì chặn đổi thành phần, buộc ngừng bán và tạo bản mới.
- [x] Test: VoucherShopServiceTest (12), ComboServiceTest (7), ChienDichServiceTest (6), CauHinhDiemServiceTest (1), QuyenApiKhuyenMaiTest (8).
- [x] Đợt 5 - `mvn -o verify -DexcludedGroups=db` qua (97 test); rà mock/inline style trên các màn khuyến mãi, bổ sung mô tả docs/api cho endpoint thiếu (`/api/quan-tri/vai-tro`).
- [ ] Còn lại (thủ công): `/ponytail-review branch` trước khi mở PR - môi trường này không có lệnh ponytail chạy được.

## Sửa lỗi tải Voucher/Combo/Chiến dịch (13/12/2026)
- [x] `VoucherRepository`, `ComboRepository`, `ChienDichRepository`: thêm dấu cách khi nối `COT` vào `SELECT`/`FROM`.
- [x] `VoucherRepository`: bỏ cột `recipient_user_id` (DB hiện tại không có), dùng `customer_vouchers` để xác định voucher riêng và người nhận.
- [x] Thêm `DanhSachBanHangRepositoryTest` (tag db) chạy 3 câu SELECT thật; đã pass với DB local.
- [x] Verify full (`mvn -o verify -DexcludedGroups=db`, 102 test) và test DB riêng đã qua; API voucher/combo/chien-dich sau restart trả 200 (combo có dữ liệu), hết lỗi "Dữ liệu không được chấp nhận".

## Sửa mua combo, dùng voucher và chuyển cấu hình điểm (13/12/2026)
- [x] Voucher: `VoucherRepository.khoCuaKhach` sửa lỗi truyền 4 tham số cho 3 `?` (409 khi mở kho/checkout); `apDungDuoc` cho phép voucher công khai đã lưu dùng được dù có nhiều khách cùng lưu.
- [x] Combo: thêm `POST /api/gio-hang/dong/combo`, đọc dòng combo trong giỏ, `DonHangService` ghi `order_items.combo_id` và giữ tồn theo từng thành phần `combo_items`.
- [x] `DonHangRepository`: bỏ cột `net_paid_snapshot` không tồn tại trong DB hiện tại; tính tiền thực trả từ `quantity * unit_price_snapshot - discount_snapshot`.
- [x] Cấu hình điểm chuyển từ Admin sang Shop Owner: route `/shop-owner/cau-hinh-diem`, JS/template mới, nav shop-owner, bỏ khỏi `ADMIN_ACCOUNT_APIS`; test quyền cập nhật.
- [x] Verify: `mvn -o test -DexcludedGroups=db` qua; live test voucher wallet 200, thêm combo 200, đặt đơn COD có voucher + 2 combo thành công (đơn #6 giảm 26.000đ), `/shop-owner/cau-hinh-diem` 200, `/admin/cau-hinh-diem` 403.
- [ ] `/ponytail-review branch` trước PR (chưa có lệnh trong môi trường này).

## Hiển thị combo và luồng lấy voucher cho khách (13/12/2026)
- [x] `ComboRepository.dangBan`, `ComboService.dangBan`, `ComboKhachController`: API công khai `/api/combo/cong-khai` chỉ trả combo `active` có ít nhất một thành phần.
- [x] `templates/guest/product/san-pham.html` + `static/js/customer/combo-cong-khai.js`: khối "Combo đang mở bán" gọi API mới, tự ẩn khi không có dữ liệu; chưa có nút mua combo.
- [x] `BaoMatConfig`, `docs/api/CRMS-API.md`: thêm endpoint công khai; giải thích khách lưu voucher qua `/api/voucher/{id}/luu` và checkout chọn mã.
- [x] Restart app, test `/api/combo/cong-khai` trả đúng combo `combo nuoc1` đang `active`, `/san-pham` nhúng script mới; `mvn -o test -DexcludedGroups=db` qua.
- [x] Thêm khối combo + voucher công khai vào `templates/guest/home/index.html`; restart app để nạp template.
- [x] Tạo voucher công khai mẫu `CHAO2026` (giảm 10%, trần 30.000đ, đơn tối thiểu 100.000đ, hạn 31/12/2026) qua `POST /api/quan-tri/voucher`.
- [x] Browser QA: `/` và `/san-pham` đều render `combo nuoc1` và `CHAO2026`, không có console error / failed request. Ảnh QA tạm đã xóa.
- [ ] `/ponytail-review branch` trước PR (chưa có lệnh trong môi trường này).

## Sửa luồng gửi mail lời mời (13/12/2026)
- [x] `OtpService.newCode` chỉ thu hồi mã cũ sau khi xác nhận có mã mới, tránh mất OTP khi SMTP báo lỗi.
- [x] `TaiKhoanQuanTriServiceTest`, `XacThucControllerTest`: bổ sung/sửa test SMTP trả lỗi và hành vi chờ 60 giây; 21/21 test tập trung qua.
- [x] `static/js/admin/tai-khoan.js`: thay toast tự mất bằng modal rõ "chưa gửi được email / kiểm tra SMTP / thử lại sau 60 giây".
- [x] Cấu hình SMTP thật qua biến môi trường `MAIL_USERNAME`, `MAIL_PASSWORD`; đã thử gửi OTP thành công.

## Sửa nút thanh toán khi giỏ có combo (13/12/2026)
- [x] Nguyên nhân: `GioHangRepository.items()` lấy `ton_kha_dung` bằng tồn của `v.id`, nhưng dòng combo có `v.id = NULL` nên luôn ra 0; JS hiểu `so_luong > ton_kha_dung` và disable nút "Tiến hành thanh toán".
- [x] Sửa repository tính tồn combo = MIN(FLOOR(tồn từng thành phần / số lượng trong combo)) và vẫn trả 0 nếu combo ngừng bán/hết thành phần.
- [x] Sửa JS giỏ: phân biệt combo/dòng sản phẩm khi hiện cảnh báo; combo hết thành phần thì báo xóa, không disable vô lý; đồng bộ nút "Cập nhật giá mới".
- [x] Unit test (`mvn -o clean test -DexcludedGroups=db`) qua.
- [ ] DB test `GioHangRepositoryTest` chưa chạy được trong môi trường này: MySQL local từ chối credentials mặc định; cần chạy lại trên máy có `application-local.yml` đúng.

## Đổi luồng mời Admin sang gửi mật khẩu (13/12/2026)
- [x] `XacThucService`, `NguoiDungRepository`: tạo tài khoản `active` với mật khẩu ngẫu nhiên lưu BCrypt; gửi lại cũng sinh mật khẩu mới. Không ghi `auth_tokens` cho luồng này.
- [x] `OtpService`: bỏ `otp_reset`/`consumeInvitationCode`; giữ nguyên OTP đăng ký.
- [x] Xóa `MatKhauController`, `DatMatKhauRequest`, template `/dat-mat-khau`; bỏ matcher tương ứng trong `BaoMatConfig`.
- [x] `TaiKhoanQuanTriService`, JS Admin, docs/spec/shared_context: email chứa mật khẩu, giao diện "Gửi lại mật khẩu"; không trả mật khẩu ra JSON.
- [x] Chạy `mvn -o verify -DexcludedGroups=db` qua (101 test); thử tạo tài khoản thật qua API Admin trả 201/`active`/`daGuiLoiMoi=true`, gửi lại mật khẩu trả 200 và log không có lỗi SMTP.

## Giới hạn sử dụng voucher theo khách (13/12/2026)
- [x] Thêm giới hạn số lần mỗi khách dùng cùng một voucher tại form tạo voucher; mặc định 1.
- [x] Lưu cấu hình theo voucher trong `app_settings` (không đổi schema/SQL), kiểm tra ở checkout và khóa voucher khi đặt đơn để chặn vượt giới hạn đồng thời.
- [x] Cập nhật hợp đồng API/tài liệu và thêm test tạo voucher, lượt dùng vượt ngưỡng, khóa voucher.
- [ ] Chạy test Maven; môi trường hiện không có lệnh `mvn` và VS Code không có test controller Java.

## Chủ shop điều chỉnh điểm thành viên (13/12/2026)
- [x] Thêm tìm khách hàng và form cộng/trừ điểm trên màn quy tắc điểm; không cho số dư âm.
- [x] Ghi giao dịch `adjust` bất biến, khóa số dư để đồng bộ với checkout.
- [x] Thêm API chỉ dành cho Shop Owner, cập nhật thống kê điểm và test quyền/nghiệp vụ; không sửa schema/SQL.
- [x] Kiểm tra: `mvn -o verify -DexcludedGroups=db` qua (114 test); `node --check` và `git diff --check` qua.

## Tối ưu tốc độ danh sách sản phẩm công khai (14/12/2026)
- [x] Đưa lọc sản phẩm đang bán/danh mục hiển thị xuống DB; gom truy vấn biến thể, giá hiện hành, ảnh theo danh sách ID để tránh N+1 qua DB từ xa.
- [x] Kiểm tra giữ nguyên giá, SKU, ảnh đại diện: test `QuyTacDanhMucTest` (3/3) qua; API trả 35 sản phẩm trong 0,6–1,1 giây qua 4 lần đo (trước đó 6,4–18,4 giây). Homepage và ảnh WebP trả 200.
- [x] Tối ưu truy vấn catalog từ N+1 sang 3 lượt lấy theo lô sau danh sách sản phẩm; ảnh hero chuyển PNG 2,51 MB sang WebP 189 KB (~92% nhỏ hơn).
- [x] Nới chiều rộng container desktop từ 1200 lên 1440 px để giảm khoảng trống hai lề trên màn hình lớn; giữ nguyên padding và breakpoint nhỏ.

## Dữ liệu demo liên kết toàn bộ module (14/12/2026)
- [x] Kiểm tra schema/trigger thật; nhập 1.084 bản ghi mới trên 40 bảng có tiền tố DEMO; không đổi schema hoặc xóa dữ liệu hiện có.
- [x] Importer thủ công `tools/demo/DuLieuDemo.java` + `Import-Demo.ps1`: hai transaction, hai marker chống trùng; 43 đơn, 28 vận đơn, 38 lô, 9 voucher, 4 combo, trang trại và hậu mãi.
- [x] Assert số lượng/snapshot tiền và tồn kho; xác minh 53 bảng trước/sau, không có tồn âm; đăng nhập 5 tài khoản và 14 lượt gọi API dữ liệu trả 200; hai lần chạy lại đều bỏ qua. Hướng dẫn tại `docs/DEMO-DATA.md`.
- [x] Ghi giới hạn: khiếu nại/đánh giá dùng localStorage, một số màn trang trại và thanh toán online chưa nối đầy đủ nên dữ liệu DB chưa hiện hết trên UI. Đã chạy importer thật, assertion DB, kiểm tra cú pháp PowerShell và API.

## Kiểm tra trước khi đẩy future/ngoc (14/12/2026)
- [x] Sửa test giỏ combo dùng nhầm `users.user_id` thành `users.id`; transaction test rollback sau khi kiểm tra.
- [x] `mvn -o verify`: BUILD SUCCESS, 121 test qua, không lỗi; đóng gói JAR thành công. `node --check` cho 4 file JS thay đổi và `git diff --check` qua.
- [x] Chỉ đưa source, ảnh WebP và tài liệu/công cụ demo vào commit; file cấu hình kết nối riêng được Git bỏ qua. Nhánh remote cùng điểm gốc, không cần merge.

## Lọc sản phẩm theo mùa (14/12/2026)
- [x] `demo/cua-hang.js`: đọc `mua` từ API, lọc sản phẩm nổi bật theo mùa hiện tại và bật bộ lọc `#shopSeason`; giữ nguyên các luồng khác.

## Gộp develop vào future/ngoc để xử lý PR #17 (14/12/2026)
- [x] Giữ giao diện mới, tải lại khi lỗi, ảnh thay thế và bộ lọc mùa từ develop; danh sách nổi bật lấy tối đa 8 sản phẩm theo mùa, thiếu thì dùng danh sách đang bán.
- [x] API trả thêm `mua`; fetch mùa cùng truy vấn sản phẩm để giữ tốc độ truy vấn theo lô, không phát sinh một truy vấn cho mỗi sản phẩm.
- [x] `mvn -o verify`: BUILD SUCCESS, 121 test qua; API trả 35 sản phẩm đều có mùa (~1,3 giây). Kiểm tra JS: lọc sản phẩm theo mùa và fallback khi không có sản phẩm đúng mùa qua; `node --check` và `git diff --check` qua.

## Gộp origin/develop vào Hieu (14/12/2026)
- [x] Giữ API danh sách theo lô từ develop và route chi tiết sản phẩm Hiếu; ghép UI tải lại khi lỗi với mapping dữ liệu mùa vụ.
- [x] Gộp test tối ưu danh sách và kiểm tra sản phẩm ẩn; rà conflict và route.

## Ngọc: hẹn giao lại (15/12/2026)
- [x] API/DTO hẹn giờ tương lai, CAS trạng thái và số lần giao; lưu lý do qua thông báo trong cùng transaction, giữ nguyên lần giao cũ.
- [x] Kho có form hẹn; người giao thấy giờ Việt Nam, chờ đến lịch; chi tiết có lịch sử hẹn.
- [x] `mvn -o verify`: BUILD SUCCESS, 186 test qua; Node 14 test giao hàng qua. Kiểm tra quyền/CSRF, ngày, hẹn trùng/snapshot cũ, bắt đầu đúng giờ, giữ lịch sử/COD và rollback nếu thông báo lỗi. Hợp đồng: `docs/NGOC-DELIVERY-RESCHEDULE.md`.
- [x] API thật trên localhost: kho/người giao 200, giờ quá khứ 400 và chi tiết trước/sau không đổi. Hai vận đơn demo thất bại có mốc bàn giao hợp lệ. Chưa commit/push, chưa kiểm tra trực quan trên mobile.

## Tấn nhờ bổ sung hợp đồng/chứng từ DB (15/12/2026)
- [x] DB Railway 9.7.4, sao lưu JSON + SHOW CREATE TABLE hai bảng trước DDL vào thư mục riêng ngoài Git. Người dùng đã yêu cầu rõ thay schema với 5 cột nullable, HTTPS và thứ tự ngày hợp đồng.
- [x] Đã áp dụng hai ALTER TABLE, đủ 5 cột và 3 CHECK. Tool/SQL tại tools/db; giữ note, chỉ sao chép link đầu vào document_url trống, xuất link dư/lỗi riêng. DB hiện có 3 NCC/37 phiếu, không có link trong note nên sao chép 0, xử lý tay 0; dữ liệu cũ giữ nguyên, 5 trường mới đều NULL.
- [x] CHECK HTTPS/ngày/NULL và backfill nhiều link/không ghi đè/link HTTP chạy trên transaction rollback, so sánh toàn bộ hai bảng trước/sau giống nhau. Apply lần hai: 0 ALTER, 0 link; self-test parser và PowerShell qua; `mvn -o verify` BUILD SUCCESS 186 test. Tài liệu: docs/TAN-SUPPLIER-DOCUMENTS.md. Phạm vi DB, chưa thêm form/API nhập các trường này; chưa commit/push.
