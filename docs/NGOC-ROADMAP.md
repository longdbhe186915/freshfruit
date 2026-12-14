# Lộ trình phần Ngọc — giao hàng, khiếu nại, đánh giá

Đối chiếu ngày 14/12/2026 trên `future/ngoc`, commit `080efdd`, với workbook
`SWP_Group6_ProjectTracking_DB_Simplified.xlsx`, sheet nghiệp vụ dòng 157–173.
Đây là đánh giá tĩnh code hiện tại, không phải kết quả kiểm thử lại toàn bộ nghiệp vụ.
Không coi API được liệt kê trong tài liệu là API đã triển khai.

## 1. Hiện trạng 17 chức năng

| Dòng | Chức năng | Hiện trạng và việc thiếu |
|---|---|---|
| 157 | Tiếp nhận và tạo vận đơn | Đã tạo tự động khi xuất kho. Chưa có bước kiểm tra/tiếp nhận riêng theo workbook; chốt dùng tự động hay thủ công, kiểm tra chống tạo trùng khi gọi đồng thời. |
| 158 | Phân công | Có API và giao diện; thiếu lọc vùng/khung giờ, phân công lại sau giao thất bại kèm bàn giao mới. Quyền Admin trong workbook chưa khớp security hiện tại. |
| 159 | Bàn giao | Chưa có hành động riêng. `markHandedOver` đang được gọi lúc bắt đầu giao; chưa có bước `handed_over` trên UI/API. |
| 160 | Tiến trình | Có danh sách được giao, bắt đầu giao và tạo lần giao. Thiếu API/UI chi tiết vận đơn, lịch sử lần giao; cần xác minh timeline đơn trên schema Railway. |
| 161 | Thành công, ảnh, COD | Có upload ảnh và đồng bộ trạng thái/tiền. Server tự lấy tổng tiền làm COD; thiếu ô xác nhận số tiền thực thu và kiểm số tiền người giao nhập. |
| 162 | Thất bại, giao lại, hoàn kho | Có ghi thất bại và bắt đầu lại. Thiếu lịch hẹn giao lại do Shop quyết định, yêu cầu hoàn, phối hợp xác nhận hàng đạt/lô/SKU với Tấn và kết thúc đơn với Long. |
| 163 | Tạo khiếu nại | UI localStorage; chưa có Controller/Service/Repository nghiệp vụ. |
| 164 | Theo dõi khiếu nại | UI localStorage; chưa đọc DB, chưa kiểm sở hữu trên server. |
| 165 | Bổ sung/rút khiếu nại | Demo; chưa có giao dịch và event thật. |
| 166 | Tiếp nhận/xử lý | Demo; thiếu API, chuyển trạng thái, kiểm quyền Shop/Admin và kiểm phạm vi shop. |
| 167 | Giải quyết/bồi thường | Demo. Khánh đã có `VoucherShopService.capBoiThuong`, nhưng chưa được nối với khiếu nại. |
| 168 | Thống kê/báo cáo | Thống kê từ dữ liệu trình duyệt; chưa có truy vấn và xuất dữ liệu DB. |
| 169 | Viết đánh giá | Demo; chưa kiểm server: đơn completed, hàng mua lẻ, sở hữu, chống trùng. |
| 170 | Sửa/xóa đánh giá | Demo; chưa có API kiểm chủ sở hữu, hạn sửa/xóa và xóa mềm. |
| 171 | Đánh giá công khai | Demo; chưa truy vấn DB, phân trang, tính điểm và lọc dữ liệu ẩn/xóa. |
| 172 | Shop phản hồi | Demo; chưa lưu DB và chặn trả lời trùng. |
| 173 | Admin kiểm duyệt | Demo trong khu Shop Owner; thiếu màn/quyền Admin, lý do và người kiểm duyệt. |

## 2. Các quyết định phải chốt trước khi code

- Workbook là cơ sở đề xuất; nhóm cần duyệt các điểm khác với spec/code đang có.
- Workbook yêu cầu không blacklist COD, không điểm phạt. `.sdd/constraints/business.md`
  còn quy tắc chặn COD sau 3 lần thất bại; không giao agent triển khai quy tắc cũ này.
- Bàn giao là một hành động riêng trước bắt đầu giao. Chốt ai xác nhận, quyền nào được gọi,
  và cách lưu bàn giao mới khi giao lại; không tự thêm bảng/cột.
- Admin được thao tác những bước nào? Hiện nhiều API GET quản trị chỉ cho Shop/Staff,
  API ghi chủ yếu chỉ Shop Owner. Chốt quyền cụ thể từng endpoint, không mở toàn bộ `/api/quan-tri/**` cho mọi role.
