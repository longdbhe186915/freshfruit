# API dự án CRMS

Thời gian đơn hàng: `ngay_dat` và `lich_su[].thoi_diem` là ISO UTC có `Z`; giao diện đổi sang `Asia/Ho_Chi_Minh`. `ngay_giao` vẫn là ngày lịch, không cộng giờ.

Cập nhật 15/12: `GET /api/giao-hang?gomLichSu=true` trả cả vận đơn đã giao/đã hoàn kho của chính nhân viên đăng nhập để chia tab Đang xử lý/Lịch sử. Không truyền tham số vẫn chỉ trả đơn đang xử lý. Lịch sử chỉ xem, các API bắt đầu/ghi kết quả vẫn kiểm trạng thái.

Hoàn tiền online nhận xác nhận FreshFruit Pay mô phỏng do server ghi và giao dịch cũ có chữ ký hợp lệ, chỉ giao dịch success không có ngoại lệ; vẫn yêu cầu đơn paid, đủ tiền và đúng điều kiện hoàn. Không đổi endpoint; chi tiết tại [HOAN-TIEN-DEMO.md](../HOAN-TIEN-DEMO.md).

Khiếu nại khách/chủ shop đã nối DB: hợp đồng chi tiết tại [NGOC-COMPLAINTS.md](../NGOC-COMPLAINTS.md). Khách chỉ truy cập dữ liệu của mình; API quản lý khiếu nại chỉ SHOP_OWNER; CSRF cho mọi thao tác ghi. Tạo, bổ sung, rút và lịch sử cùng transaction; hoàn tiền dùng lại luồng hiện có.

Luồng nhận hàng hoàn và hoàn tiền thủ công mới: [HOAN-TIEN-DEMO.md](../HOAN-TIEN-DEMO.md). API, quyền, dữ liệu và giới hạn mô tả trong tài liệu này; chỉ chủ shop được duyệt/xác nhận hoàn tiền. Nhận hoàn cho kho/chủ shop, khách chỉ đọc phiếu thuộc đơn của mình. Chạy migration `tools/db/20261215-manual-refunds.sql` trước khi chạy phiên bản mới.

Tổng 218 API, chia 14 nhóm. Dấu ★ là API dùng chung (28 API): viết một lần, phần khác gọi lại.

## Quy ước

- `/api/...`: cho khách hàng và dữ liệu của chính người đăng nhập.
- `/api/quan-tri/...`: cho shop, admin, nhân viên. Backend vẫn phải kiểm tra vai trò từng API.
- Đường dẫn viết tiếng Việt không dấu, nối bằng `-`.
- `{id}` là chỗ điền mã, ví dụ `/api/don-hang/15`.
- `GET` đọc, `POST` tạo hoặc thực hiện hành động, `PUT` sửa toàn bộ, `PATCH` sửa một phần, `DELETE` xóa.
- Tham số lọc: `trang`, `kichThuoc`, `tuKhoa`, `trangThai`, `tuNgay`, `denNgay`, `sapXep`.
- Thành công: `{"data": ..., "meta": {"trang", "kichThuoc", "tong"}}`.
- Lỗi: `{errorCode, message, requestId, field?}`. `message` là tiếng Việt, nêu lý do. `field` trùng tên ô nhập.
- Danh sách: backend phân trang bằng `trang`, `kichThuoc`. Frontend không tự chia trang.
- Mã trạng thái: 200/201 thành công, 400 dữ liệu sai, 401 chưa đăng nhập, 403 sai quyền, 404 không tìm thấy, 409 trùng hoặc sai trạng thái.
- Đường cố định (ví dụ `/mua-vu/tien-do`) phải khai báo trước `/mua-vu/{id}` nếu dùng Express.
- Cần API mới thì ghi vào file này trước, rồi mới code.

> Chưa chốt dữ liệu gửi lên và trả về của từng API.

## Xác thực & hồ sơ

| Method và đường dẫn                      | Làm gì                                                 |
|------------------------------------------|--------------------------------------------------------|
| POST `/api/dang-ky`                      | Đăng ký tài khoản khách hàng                           |
| POST `/api/dang-nhap` ★                  | Đăng nhập, trả token + vai trò, gộp giỏ Guest          |
| POST `/api/dang-xuat` ★                  | Hủy phiên hiện tại                                     |
| POST `/api/otp/gui` ★                    | Gửi OTP (kích hoạt / quên mật khẩu)                    |
| POST `/api/otp/xac-nhan` ★               | Xác nhận OTP                                           |
| POST `/api/mat-khau/quen`                | Bắt đầu quên mật khẩu                                  |
| POST `/api/mat-khau/dat-lai`             | Đặt mật khẩu mới sau OTP                               |
| POST `/api/mat-khau/doi` ★               | Đổi mật khẩu                                           |
| GET `/api/ho-so` ★                       | Hồ sơ người đang đăng nhập                             |
| PATCH `/api/ho-so` ★                     | Sửa họ tên, SĐT, ảnh đại diện                          |
| POST `/api/tep` ★                        | Tải tệp/ảnh, trả URL (avatar, sản phẩm, minh chứng...) |
| POST `/api/don-hang/gan-don-guest`       | Gắn đơn Guest vào tài khoản                            |
| GET `/api/ho-so/dia-chi` ★               | Danh sách địa chỉ                                      |
| POST `/api/ho-so/dia-chi`                | Thêm địa chỉ                                           |
| PATCH `/api/ho-so/dia-chi/{id}`          | Sửa địa chỉ                                            |
| DELETE `/api/ho-so/dia-chi/{id}`         | Xóa địa chỉ                                            |
| PATCH `/api/ho-so/dia-chi/{id}/mac-dinh` | Đặt địa chỉ mặc định                                   |

## Quản trị tài khoản

| Method và đường dẫn                              | Làm gì                                                   |
|--------------------------------------------------|----------------------------------------------------------|
| GET `/api/quan-tri/nguoi-dung`                   | Danh sách, tìm, lọc tài khoản                            |
| GET `/api/quan-tri/nguoi-dung/{id}`              | Chi tiết tài khoản                                       |
| POST `/api/quan-tri/nguoi-dung`                  | Tạo tài khoản nhân viên/khách                            |
| PATCH `/api/quan-tri/nguoi-dung/{id}/trang-thai` | Khóa / mở khóa                                           |
| PATCH `/api/quan-tri/nguoi-dung/{id}/quyen`      | Phân quyền                                               |
| POST `/api/quan-tri/tai-khoan-shop`              | Tạo tài khoản Shop duy nhất                              |
| GET `/api/quan-tri/nhan-vien?vaiTro=`            | Danh sách nhân viên theo vai trò (để chọn người giao...) |

## Danh mục, sản phẩm, giá

| Method và đường dẫn                                      | Làm gì                                            |
|----------------------------------------------------------|---------------------------------------------------|
| GET `/api/danh-muc`                                      | Danh mục đang hiện                                |
| GET `/api/quan-tri/danh-muc`                             | Danh mục kèm số sản phẩm, ẩn/hiện                 |
| POST `/api/quan-tri/danh-muc`                            | Thêm danh mục (check trùng tên)                   |
| PUT `/api/quan-tri/danh-muc/{id}`                        | Sửa danh mục                                      |
| PATCH `/api/quan-tri/danh-muc/{id}/trang-thai`           | Ẩn / hiện danh mục                                |
| PUT `/api/quan-tri/danh-muc/thu-tu`                      | Đổi thứ tự hiển thị                               |
| DELETE `/api/quan-tri/danh-muc/{id}`                     | Xóa danh mục chưa có sản phẩm; còn sản phẩm thì 409 |
| GET `/api/mua` ★                                         | Danh sách mùa xuân/hạ/thu/đông                    |
| GET `/api/quan-tri/san-pham` ★                           | Danh sách quản lý: phân trang, tìm, lọc           |
| GET `/api/quan-tri/san-pham/{id}`                        | Chi tiết để sửa                                   |
| POST `/api/quan-tri/san-pham`                            | Thêm sản phẩm (check trùng tên trong danh mục)    |
| PUT `/api/quan-tri/san-pham/{id}`                        | Sửa sản phẩm                                      |
| DELETE `/api/quan-tri/san-pham/{id}`                     | Xóa sản phẩm chưa có biến thể nào; có biến thể hoặc đã gắn lô, phiếu mua, khuyến mãi thì 409 |
| PATCH `/api/quan-tri/san-pham/{id}/trang-thai`           | Bật / tắt bán (trả lý do nếu bị chặn)             |
| POST `/api/quan-tri/san-pham/{id}/anh`                   | Gắn ảnh vào sản phẩm                              |
| DELETE `/api/quan-tri/san-pham/{id}/anh/{anhId}`         | Xóa ảnh                                           |
| PATCH `/api/quan-tri/san-pham/{id}/anh/{anhId}/dai-dien` | Đặt ảnh đại diện                                  |
| PUT `/api/quan-tri/san-pham/{id}/mua`                    | Gắn mùa cho sản phẩm                              |
| GET `/api/quan-tri/loai-cay`                             | Danh sách loại cây; màn sản phẩm không còn dùng, `loai_cay_id` khi lưu sản phẩm là tuỳ chọn (bỏ trống: giữ cũ, sản phẩm mới nhận loại mặc định) |
| GET `/api/quan-tri/san-pham/{id}/bien-the` ★             | Biến thể: SKU, giá, tồn                           |
| POST `/api/quan-tri/san-pham/{id}/bien-the`              | Thêm biến thể, tự sinh SKU                        |
| PUT `/api/quan-tri/bien-the/{id}`                        | Sửa biến thể (giữ SKU)                            |
| PATCH `/api/quan-tri/bien-the/{id}/trang-thai`           | Ngừng / mở bán lại                                |
| GET `/api/quan-tri/don-vi-can`                           | Đơn vị cân kg, g (chỉ xem)                        |
| POST `/api/quan-tri/bien-the/{id}/gia`                   | Đổi giá bán (chặn thấp hơn giá nhập, ghi lịch sử) |
| GET `/api/quan-tri/lich-su-gia?sku=`                     | Lịch sử đổi giá, lọc theo SKU                     |
| PUT `/api/quan-tri/lo/{id}/gia-nhap`                     | Nhập giá nhập/kg cho lô thu hoạch                 |
| GET `/api/quan-tri/bao-cao/gia-san-pham`                 | Giá nhập TB và giá bán theo sản phẩm              |
| GET `/api/quan-tri/bao-cao/loi-nhuan-san-pham`           | Lợi nhuận gộp theo sản phẩm                       |
| GET `/api/quan-tri/bao-cao/doanh-thu-ngay`               | Doanh thu, lợi nhuận gộp theo ngày                |

## Nhà cung cấp, mua hàng, lô

| Method và đường dẫn                                | Làm gì                                                                                       |
|----------------------------------------------------|----------------------------------------------------------------------------------------------|
| GET `/api/quan-tri/nha-cung-cap`                   | Danh sách nhà cung cấp, mỗi dòng có `so_phieu`, `lan_mua_cuoi` (null nếu chưa mua), `hop_dong_url`, `ngay_ky`, `het_han` (null nếu chưa ghi) |
| POST `/api/quan-tri/nha-cung-cap`                  | Thêm (check trùng SĐT); nhận thêm `ngay_ky`, `het_han` (bắt buộc, dạng yyyy-MM-dd) và `hop_dong_url` (tuỳ chọn)      |
| PUT `/api/quan-tri/nha-cung-cap/{id}`              | Sửa                                                                                          |
| PATCH `/api/quan-tri/nha-cung-cap/{id}/trang-thai` | Ngừng nhà cung cấp                                                                           |
| GET `/api/quan-tri/nha-cung-cap/{id}/phieu-mua`    | Phiếu mua của nhà cung cấp: `{id, ma, ngay, so_dong, tong_kg, tong_tien, chua_kiem, hop_dong_url, han_giao}`, mới nhất trước |
| GET `/api/quan-tri/nha-cung-cap/san-pham`            | Chủ shop và nhân viên kho: mọi sản phẩm `{id, ten, ncc_ids}`; `ncc_ids` là mảng id nhà cung cấp đã gắn (rỗng nếu chưa gắn); một sản phẩm có thể có nhiều nhà cung cấp |
| PUT `/api/quan-tri/nha-cung-cap/{id}/san-pham`       | Chỉ chủ shop. `{san_pham_ids:[...]}` thay toàn bộ tập sản phẩm của nhà cung cấp; không ảnh hưởng nhà cung cấp khác của cùng sản phẩm. 404 nếu nhà cung cấp hoặc sản phẩm không tồn tại; 409 nếu gắn thêm cho nhà cung cấp đã ngừng |
| GET `/api/quan-tri/phieu-mua`                      | Danh sách (chủ shop và nhân viên kho): `{id, ma, ncc_id, ten_ncc, ngay, tong_tien, chua_kiem, hop_dong_url}`; `chua_kiem` = số dòng chưa kiểm, 0 là phiếu đã kiểm xong |
| GET `/api/quan-tri/phieu-mua/{id}`                 | Chi tiết phiếu mua, thêm `hop_dong_url`, `han_giao` = hạn giao hàng (null nếu chưa ghi)                  |
| POST `/api/quan-tri/phieu-mua`                     | Chỉ chủ shop. `ncc_id`, `dong[]` (mỗi dòng: `san_pham_id`, `khoi_luong_kg`, `don_gia`, `han_dung`; `ngay_thu_hoach` bỏ trống thì lấy ngày lập phiếu, `han_dung` phải sau ngày đó), tuỳ chọn `hop_dong_url` (link https, tối đa 500 ký tự), `han_giao` (ngày giao, từ hôm nay trở đi và trước `han_dung`). Mỗi `san_pham_id` phải đã gắn với `ncc_id` (400 ở `dong[i].san_pham_id` nếu chưa gắn hoặc gắn nhà cung cấp khác). Chưa sinh lô; lô sinh khi nhân viên kiểm dòng |
| PUT `/api/quan-tri/phieu-mua/{id}/chung-tu`        | Chỉ chủ shop. `{url}` -> `{hop_dong_url}`; một link https (hợp đồng mua bán của đợt giao), chuỗi rỗng là xoá. Lưu ở `purchase_receipts.document_url`; không còn ghi vào `note` |
| PATCH `/api/quan-tri/phieu-mua/dong/{id}`          | Chỉ nhân viên kho: `dat` (bắt buộc, true/false), `ly_do`, `han_dung` (hạn sử dụng thật đọc trên hàng, bỏ trống thì lấy hạn sử dụng trên phiếu; chỉ dùng khi đạt). Kiểm một lần cho cả dòng: `dat=true` nhận hết khối lượng và sinh lô với hạn dùng thật; `dat=false` từ chối nhập kho, không sinh lô, bắt buộc `ly_do`. 400 nếu không đạt mà thiếu `ly_do`, hoặc đạt mà hạn thật không sau ngày nhập, đã quá hạn, hoặc sớm hơn hạn trên phiếu mà thiếu `ly_do`    |
| GET `/api/quan-tri/lo` ★                           | Danh sách lô, lọc nguon (THU_HOACH/MUA_NGOAI), trạng thái, sắp hết hạn, mã, sản phẩm, mùa vụ |
| GET `/api/quan-tri/lo/{id}` ★                      | Chi tiết lô: nguồn gốc, kg đạt, đã đóng, hạn, người thu hoạch, ảnh, lịch sử xử lý            |
| POST `/api/quan-tri/lo/{id}/kiem-tra`              | Ghi kg đạt / không đạt                                                                       |
| GET `/api/quan-tri/lo/lich-su-khoa`                | Lịch sử khóa lô                                                                              |
| POST `/api/quan-tri/tac-vu/khoa-lo-het-han` ★      | Chạy khóa lô hết hạn                                                                         |

## Kho, đóng gói, xuất kho

Đã làm (khác bảng bên dưới): `POST /phieu-mua` không sinh lô; lô mua ngoài sinh khi `PATCH /phieu-mua/dong/{id}` ghi kg đạt (DB chỉ cho tạo lô sau khi có kg đạt), giá nhập lấy từ phiếu. `PATCH /lo/{id}` nhập giá nhập lô thu hoạch; `GET /lo/{id}/tem?sku_id=` trả dữ liệu tem và qr_code của lô thu hoạch đã nhận, đạt, còn hạn và công khai (chuỗi rỗng nếu chưa đủ điều kiện). Trình duyệt tạo QR từ /truy-xuat/{qr_code}. Một endpoint `POST /phieu-kho` thay cho `/dong-goi`, `/hao-hut`, `/huy`, `/dieu-chinh`, phân loại bằng `loai` (`hao_hut`, `huy`, `dieu_chinh`). Đóng gói không có endpoint: `POST /don-hang` tự ghi phiếu `packing` khi cần. `GET /lo` có thêm `kg_con` (kg thô chưa đóng gói, tính bằng `fn_lot_raw_kg`). Chỉ nhân viên kho được POST `/phieu-kho` (chủ shop chỉ xem tồn) và PATCH `/phieu-mua/dong/{id}`; chủ shop lập `/phieu-mua`. Chưa làm: `hang-doi-xuat`, `phieu-kho/hoan-ve`, `lo/lich-su-khoa`, `lo/{id}/kiem-tra` (cần đơn hàng thật hoặc chưa có màn).