- Hạn khiếu nại: cấu hình mặc định 24 giờ tính từ delivered; đánh giá sau completed.
  Quy tắc sửa/xóa trong 7 ngày trong workbook còn ghi là đề xuất; chốt trước khi code.
- Chống trùng đánh giá: workbook nói mỗi sản phẩm trong một đơn, DB UNIQUE theo order_item_id;
  cần chốt cách xử lý một sản phẩm có nhiều dòng/SKU trong cùng đơn.
- Hoàn tiền là xác nhận giao dịch ngoài hệ thống có chứng từ; không xây cổng chuyển tiền.
- Đối chiếu SQL thực tế trước khi sửa timeline: shared_context còn nói complaint_items.is_open,
  trong tài liệu schema hiện tại là blocks_new_claim; không suy diễn hai cột có cùng nghĩa.

## 3. Thứ tự triển khai

### Giai đoạn 0 — Chốt phạm vi và hợp đồng

1. Đọc AGENTS.md, constitution, shared_context, business, docs/DB/database.md,
   STYLE-GUIDE, workbook và code các feature liên quan.
2. Viết spec cho phần giao hàng bổ sung, khiếu nại và đánh giá; ghi rõ quyền,
   trạng thái đầu/cuối, điều kiện, lỗi và giao dịch. Không tự sửa spec đã duyệt.
3. Thống nhất một bộ API vì workbook, CRMS-API.md và Controller hiện có khác đường dẫn/method.
   Cập nhật hợp đồng API trước khi triển khai; giữ tương thích các màn đang gọi API.
4. Viết PLAN.md/TASKS.md theo từng feature, ghi file tác động và test bắt buộc.
5. Nhóm duyệt spec và kế hoạch trước bước code, theo AGENTS.md.

Đầu ra: spec + bảng trạng thái + ma trận quyền + hợp đồng tích hợp đã duyệt.

### Giai đoạn 1 — Hoàn thiện giao hàng cốt lõi

1. Bổ sung lọc theo vùng/ngày/khung giờ/trạng thái và chi tiết vận đơn/lịch sử lần giao.
2. Tách xác nhận bàn giao khỏi bắt đầu giao; giữ một lần xác nhận theo quy tắc đã duyệt.
3. Bổ sung xác nhận COD thực thu; kiểm số tiền đúng tổng đơn trên server.
4. Bổ sung API hẹn giao lại, phân công/bàn giao mới theo trạng thái hợp lệ.
5. Kiểm tra mọi thay đổi có điều kiện/khóa phù hợp, trả 409 khi có thao tác đồng thời.
6. Giữ UI hiện có, dùng main.css/layout và postJson; không thiết kế lại.

Tác động chính: GiaoHangController/Service/Repository, XuatKhoService,
HoanTatGiaoRequest, staff/giao-hang.js, field-staff/giao-hang.js, các template tương ứng.

Test: sai quyền/sai người giao, bắt đầu khi chưa bàn giao, bàn giao trùng,
hai lần start/finish đồng thời, thiếu ảnh, COD sai, giao lại sau thất bại,
vận đơn duy nhất cho mỗi đơn, lịch sử không mất sau tải lại/đổi máy.

### Giai đoạn 2 — Khiếu nại từ khách tới cửa hàng

1. Tạo KhieuNaiController, KhieuNaiService, KhieuNaiRepository và DTO theo tầng hiện tại.
2. Tạo header/items/event trong cùng transaction trên các bảng có sẵn.
3. Kiểm đơn của khách, trạng thái delivered/completed, cửa sổ 24h theo cấu hình,
   dòng hàng thuộc đơn, số lượng, lý do hợp lệ; yêu cầu ảnh cho damaged/spoiled.
4. Kiểm chống trùng đang mở/đã bồi thường và xử lý hai yêu cầu tạo đồng thời.
5. Làm danh sách/chi tiết của tôi; bổ sung thông tin và rút theo trạng thái được duyệt.
6. Shop/Admin tiếp nhận, yêu cầu bổ sung, trả lời và xem truy vết đơn/dòng hàng/lô.
7. Thay localStorage trên màn khiếu nại bằng API thật, dùng tài khoản đăng nhập.

Test: đơn của người khác, đúng biên 24h, thiếu ảnh, quá số lượng,
hai request trùng, chuyển trạng thái sai, ghi event thất bại rollback toàn bộ.

### Giai đoạn 3 — Bồi thường và báo cáo

1. Chốt hợp đồng gọi service voucher với Khánh; tái sử dụng capBoiThuong sau khi thống nhất
   phạm vi transaction, khóa, mã chống trùng và giá trị trả về.
2. Tính trần bồi thường từ net_paid_snapshot theo số lượng khiếu nại,
   kiểm kiểu tiền và quy tắc làm tròn của nhóm.