| Method và đường dẫn                                     | Làm gì                                        |
|---------------------------------------------------------|-----------------------------------------------|
| GET `/api/quan-tri/ton-kho/tong-quan`                   | `sku_ton_thap` (đếm sản phẩm tồn thấp), số đơn chờ xuất, lô sắp hết hạn |
| GET `/api/quan-tri/ton-kho?sku=&loId=`                  | Tồn thực tế / đang giữ / khả dụng (số gói); `kg_moi_goi` là kg của một gói; `ton_thap` theo tổng kho của sản phẩm |
| GET `/api/quan-tri/ton-kho/san-pham`                    | Tổng kho (kg) của từng sản phẩm: `product_id, ten_san_pham, tong_kg, nguong_kg, ton_thap` |
| PUT `/api/quan-tri/bien-the/{id}/gia-von-toi-da` ★      | Chủ shop đặt giá vốn tối đa của biến thể: `{gia_von_toi_da}` tính **đồng mỗi kg** (≥ 1, màn hình đổi sang đ/kg hoặc đ/g theo đơn vị của biến thể); `null` là bỏ. Lưu `app_settings.cost_ceiling_variant_{id}`. `GET /bien-the` trả thêm `gia_von_toi_da`. Chỉ để cảnh báo khi duyệt đơn, không chặn bán. |
| GET `/api/quan-tri/don-hang/{id}/canh-bao-gia-von` ★    | Chỉ `SHOP_OWNER`. Mảng cảnh báo trước khi duyệt đơn: mỗi phần tử là một biến thể có ít nhất một lô vượt giá trần: `sku, ten_san_pham, quy_cach, don_vi_gia, gia_tran, lo[]` (`ma_lo, so_goi, gia_von, vuot`); `gia_tran` và `gia_von` tính đồng mỗi `don_vi_gia` (kg hoặc g). Mảng rỗng là không có gì để cảnh báo. Không đổi `POST .../duyet`. |
| GET `/api/quan-tri/ton-kho/san-pham/{id}/chi-tiet`      | Chi tiết tồn kho một sản phẩm (shop của tài khoản): `san_pham` (tổng kho, ngưỡng, tồn thấp), `lo[]` (`id, thuc_te_kg, dang_giu_kg`), `bien_the[]` (`id, sku, so_luong, don_vi, kg_moi_goi, dang_ban, gia_ban, da_ban` = số gói đã giao, `doanh_thu`, `gia_von`, `gia_von_goi`, `lai`), `lo_bien_the[]` (`variant_id, lo_id, ma_lo, han_dung, ton, dang_giu, da_ban` theo gói). Chỉ `SHOP_OWNER` nhận `doanh_thu, gia_von, gia_von_goi, lai`; nhân viên không có các khóa này. Đã bán tính từ dòng đơn `delivered`/`completed`, giá vốn từ phiếu `issue` (cùng `StockCostReconciliation` với báo cáo doanh thu); chưa trừ hoàn tiền, không gồm dòng combo. |
| PUT `/api/quan-tri/ton-kho/san-pham/{id}/nguong` ★      | Chủ shop đặt ngưỡng cảnh báo tồn thấp (kg) của sản phẩm: `{nguong_kg}`; `null` là bỏ ngưỡng. Lưu `app_settings.low_stock_kg_product_{id}`. Chưa đặt thì không cảnh báo. |
| ~~POST `/api/quan-tri/phieu-kho/dong-goi`~~             | Bỏ: đóng gói tự động khi đặt đơn              |
| POST `/api/quan-tri/phieu-kho/hao-hut`                  | Ghi hao hụt                                   |
| POST `/api/quan-tri/phieu-kho/huy`                      | Phiếu hủy, trừ tồn                            |
| POST `/api/quan-tri/phieu-kho/dieu-chinh`               | Điều chỉnh tồn theo thực đếm                  |
| GET `/api/quan-tri/phieu-kho` ★                         | Danh sách phiếu kho, lọc loại                 |
| GET `/api/quan-tri/phieu-kho/{id}`                      | Chi tiết phiếu kho                            |
| GET `/api/quan-tri/hang-doi-xuat`                       | Đơn đã duyệt chờ xuất                         |
| GET `/api/quan-tri/hang-doi-xuat/{donHangId}`           | Hàng cần lấy theo đơn (SKU, lô, SL)           |
| POST `/api/quan-tri/hang-doi-xuat/{donHangId}/doi-lo`   | Đổi lô hợp lệ                                 |
| POST `/api/quan-tri/hang-doi-xuat/{donHangId}/hoan-tat` | Lập phiếu xuất, trừ tồn, đơn Đã xuất kho      |
| POST `/api/quan-tri/phieu-kho/hoan-ve`                  | Nhận hàng hoàn, nhập lại hàng đạt             |

## Cửa hàng công khai

| Method và đường dẫn               | Làm gì                                          |
|-----------------------------------|-------------------------------------------------|
| GET `/api/trang-chu`              | Danh mục, sản phẩm nổi bật, đang vào mùa        |
| GET `/api/san-pham`               | Duyệt, tìm (tuKhoa), lọc, sắp xếp, phân trang   |
| GET `/api/san-pham/{id}`          | Chi tiết, biến thể, giá, tồn khả dụng           |
| GET `/api/tim-kiem/goi-y?tuKhoa=` | Gợi ý khi gõ                                    |
| GET `/api/tim-kiem/de-xuat`       | Sản phẩm đề xuất khi mở ô tìm                   |
| GET `/api/chien-dich`             | Chiến dịch đang diễn ra                         |
| GET `/api/chien-dich/{id}`        | Chi tiết chiến dịch                             |
| GET `/api/combo`                  | Combo đang bán                                  |
| GET `/api/combo/{id}`             | Chi tiết combo, so giá mua lẻ                   |
| GET `/api/cua-hang/trang-thai` ★  | Cửa hàng đang mở/đóng                           |

Hiện có:
- `GET /api/trang-chu` công khai (hỗ trợ lọc nhóm `?danhMucId=` và `?mua=spring|summer|autumn|winter`), trả `{danh_muc: [{id, ten, anh, so_san_pham}], san_pham: [...], khuyen_mai: [...]}` (tối đa 8 sản phẩm nổi bật ưu tiên còn hàng và đúng mùa). Khách có thể đặt hàng mọi lúc.
- `GET /api/san-pham` công khai (hỗ trợ `?tuKhoa=`), trả mảng `{id, ten, mo_ta, danh_muc_id, ten_danh_muc, anh, gia, quy_cach, sku_id, mua, ton_kha_dung, bien_the: [{sku_id, quy_cach, gia, ton_kha_dung}]}`.
- `GET /api/san-pham/{id}` công khai, trả chi tiết một sản phẩm theo cùng cấu trúc kèm đầy đủ biến thể và tồn khả dụng do backend tính (`CartRepository.sellable`). Chưa có phân trang trên `/api/san-pham`.

Hiện có: `GET /api/san-pham` công khai, nhận `tuKhoa` tùy chọn và trả danh sách sản phẩm đang bán. `GET /api/san-pham/{id}` trả chi tiết sản phẩm công khai theo ID.

Gợi ý trên trang chủ (đề xuất): dùng danh sách từ `GET /api/san-pham` đã tải, lọc tên khi khách nhập và mở `/san-pham/{id}` khi chọn. Hợp đồng API giữ nguyên.

Tồn và chi tiết catalog:

- `GET /api/san-pham` và `GET /api/combo/cong-khai`: mỗi mục có thêm `het_hang`. Mục còn niêm yết vẫn xuất hiện khi hết hàng.
- `GET /api/san-pham/{id}` trả `sku_id`, `gia`, `quy_cach` của SKU có giá thấp nhất còn hàng. Nếu hết hàng toàn bộ, vẫn hiển thị giá thấp nhất đang niêm yết. Trang chi tiết hiển thị tồn kho theo `sku_id` đang chọn và ẩn `han_gan_nhat`. Giá lấy từ `v_current_prices`. Tồn gồm gói khả dụng và gói đóng thêm được từ lô đạt còn hạn. Hạn gần nhất chỉ xét lô cấp được ít nhất một gói.
- `GET /api/combo/{id}`: trả thông tin công khai, `thanh_phan` kèm quy cách và số gói trong combo, `so_luong_con_ban`, `han_gan_nhat`, `het_hang`. Hạn trả theo `YYYY-MM-DD` hoặc null; mục không công khai trả 404.

Bộ chọn địa chỉ trong hồ sơ và thanh toán