3. Hoàn tiền ngoài hệ thống: lưu số tiền, người xử lý, thời điểm, chứng từ.
4. Chỉ resolved khi bồi thường thực sự được xác nhận; lỗi không tạo voucher/hoàn tiền lần hai.
5. Báo cáo DB theo ngày/trạng thái/nguyên nhân/sản phẩm; xuất CSV theo đúng quyền Admin.

Test: vượt trần, voucher sai người, request giải quyết lặp/đồng thời,
thiếu chứng từ, bồi thường lỗi không chuyển resolved, truy vấn báo cáo không lẫn shop.

### Giai đoạn 4 — Đánh giá thật trên DB

1. Tạo DanhGiaController/Service/Repository và DTO.
2. Customer viết đánh giá cho đơn completed, đúng chủ sở hữu, chỉ hàng mua lẻ;
   1–5 sao, giới hạn nội dung/ảnh, chống trùng theo quy tắc đã chốt.
3. Sửa/xóa mềm đúng chủ và trong hạn cấu hình đã duyệt; không đổi tác giả/dòng đơn.
4. GET công khai: phân trang, lọc sao/ảnh, tổng số và điểm trung bình;
   loại đánh giá ẩn/xóa mềm và dòng phản hồi khỏi phép tính điểm.
5. Shop phản hồi tối đa một lần/đánh giá; Admin ẩn với lý do và lưu người thực hiện.
6. Nối các màn customer/shop-owner, bổ sung màn Admin theo style hiện tại;
   thay phần review demo trên trang chi tiết sản phẩm bằng API thật.

Test: chưa completed, đơn người khác, combo, sao ngoài khoảng,
đánh giá trùng đồng thời, quá hạn, sửa/xóa của người khác,
phản hồi trùng, Shop tự kiểm duyệt trái quyền, điểm công khai sau ẩn/xóa.

### Giai đoạn 5 — Hoàn kho và phối hợp nhóm

- Ngọc: yêu cầu returning, lịch sử vận đơn, hiển thị kết quả returned.
- Tấn: kiểm số lượng/chất lượng, return_in đúng lô/SKU và không vượt lượng đã xuất.
- Long: kết thúc đơn giao thất bại và xử lý quyền lợi/hoàn tiền ngoài hệ thống;
  chặn job tự hoàn tất khi có khiếu nại mở theo schema thực tế.
- Hiếu: gửi thông báo qua service khi được thống nhất, không tự xây lại module thông báo.
- Khánh: voucher bồi thường và kết quả cấp voucher không trùng.

Không đánh dấu hoàn kho xong chỉ vì đã đổi trạng thái vận đơn.
Test tích hợp phải xác nhận tồn kho chỉ tăng đúng lượng hàng đạt thực nhận và đúng một lần.

### Giai đoạn 6 — Nghiệm thu và giao code

- Test tạo dữ liệu trong transaction và tự rollback; không phụ thuộc dữ liệu có sẵn của nhóm.
- Unit test quy tắc, MockMvc quyền/CSRF, DB test giao dịch/đồng thời và luồng liên feature.
- Chạy mvn verify; kiểm tra UI trên ít nhất 2 phiên đăng nhập/trình duyệt để chứng minh DB chung.
- Demo: giao thành công → completed → đánh giá → phản hồi/ẩn; nhánh khác khiếu nại → bổ sung → bồi thường;
  nhánh giao thất bại → hẹn lại hoặc yêu cầu hoàn → kho nhận → Long kết thúc đơn.
- Kiểm upload ảnh, lỗi API, trạng thái rỗng/loading, giữ style chung và kiểm mật khẩu không vào Git.
- Cập nhật plan.md, tài liệu API, báo cáo test; review theo ponytail trước PR.

## 4. Prompt mở đầu cho agent

> Đọc AGENTS.md và docs/NGOC-ROADMAP.md. Làm Giai đoạn 0 cho phần Ngọc:
> đối chiếu workbook dòng 157–173 với code, schema và docs/api/CRMS-API.md;
> lập ma trận chức năng/quyền/trạng thái, danh sách mâu thuẫn cần nhóm chốt.
> Soạn spec, PLAN.md và TASKS.md cho phần giao hàng bổ sung, khiếu nại, đánh giá;
> dừng ở bước review tài liệu trước khi code theo quy trình repo.
> Tái sử dụng layout/main.css/postJson và service đã có.
> Không đọc/in application-local.yml, không đổi SQL/schema, không tự thêm blacklist COD,
> không tự mở rộng quyền hoặc sửa spec/shared_context đã duyệt.

Sau khi tài liệu được duyệt: mỗi lượt agent làm một task nhỏ gồm backend + frontend liên quan
+ test + tài liệu; chạy kiểm tra rồi báo diff và kết quả trước task tiếp theo.