- Khi thêm hoặc sửa, `dia_chi` phải có số nhà và tên đường/phố hoặc tên thôn, xóm, ấp, bản. Chỉ nhập số nhà như `12` trả HTTP 400 với `field=dia_chi` trước khi ghép xã/phường.
- `GET /api/ho-so/danh-muc-dia-chi` trả `tinh` và `xa_giao` cho cả hai màn hình. Thanh toán dùng thêm `tuy-chon-giao-hang` để ước tính phí giao.
- `POST /api/ho-so/dia-chi` và `PATCH /api/ho-so/dia-chi/{id}` nhận `tinh_ma`, `xa_ma`, địa chỉ tự nhập và thông tin người nhận. Server tra vùng từ mã hành chính, trả 400 nếu ngoài vùng hoặc mã không khớp. API vẫn hỗ trợ `vung_id` cho các phiên bản cũ.
- Danh mục đóng gói tại `src/main/resources/vietnam-addresses.tsv`, lấy mã và tên từ [Province Open API v2](https://provinces.open-api.vn/). Vùng cấp cuối đang mở có tên trùng tên hành chính đầy đủ thì áp dụng cho đơn vị đó. Vùng cấp cuối `Hà Nội` hoặc `Hà Nội (demo)` áp dụng toàn thành phố. Tên quận hoặc vùng tùy chỉnh cần đối chiếu với danh mục trước khi bật trong hồ sơ.

## Giỏ hàng, đặt hàng, thanh toán

| Method và đường dẫn                              | Làm gì                                                                        |
|--------------------------------------------------|-------------------------------------------------------------------------------|
| GET `/api/gio-hang`                              | Xem giỏ, báo đổi giá / ngừng bán. Khách chưa đăng nhập dùng giỏ theo cookie `ff_guest`; trả thêm `can_hoi_gop`, `so_dong_gio_tam` khi cần hỏi gộp. Dòng SKU có gói cùng sản phẩm lợi hơn kèm `goi_y_doi` {`sku_id`, `so_luong_quy_cach`, `don_vi`, `gia`, `gia_goc` (null nếu không khuyến mãi), `tiet_kiem`, `them_kg`}; trang giỏ hỏi Mua thêm (POST `/dong` 1 gói), Đổi hoặc Từ chối |
| POST `/api/gio-hang/dong`                        | Thêm SKU hoặc combo                                                           |
| PATCH `/api/gio-hang/dong/{id}`                  | Sửa số lượng `{so_luong}` (1–99, không quá tồn); trang giỏ cho gõ số hoặc bấm +/-. Gửi `sku_id` khác SKU của dòng là đổi gói theo `goi_y_doi` (giữ số gói); 409 nếu gói đó không còn lợi |
| DELETE `/api/gio-hang/dong/{id}`                 | Xóa dòng                                                                      |
| DELETE `/api/gio-hang`                           | Xóa toàn bộ giỏ                                                               |
| POST `/api/gio-hang/chap-nhan-gia-moi` | Chấp nhận giá mới                                                             |
| POST `/api/gio-hang/gop`                         | Khách đã đăng nhập chọn `{lua_chon: "gop" \| "bo"}` cho giỏ tạm (sau khi được hỏi) |
| POST `/api/dat-hang/tinh-tam`                    | `{dia_chi_id, voucher_id?, diem_su_dung?}`: kiểm giỏ, phí ship, voucher, điểm, tổng tiền (gọi khi mở và khi đổi địa chỉ, voucher, điểm, giỏ). Trả thêm `loai_don` (`le`\|`lo`), `phi_co_ban`, `phu_phi_lo`, `giai_thich` |
| POST `/api/don-hang`                             | `{dia_chi_id, phuong_thuc: cod\|online, khoa_chong_trung, voucher_id?, diem_su_dung?}` -> `{id}`. Khách không chọn ngày, giờ giao; `delivery_date` ghi ngày đặt. Đơn online: hạn trả = giờ đặt + `freshfruit.thanh-toan.han-phut` (5 phút). Đặt đơn COD hoặc online (chống trùng); phí ship ghi vào `ship_fee_snapshot`; `ngay_giao`, `khung_gio_id` gửi lên thì bỏ qua |
| GET `/api/don-hang` ★                            | Đơn của tôi + lịch sử mua (chỉ đơn của chính tài khoản); đơn online quá hạn được hủy trước khi trả. Mỗi dòng có `phuong_thuc`, `han_thanh_toan` (ISO UTC, vd `2026-12-15T03:20:05Z`; null với COD), `mon` ("Táo × 2, Cam × 1"), `ly_do` |
| GET `/api/don-hang/{id}` ★                       | Chi tiết + timeline, `han_thanh_toan` (ISO UTC), dòng combo có `combo_id` và `thanh_phan: [{ten, sku, so_luong}]` (theo combo hiện tại), và khối `khieu_nai` (`so_gio`, `giao_thanh_cong_luc`, `han_khieu_nai`, `hien_tai_luc`, `trong_thoi_han`, `du_dieu_kien`, `trang_thai_thoi_han`, `ly_do`, `da_gui[]`) |
| POST `/api/don-hang/{id}/huy`                    | Hủy đơn                                                                       |
| POST `/api/don-hang/{id}/mua-lai`                | Đơn `cancelled`, `rejected`, `delivery_failed`, `delivered`, `completed` của mình: cho các món vào giỏ theo giá hiện tại -> `{so_dong_da_them, bo_qua: [câu báo]}`. Đơn khác: 409 |
| POST `/api/don-hang/{id}/xac-nhan-da-nhan`       | Xác nhận đã nhận                                                              |
| POST `/api/thanh-toan/tao-link`                  | `{don_hang_id}` -> `{ma_giao_dich, url}`: tạo `payment_transactions` (`gateway_code` = `vnpay`) và trả URL trang thanh toán `/thanh-toan/vnpay?ma=`; dùng cả khi trả lại |
| POST `/api/thanh-toan/vnpay/{ma}`                | Giao dịch của mình, còn `created` và còn hạn -> `{url}` sang VNPay 2.1.0 đã ký HMAC-SHA512 (`vnp_TxnRef` = mã bỏ dấu `-`, `vnp_ExpireDate` = hạn của đơn). Chưa cấu hình `VNPAY_TMN_CODE`/`VNPAY_HASH_SECRET`: 409 kèm câu cho khách |
| GET `/api/thanh-toan/vnpay-ipn` (công khai)      | VNPay gọi; tham số `vnp_*` trên query. Trả `{RspCode, Message}`: `00` xong, `01` không thấy giao dịch, `02` đã xử lý, `04` sai số tiền, `97` sai chữ ký, `99` lỗi khác. Thành công khi `vnp_ResponseCode` và `vnp_TransactionStatus` đều `00` |
| GET `/thanh-toan/vnpay-tra-ve` (công khai)       | `vnp_ReturnUrl`: kiểm chữ ký, ghi kết quả như IPN (local không nhận được IPN) rồi 302 sang `/thanh-toan/ket-qua?ma=`; chữ ký sai thì về `/don-hang-cua-toi` |
| GET `/api/thanh-toan/ket-qua?ma=`                | Kết quả đọc từ DB, không ghi gì; `han` (giờ VN, hiển thị), `han_thanh_toan` (ISO UTC, đếm ngược) |
| GET `/api/quan-tri/don-hang?trangThai=` ★        | Danh sách đơn theo trạng thái (chờ duyệt, đã xuất...)                         |
| GET `/api/quan-tri/don-hang/{id}` ★              | Chi tiết đơn, khách, thanh toán                                               |
| GET `/api/quan-tri/san-pham/{id}/don-mua`        | Đơn mua thành công (`delivered`, `completed`) của sản phẩm, mới nhất trước: `{don_id, ma_don, ngay_dat, khach, sku, so_luong, don_gia, thuc_tra, trang_thai}`. Chỉ dòng SKU, chưa tính dòng combo |
| POST `/api/quan-tri/don-hang/{id}/duyet`         | Duyệt đơn                                                                     |
| POST `/api/quan-tri/don-hang/{id}/tu-choi`       | Từ chối đơn kèm lý do                                                         |
| ~~GET `/api/quan-tri/ngoai-le`~~                 | Bỏ (15/12): màn ngoại lệ thanh toán ngoài phạm vi; giao dịch vẫn ghi `exception_code` |
| ~~POST `/api/quan-tri/ngoai-le/{id}/xu-ly`~~     | Bỏ (15/12), như trên                                                          |
| POST `/api/quan-tri/tac-vu/huy-don-qua-han`      | Chạy ngay hủy đơn quá hạn                                                     |
| POST `/api/quan-tri/tac-vu/tu-hoan-tat-don`      | Chạy ngay tự hoàn tất đơn (làm nếu còn thời gian)                             |

## Giảm giá theo quy cách

Xem [API khuyến mãi chung](product-promotions.md). Shop Owner dùng GET và POST `/api/quan-tri/khuyen-mai`, PUT và DELETE `/{id}`, PATCH `/{id}/thoi-gian`, POST `/{id}/ket-thuc` dưới cùng đường dẫn. Mỗi sự kiện chứa nhiều biến thể, không cho phép giao thời gian theo sản phẩm. Voucher và Chiến dịch có màn riêng.

- `GET /api/trang-chu` có thêm `khuyen_mai` gồm các sản phẩm có quy cách đang giảm. Trên trang chủ, danh sách và chi tiết, `gia` là giá hiện tại. Mỗi biến thể đang giảm có `gia_goc` và `ket_thuc_khuyen_mai` (ISO UTC). Giỏ dùng `gia_hien_tai` và cùng hai trường này khi có giảm.
- `POST /api/gio-hang/chap-nhan-gia-moi` cập nhật giá lúc thêm theo giá đang áp dụng. Khi hết hạn, khách thấy giá mới cùng thông báo. `POST /api/don-hang` có thể gửi thêm `tam_tinh` là tiền hàng khách đang thấy trước voucher và điểm. Nếu khác giá máy chủ tính lại, trả 409 `PRICE_CHANGED` để cập nhật tổng trước khi gửi lại. Giá ghi đơn luôn do máy chủ tính.

## Voucher, điểm, combo, chiến dịch

| Method và đường dẫn                              | Làm gì                                           |
|--------------------------------------------------|--------------------------------------------------|
| GET `/api/voucher` ★                             | Voucher đang phát phù hợp hạng hiện tại (đăng nhập) |
| GET `/api/voucher/cong-khai`                     | Voucher áp dụng mọi hạng cho khách chưa đăng nhập |
| POST `/api/voucher/{id}/luu`                     | Endpoint lưu thủ công còn tương thích; không cần lưu voucher công khai |
| GET `/api/ho-so/voucher` ★                       | Voucher công khai phù hợp hạng + voucher riêng/bồi thường; không cần lưu. `status_code` tính theo giờ hiện tại (`active`, `scheduled`, `paused`, `ended`), `con_luot_cua_toi` = khách chưa dùng hết số lần cho phép mỗi khách |
| GET `/api/ho-so/diem` ★                          | Số dư điểm                                       |
| GET `/api/ho-so/diem/lich-su`                    | Lịch sử cộng/trừ/hoàn điểm                       |
| GET `/api/quan-tri/voucher`                      | Danh sách, lọc, tìm voucher; mỗi voucher có `so_lan_toi_da_moi_khach`, `ly_do_boi_thuong` (NULL nếu không có), `voucher_rieng` = có người nhận (`recipient_user_id`) |
| GET `/api/quan-tri/voucher/{id}`                 | Chi tiết voucher, cùng các trường như danh sách |
| POST `/api/quan-tri/voucher`                     | Tạo voucher (kể cả voucher riêng), tùy chọn `hang_duoc_dung`; response/list/detail trả danh sách đã chọn và cờ bồi thường |
| PATCH `/api/quan-tri/voucher/{id}`                 | Sửa voucher; thiếu hoặc `[]` = mọi hạng, đủ bốn mã cũng = mọi hạng; voucher bồi thường không nhận cấu hình hạng; `so_lan_toi_da_moi_khach?` (1 đến 1.000.000) sửa lượt dùng tối đa mỗi khách; voucher riêng chỉ nhận `so_luong` = 1 |
| PATCH `/api/quan-tri/voucher/{id}/trang-thai`    | Bật / tạm dừng / kết thúc                        |
| GET `/api/quan-tri/voucher/{id}/thong-ke`        | Thống kê lượt lưu, dùng, tổng giảm               |
| POST `/api/quan-tri/voucher/boi-thuong`           | Cấp voucher bồi thường riêng (số lượng 1) vào kho của khách; `ly_do?` được lưu và trả lại ở `ly_do_boi_thuong` |
| GET `/api/quan-tri/quy-tac-diem`                 | Xem quy tắc tích điểm                            |
| PUT `/api/quan-tri/quy-tac-diem`                 | Lưu quy tắc tích điểm                            |
| GET `/api/quan-tri/diem/khach`                   | Danh sách khách hoạt động và số dư, tìm kiếm, phân trang (`tuKhoa`, `trang`, `kichThuoc`; tối đa 100 dòng/trang) |
| GET `/api/quan-tri/combo`                        | Danh sách combo                                  |
| GET `/api/quan-tri/combo/{id}`                   | Chi tiết combo                                   |
| GET `/api/quan-tri/combo/bien-the`               | Biến thể đang bán để chọn thành phần; mỗi mục kèm `gia` hiện hành |
| POST `/api/quan-tri/combo`                       | Tạo combo                                        |
| PUT `/api/quan-tri/combo/{id}`                   | Sửa combo                                        |
| POST `/api/quan-tri/combo/{id}/anh`              | Tải ảnh đại diện combo (`multipart/form-data`, field `file`) |
| PATCH `/api/quan-tri/combo/{id}/trang-thai`      | Ngừng / mở bán combo                             |
| GET `/api/quan-tri/chien-dich`                   | Danh sách chiến dịch                             |
| GET `/api/quan-tri/chien-dich/{id}`              | Chi tiết chiến dịch                              |
| POST `/api/quan-tri/chien-dich`                  | Tạo chiến dịch + chọn sản phẩm                   |
| PUT `/api/quan-tri/chien-dich/{id}`              | Sửa chiến dịch                                   |
| PATCH `/api/quan-tri/chien-dich/{id}/trang-thai` | Đổi trạng thái chiến dịch                        |

## Mùa vụ & giám sát canh tác

| Method và đường dẫn                                     | Làm gì                        |
|---------------------------------------------------------|-------------------------------|
| GET `/api/quan-tri/nha-kinh`                            | Danh sách nhà kính            |
| GET `/api/quan-tri/nha-kinh/{id}`                       | Chi tiết nhà kính             |
| POST `/api/quan-tri/nha-kinh`                           | Tạo nhà kính                  |
| PUT `/api/quan-tri/nha-kinh/{id}`                       | Sửa nhà kính                  |
| PATCH `/api/quan-tri/nha-kinh/{id}/trang-thai`          | Kích hoạt / ngừng             |
| GET `/api/quan-tri/giong-cay`                           | Danh sách giống cây           |
| GET `/api/quan-tri/giong-cay/{id}`                      | Chi tiết giống                |
| POST `/api/quan-tri/giong-cay`                          | Thêm giống                    |
| PUT `/api/quan-tri/giong-cay/{id}`                      | Sửa giống                     |
| PATCH `/api/quan-tri/giong-cay/{id}/trang-thai`         | Kích hoạt / ngừng             |
| GET `/api/quan-tri/quy-trinh-canh-tac`                  | Danh sách quy trình           |
| GET `/api/quan-tri/quy-trinh-canh-tac/{id}` ★           | Chi tiết quy trình, giai đoạn |
| POST `/api/quan-tri/quy-trinh-canh-tac`                 | Tạo quy trình / phiên bản mới |
| PUT `/api/quan-tri/quy-trinh-canh-tac/{id}`             | Sửa quy trình chưa dùng       |
| GET `/api/quan-tri/mua-vu` ★                            | Danh sách mùa vụ              |
| GET `/api/quan-tri/mua-vu/{id}` ★                       | Chi tiết mùa vụ               |
| POST `/api/quan-tri/mua-vu`                             | Tạo kế hoạch                  |
| PUT `/api/quan-tri/mua-vu/{id}`                         | Sửa kế hoạch chưa duyệt       |
| POST `/api/quan-tri/mua-vu/{id}/duyet`                  | Duyệt kế hoạch                |
| GET `/api/quan-tri/mua-vu/tien-do`                      | Tổng quan tiến độ             |
| GET `/api/quan-tri/mua-vu/{id}/nhat-ky`                 | Nhật ký theo mùa vụ           |
| GET `/api/quan-tri/nhat-ky/{id}`                        | Chi tiết nhật ký              |
| POST `/api/quan-tri/mua-vu/{id}/nhat-ky`                | Ghi nhật ký                   |
| PATCH `/api/quan-tri/nhat-ky/{id}`                      | Sửa nhật ký                   |
| GET `/api/quan-tri/mua-vu/{id}/tinh-trang`              | Lịch sử tình trạng cây        |
| POST `/api/quan-tri/mua-vu/{id}/tinh-trang`             | Ghi tình trạng                |
| GET `/api/quan-tri/su-co`                               | Danh sách sự cố, lọc          |
| GET `/api/quan-tri/su-co/{id}`                          | Chi tiết + lịch sử xử lý      |
| POST `/api/quan-tri/mua-vu/{id}/su-co`                  | Ghi sự cố                     |
| PATCH `/api/quan-tri/su-co/{id}/xu-ly`                  | Cập nhật xử lý                |
| POST `/api/quan-tri/su-co/{id}/yeu-cau-bo-sung`         | Yêu cầu bổ sung               |
| POST `/api/quan-tri/su-co/{id}/phan-hoi`                | Hướng xử lý của Shop          |
| POST `/api/quan-tri/mua-vu/{id}/de-xuat-thu-hoach`      | Đề xuất thu hoạch             |
| GET `/api/quan-tri/de-xuat-thu-hoach`                   | Danh sách đề xuất             |
| GET `/api/quan-tri/de-xuat-thu-hoach/{id}`              | Chi tiết đề xuất              |
| POST `/api/quan-tri/de-xuat-thu-hoach/{id}/xac-nhan`    | Xác nhận / từ chối            |
| GET `/api/quan-tri/mua-vu/{id}/ho-so-canh-tac`          | Hồ sơ canh tác                |
| GET `/api/quan-tri/mua-vu/{id}/ho-so-canh-tac/xuat-pdf` | Xuất PDF                      |

## Thu hoạch & truy xuất

| Method và đường dẫn                                | Làm gì                             |
|----------------------------------------------------|------------------------------------|
| POST `/api/quan-tri/mua-vu/{id}/thu-hoach`         | Ghi thu hoạch, sinh lô             |
| POST `/api/quan-tri/lo/{id}/ban-giao`              | Tạo phiếu bàn giao về kho          |
| GET `/api/quan-tri/phieu-ban-giao`                 | Danh sách phiếu bàn giao           |
| GET `/api/quan-tri/phieu-ban-giao/{id}`            | Chi tiết phiếu                     |
| POST `/api/quan-tri/phieu-ban-giao/{id}/tiep-nhan` | Kho nhận, ghi chênh lệch           |
| GET `/api/quan-tri/lo/{id}/qr` ★                   | Xem QR của lô (cũng dùng in tem)   |
| POST `/api/quan-tri/lo/{id}/qr`                    | Tạo QR nếu chưa có                 |
| PATCH `/api/quan-tri/lo/{id}/qr`                   | Trạng thái QR, thông tin công khai |
| GET `/api/truy-xuat/{maQr}`                        | Tra cứu nguồn gốc công khai        |

## Giao hàng

| Method và đường dẫn                            | Làm gì                                   |
|------------------------------------------------|------------------------------------------|
| POST `/api/quan-tri/van-don`                   | Tạo vận đơn cho đơn đã xuất kho          |
| GET `/api/quan-tri/van-don`                    | Danh sách vận đơn, lọc khu vực/khung giờ |
| GET `/api/quan-tri/van-don/{id}`               | Chi tiết vận đơn                         |
| PATCH `/api/quan-tri/van-don/{id}/phan-cong`   | Gán người giao                           |
| POST `/api/quan-tri/van-don/{id}/ban-giao`     | Xác nhận bàn giao                        |
| GET `/api/quan-tri/van-don/cua-toi`            | Đơn được phân công                       |
| POST `/api/quan-tri/van-don/{id}/bat-dau-giao` | Bắt đầu giao                             |
| POST `/api/quan-tri/van-don/{id}/hoan-tat`     | Giao thành công: ảnh, COD                |
| POST `/api/quan-tri/van-don/{id}/that-bai`     | Giao thất bại: lý do, ảnh                |
| POST `/api/quan-tri/van-don/{id}/giao-lai`     | Hẹn giao lại                             |
| POST `/api/quan-tri/van-don/{id}/hoan-kho`     | Chuyển chờ hoàn                          |

Hẹn giao lại: xem `../NGOC-DELIVERY-RESCHEDULE.md`. Body `{hen_lai_luc, ly_do, lan_giao}`; chỉ kho/chủ shop, CSRF; `failed -> rescheduled`, giữ nhân viên hiện tại. Bắt đầu giao chỉ từ `handed_over` hoặc `rescheduled` đã đến lịch, không từ `failed` trực tiếp.
Yêu cầu hoàn kho: xem `../NGOC-DELIVERY-RETURN.md`. Body `{ly_do, lan_giao}`; chỉ kho/chủ shop, CSRF; `failed -> returning`, giữ nguyên người giao, lịch sử giao/COD và không ghi `returned_at`.

## Khiếu nại

| Method và đường dẫn                                 | Làm gì                                    |
|-----------------------------------------------------|-------------------------------------------|
| POST `/api/khieu-nai`                               | Tạo khiếu nại (theo `complaint_window_hours`) |
| GET `/api/khieu-nai/du-dieu-kien`                   | Đơn/dòng đủ điều kiện (`so_gio`, `giao_thanh_cong_luc`, `han_khieu_nai`, `hien_tai_luc`, `du_dieu_kien`) và lý do |
| GET `/api/khieu-nai`                                | Khiếu nại của tôi                         |
| GET `/api/khieu-nai/{id}`                           | Chi tiết, phản hồi, kết quả               |
| POST `/api/khieu-nai/{id}/bo-sung`                  | Bổ sung ảnh/ghi chú                       |
| POST `/api/khieu-nai/{id}/rut`                      | Rút khiếu nại                             |
| GET `/api/quan-tri/khieu-nai`                       | Danh sách, lọc trạng thái                 |
| GET `/api/quan-tri/khieu-nai/{id}`                  | Chi tiết + đơn, lô, minh chứng            |
| POST `/api/quan-tri/khieu-nai/{id}/tiep-nhan`       | Tiếp nhận                                 |
| POST `/api/quan-tri/khieu-nai/{id}/yeu-cau-bo-sung` | Yêu cầu khách bổ sung                     |
| POST `/api/quan-tri/khieu-nai/{id}/giai-quyet`      | Duyệt/từ chối, hoàn tiền hoặc cấp voucher |
| GET `/api/quan-tri/khieu-nai/thong-ke`              | Thống kê, xuất báo cáo                    |

Chi tiết `khieu_nai` trong `GET /api/don-hang/{id}` dùng chung nguồn tính của `KhieuNaiRepository`/`KhieuNaiService` (`complaint_window_hours`, lần đầu vào `delivered` trong `order_status_history`, `NOW(3) <= han_khieu_nai`): `so_gio`, `giao_thanh_cong_luc` (ISO UTC), `han_khieu_nai` (ISO UTC), `hien_tai_luc` (ISO UTC), `trong_thoi_han`, `du_dieu_kien` (còn hạn và còn dòng chưa `blocks_new_claim=1`), `trang_thai_thoi_han` (`CHUA_GIAO` | `CON_HAN` | `HET_HAN` | `DA_CO_KHIEU_NAI` | `CHUA_XAC_DINH` | `KHONG_AP_DUNG`), `ly_do`, `da_gui[]` (`id`, `ly_do`, `trang_thai`, `tao_luc`, `so_tien_hoan`, `boi_thuong_luc`).

## Thông báo & cấu hình

| Method và đường dẫn                | Làm gì                     |
|------------------------------------|----------------------------|
| GET `/api/thong-bao`               | Hộp thông báo theo vai trò |
| GET `/api/thong-bao/so-chua-doc`   | Số chưa đọc ở chuông       |
| GET `/api/thong-bao/{id}`          | Chi tiết thông báo         |
| PATCH `/api/thong-bao/{id}/da-doc` | Đánh dấu đã đọc            |
| PATCH `/api/thong-bao/doc-tat-ca`  | Đọc tất cả                 |
| GET `/api/quan-tri/cau-hinh`       | Xem cấu hình cửa hàng      |
| PUT `/api/quan-tri/cau-hinh`       | Lưu cấu hình               |

## Nhóm cần chốt

1. "Loại cây" của sản phẩm và "giống cây" khi trồng có phải là một không?
2. Đăng nhập bằng số điện thoại nhưng OTP gửi về email: đăng ký có bắt buộc email không?
3. Dashboard chưa có chức năng nào, nên chưa có API.


## Ghi chú triển khai: đăng nhập web (form, không phải JSON)

Giao diện Thymeleaf dùng phiên và form có CSRF, chưa làm `/api/dang-nhap` trả token.

| Method và đường dẫn | Gửi | Kết quả |
|---|---|---|
| POST `/dang-nhap` | `username` (SĐT hoặc email), `password` | chuyển trang theo vai trò; sai thì `/dang-nhap?error` |
| POST `/dang-ky` | `fullName`, `phone`, `email`, `password`, `confirmPassword` | `/dang-nhap?registered` hoặc hiện lỗi tại ô |
| POST `/dang-xuat` | | `/dang-nhap?logout` |

Kích hoạt bằng OTP (xem `.sdd/specs/feat-auth-otp/SPEC.md`): GET và POST `/xac-nhan-otp`, POST `/xac-nhan-otp/gui-lai`.

## Ghi chú triển khai: danh mục, sản phẩm, giá, nhà cung cấp

Đã code theo đúng lời gọi của `static/js/shop-owner/*.js`; trả thẳng mảng hoặc đối tượng (không bọc `data`/`meta`, chưa phân trang ở server). Khác bảng trên:

| Đã code | Gửi |
|---|---|
| PATCH `/api/quan-tri/danh-muc/{id}` | `ten`, `mo_ta`, `thu_tu`, `hien_thi` (trường nào bỏ trống giữ nguyên) |
| PATCH `/api/quan-tri/nha-cung-cap/{id}` | `ten`, `sdt`, `dia_chi`, `hoat_dong`. `sdt` theo số Việt Nam: bắt đầu bằng 0, 10 hoặc 11 chữ số. 409 nếu trùng tên (không phân biệt hoa thường) hoặc trùng SĐT; `hoat_dong:false` bị 409 khi còn dòng phiếu mua chưa kiểm chất lượng. Hợp đồng (chỉ chủ shop): `hop_dong_url` (link https, tối đa 500 ký tự), `ngay_ky`, `het_han` (`yyyy-MM-dd`); bỏ trống thì giữ nguyên, gửi chuỗi rỗng `""` thì xóa; 400 nếu link không bắt đầu bằng `https://` hoặc `het_han` trước `ngay_ky` |
| GET, POST `/api/quan-tri/bien-the` | GET: không tham số trả mọi biến thể theo `id` tăng dần, `?san_pham_id=` chỉ lấy của một sản phẩm; mỗi dòng có `san_pham_id`, `ten_san_pham`. POST: `san_pham_id`, `so_luong`, `don_vi`, `gia` (tuỳ chọn, ghi cả lịch sử giá). PUT `/bien-the/{id}` cùng thân (`san_pham_id` bỏ qua), `gia` tuỳ chọn |
| GET `/api/quan-tri/gia?san_pham_id=`, POST `/api/quan-tri/gia` | `sku_id`, `gia` |
| PATCH `/api/quan-tri/san-pham/{id}/anh/{anhId}` | đặt ảnh đại diện |

Quyền: GET `/api/quan-tri/**` cho Shop Owner và Staff; ghi chỉ Shop Owner.

## Đã làm: giỏ hàng, đơn hàng, xuất kho, giao hàng

Khác bảng phía trên: số lượng và tiền theo JSON snake_case tiếng Việt; đã có voucher, điểm thưởng, thanh toán online qua VNPay; chưa có đơn Guest.

| Endpoint | Ai dùng | Nội dung |
|---|---|---|
| GET `/api/ho-so/tuy-chon-giao-hang` | khách | `{vung[{id,ten,phi_ship,mien_phi_tu,dung_khung_gio,so_ngay_chuan_bi}], khung_gio[{id,tu,den}]}` |
| GET `/api/ho-so/diem` | khách | `{soDu, daTich, daDung, diemMoiVnd, vndMoiDiem, tranPhanTram, diemXetHang, hangThanhVien:{ma,ten,heSo}}`; `soDu` có thể âm sau khi thu hồi điểm do hoàn đơn; `daTich` chỉ cộng `earn` trọn đời; điểm xét hạng = tổng `earn` trừ điểm bị thu hồi do hoàn đơn |
| GET `/api/ho-so/diem/lich-su` | khách | `{soDu, lichSu[{id, loai, diem, order_id, ma_don, thoi_diem}]}`; `adjust` âm gắn với đơn là điểm bị thu hồi khi hoàn |
| GET `/api/quan-tri/quy-tac-diem` | chỉ Shop Owner | `{diemMoiVnd, vndMoiDiem, tranPhanTram, hangThanhVien[]}`; mỗi hạng `{ma,ten,diemToiThieu,heSo}`; bốn hạng cố định, ngưỡng và hệ số đọc từ cấu hình shop |
| PUT `/api/quan-tri/quy-tac-diem` | chỉ Shop Owner | `{diem_moi_vnd, vnd_moi_diem, tran_phan_tram, hang_thanh_vien:[{ma,diem_toi_thieu,he_so}]}`; lưu cả quy tắc điểm và cấu hình hạng nguyên tử, hệ số từ x0,01 đến x10, ngưỡng tăng theo thứ tự và không vượt giới hạn số nguyên an toàn của JavaScript |
| GET `/api/voucher/cong-khai` | guest | Chỉ voucher không giới hạn hạng |
| GET `/api/voucher`, `/api/ho-so/voucher` | khách | Chỉ voucher phù hợp hạng hiện tại; `/api/ho-so/voucher` tự gồm voucher công khai chưa lưu; voucher bồi thường đúng người nhận luôn được giữ; voucher riêng khác vẫn xét hạng |
| POST `/api/voucher/{id}/luu` | khách | Endpoint lưu thủ công còn tương thích; voucher công khai không cần lưu để hiện trong kho/checkout |
| POST `/api/dat-hang/tinh-tam`, `/api/don-hang` | khách | Server kiểm tra lại hạng voucher trước khi tính tiền/đặt đơn |
| POST `/api/quan-tri/voucher` | Shop Owner | Body có thể thêm `hang_duoc_dung: ["silver","gold"]`; thiếu, `[]` hoặc đủ bốn mã = mọi hạng; response có `hang_duoc_dung` và `voucher_boi_thuong` |
| PATCH `/api/quan-tri/voucher/{id}` | Shop Owner | `hang_duoc_dung` thiếu = giữ cấu hình; `[]` hoặc đủ bốn mã = mọi hạng; voucher bồi thường không thể giới hạn theo hạng; `so_lan_toi_da_moi_khach` thiếu = giữ nguyên |
| GET/POST `/api/ho-so/dia-chi`, PATCH/DELETE `/{id}`, PATCH `/{id}/mac-dinh` | khách | Body thêm/sửa: `{ten_nguoi_nhan, sdt, dia_chi, vung_id}` |
| GET `/api/gio-hang` | khách | `{dong, can_hoi_gop, so_dong_gio_tam}`; mỗi dòng `{id, sku_id, combo_id, ten, so_luong, gia_luc_them, gia_hien_tai, con_ban, ton_kha_dung}` |
| POST `/api/gio-hang/dong` | khách | `{sku_id, so_luong}` cộng dồn; lỗi 409 nếu ngừng bán hoặc vượt tồn |
| PATCH/DELETE `/api/gio-hang/dong/{id}`, DELETE `/api/gio-hang`, POST `/api/gio-hang/chap-nhan-gia-moi` | khách | Đổi số lượng `{so_luong}`, xóa, xóa hết, nhận giá mới |
| POST `/api/don-hang` | khách | `{dia_chi_id, ngay_giao, phuong_thuc: cod|online, khoa_chong_trung, voucher_id?, diem_su_dung?}` -> `{id}`. Giữ tồn theo lô hạn gần nhất; không còn `khung_gio_id` |
| GET `/api/don-hang`, `/{id}` | khách | Danh sách; chi tiết kèm `dong[]` (`id`, `combo_id`, `variant_id`, `product_id`, `sku`, `ten`, `so_luong`, `don_gia`, `thanh_tien`, `co_the_danh_gia`, `da_danh_gia`), `lich_su[]` và `khieu_nai` (`so_gio`, `giao_thanh_cong_luc`, `han_khieu_nai`, `hien_tai_luc`, `trong_thoi_han`, `du_dieu_kien`, `trang_thai_thoi_han`, `ly_do`, `da_gui[]`) |
| POST `/api/don-hang/{id}/huy` `{ly_do}`, `/xac-nhan-da-nhan` | khách | Hủy khi chưa duyệt (nhả hàng); xác nhận khi đã giao |
| GET `/api/quan-tri/don-hang?trangThai=`, `/{id}` | shop, kho | Danh sách, chi tiết |
| POST `/api/quan-tri/don-hang/{id}/duyet`, `/tu-choi` `{ly_do}` | chủ shop | Từ chối nhả hàng đang giữ |
| GET `/api/quan-tri/hang-doi-xuat`, `/don-hang/{id}/phieu-nhat` | shop, kho | Đơn confirmed chờ xuất (ngay_dat ISO UTC, người nhận, SĐT, địa chỉ, phương thức/tổng tiền); dòng cần nhặt theo lô. Hàng đợi và danh sách vận đơn xếp orders.created_at DESC, orders.id DESC. |
| POST `/api/quan-tri/don-hang/{id}/xuat-kho` | kho | `{}` xác nhận xuất các lô/số lượng đang giữ trong DB, không quét QR; ghi phiếu xuất, đơn sang đã xuất kho, tạo vận đơn |
| GET `/api/quan-tri/van-don?trangThai=`, `/nhan-vien-giao-hang` | kho | Vận đơn (kèm `phan_cong_luc`, `ban_giao_luc`, `hen_lai_luc`, `yeu_cau_hoan_ly_do`, `yeu_cau_hoan_boi`, `yeu_cau_hoan_luc`); nhân viên giao đang hoạt động |
| POST `/api/quan-tri/van-don/{id}/phan-cong` | kho | `{nhan_vien_id}` |
| POST `/api/quan-tri/van-don/{id}/ban-giao` | shop, kho | `{nhan_vien_id, phan_cong_luc}` chụp từ hộp xác nhận (mốc ISO UTC đầy đủ); UPDATE chỉ khi người giao và mốc phân công còn khớp. Chuyển `assigned -> handed_over`, ghi `handed_over_at`; trả `{ok: true}`, thiếu/sai payload 400, thiếu vận đơn 404, đã đổi phân công/sai trạng thái/trùng 409 |
| POST `/api/quan-tri/van-don/{id}/giao-lai` | shop, kho | `{hen_lai_luc, ly_do, lan_giao}`; hẹn giờ tương lai cho vận đơn `failed -> rescheduled`, giữ nhân viên hiện tại, gửi thông báo cho người giao |
| POST `/api/quan-tri/van-don/{id}/hoan-kho` | shop, kho | `{ly_do, lan_giao}` (`ly_do` bắt buộc 1–500 ký tự, `lan_giao` > 0); chuyển `failed -> returning` nếu snapshot `lan_giao` và trạng thái khớp, lưu thông báo `delivery_return_requested` cho người giao trong cùng transaction; trả `{ok: true}`, sai input 400, thiếu vận đơn 404, sai trạng thái/snapshot cũ/trùng 409 |
| GET `/api/giao-hang` | nhân viên giao | Vận đơn của tôi (kèm `phan_cong_luc`, `ban_giao_luc`, `hen_lai_luc`, `yeu_cau_hoan_ly_do`, `yeu_cau_hoan_boi`, `yeu_cau_hoan_luc`) |
| GET `/api/quan-tri/van-don/{id}` | shop, kho | `{van_don, dong_hang[], lich_su[]}`; chi tiết vận đơn và lịch sử từng lần giao |
| GET `/api/giao-hang/{id}` | nhân viên giao | Cùng cấu trúc chi tiết; chỉ vận đơn được phân công cho chính người gọi, sai người/không tồn tại trả 404; xem được cả vận đơn đã giao |
| POST `/api/giao-hang/{id}/bat-dau`, `/hoan-tat` | nhân viên giao | `bat-dau`: chỉ từ `handed_over` hoặc `rescheduled` đã đến giờ của chính người giao (assigned/failed/trước giờ trả 409). `hoan-tat`: `{ket_qua: success|failed, ly_do_that_bai?, anh[], ghi_chu?, cod_thu?}`; thành công cần ảnh, COD bắt buộc cod_thu đúng tổng đơn từ DB; online/thất bại không gửi cod_thu. Sai tiền/thiếu ảnh trả 400, không đổi trạng thái; gửi trùng trả 409. Chi tiết: docs/NGOC-DELIVERY-COD.md |
| POST `/api/giao-hang/anh` | nhân viên giao | multipart `file` -> `{url}` |

Lịch sử chi tiết: `lan_giao`, `bat_dau`, `ket_thuc`, `ket_qua`, `ly_do_that_bai`, `cod_thu`, `anh[]`, `ghi_chu`, `nhan_vien`, xếp lần giao mới nhất trước. Mốc thời gian là ISO UTC có `Z`; giá trị chưa ghi nhận là `null`, ảnh chưa có là `[]`. `dong_hang[]` hỗ trợ cả SKU và combo. Màn chi tiết dùng `?id={id}` tại `/staff/giao-hang`, `/shop-owner/giao-hang` và `/field-staff/giao-hang`. Phạm vi và kiểm tra: `docs/NGOC-DELIVERY-DETAIL.md`.

## Báo cáo doanh thu & lãi/lỗ gộp (`/shop-owner/doanh-thu`)

| Endpoint | Ai dùng | Nội dung |
|---|---|---|
| GET `/api/quan-tri/doanh-thu?tu=YYYY-MM-DD&den=YYYY-MM-DD` | chỉ `SHOP_OWNER` | Báo cáo doanh thu thuần, giá vốn hàng bán, tổn thất hàng, lãi/lỗ gộp sau tổn thất, khối dòng tiền (`tiền thực thu`, `tiền thực hoàn`, `chờ hoàn`, `khách trả trước chưa giao`), khối phí vận chuyển tách riêng, cảnh báo thiếu/nghi sai giá vốn (`Chưa đủ dữ liệu giá vốn`), chi tiết `theo_ngay`, `theo_san_pham` (SKU, combo, hao hụt thô, `Chưa phân bổ`) và `truy_vet` về đơn hàng, lô, phiếu kho, phiếu hoàn. Kỳ mặc định 30 ngày gần nhất theo giờ `Asia/Ho_Chi_Minh`. Chi tiết quy tắc: [QUY-TAC-DOANH-THU.md](../QUY-TAC-DOANH-THU.md). |

Kiểm tra đầu vào và quyền:
- `canh_bao.gia_von_da_doi_soat` liệt kê `{ma_phieu, ma_lo, sku, gia_von_goc, gia_von_doi_soat}` cho lỗi g/kg đã xác minh bằng phiếu packing gốc cùng shop/lô/SKU trước đó. Tổng, chi tiết và giá trị đang giao dùng cùng giá đã đối soát; dữ liệu DB gốc không thay đổi. Sai lệch không có bằng chứng vẫn nằm trong cảnh báo thiếu/nghi sai giá vốn.
- Chỉ tài khoản có vai trò `SHOP_OWNER` đọc được (vai trò khác nhận `403`, chưa đăng nhập chuyển hướng `302`). Số liệu tự khóa theo `shop_id` của tài khoản đang đăng nhập.
- `tu`/`den` sai định dạng `YYYY-MM-DD`, `tu > den`, hoặc khoảng vượt quá `366` ngày trả `400`.

## Đánh giá sản phẩm (`/san-pham/{id}`, `/don-hang-cua-toi/{id}`, `/shop-owner/danh-gia`)

| Endpoint | Ai dùng | Nội dung |
|---|---|---|
| GET `/api/san-pham/{id}/danh-gia?trang=1` | công khai | Điểm trung bình 1 chữ số thập phân (`diem_trung_binh`, `null` khi chưa có đánh giá), `tong_danh_gia`, `danh_gia[]` (`id`, `nguoi_danh_gia`, `so_sao`, `noi_dung`, `tao_luc` ISO UTC; không lộ email/SĐT) và `meta` (`trang`, `kich_thuoc: 10`, `tong`, `tong_trang`), xếp `created_at DESC, id DESC`, chỉ lấy `is_hidden = 0` và `deleted_at IS NULL`. |
| POST `/api/danh-gia` | khách (`CUSTOMER`, CSRF) | `{dong_don_id, so_sao, noi_dung?}` -> `201 {id, dong_don_id, product_id, so_sao, noi_dung, tao_luc}`. Chỉ chủ đơn có đơn `completed` với dòng mua lẻ (`variant_id IS NOT NULL`, không hỗ trợ combo); `so_sao` nguyên `1..5`; `noi_dung` sau `trim()` tối đa 500 ký tự. Mỗi `(order_id, product_id)` chỉ đánh giá 1 lần (kể cả khi đã bị Shop ẩn hoặc mua nhiều biến thể cùng sản phẩm trong một đơn). |
| GET `/api/quan-tri/danh-gia?trang=1&trangThai=` | chỉ `SHOP_OWNER` | Danh sách phân trang phía server (`trangThai`: `''`, `hien`, `an`), kèm `san_pham_id`, `ten_san_pham`, `order_id`, `ma_don`, `khach_hang`, `so_sao`, `noi_dung`, `tao_luc`, `bi_an`, `ly_do_an`, `nguoi_kiem_duyet`, `kiem_duyet_luc` và `meta`. |
| POST `/api/quan-tri/danh-gia/{id}/an` | chỉ `SHOP_OWNER` (CSRF) | `{ly_do}` (`trim()` 1..500 ký tự) -> cập nhật `is_hidden = 1`, `moderated_by`, `moderated_at`, `moderation_reason`. |
| POST `/api/quan-tri/danh-gia/{id}/hien` | chỉ `SHOP_OWNER` (CSRF) | `{}` -> khôi phục `is_hidden = 0`, lưu người thao tác và thời điểm hiện lại, cập nhật lại điểm trung bình công khai. |

Migration bắt buộc trước khi chạy chức năng đánh giá trên DB mới từ snapshot cũ: `tools/db/20261216-reviews-order-product.sql` (hoặc `tools/db/UpdateReviewsSchema.java --apply`).

Delivery reschedule rule (16/12/2026): latest attempt failure_reason_code=refused blocks POST /api/quan-tri/van-don/{id}/giao-lai with 409. Shipment responses include ly_do_that_bai from the latest attempt. Return-to-stock remains available.

Refund shipping (16/12/2026): complete order coverage and reason damaged/spoiled/wrong_item/missing allow the entire paid order total including ship. Otherwise complaint cap excludes ship. Amounts above goods cap must equal full order total. Eligible candidates expose tien_hang and phi_ship_hoan. complaints.refund_amount stores goods component; order_refunds.amount stores total transfer. Existing one-refund/order and compensated guards still apply.
