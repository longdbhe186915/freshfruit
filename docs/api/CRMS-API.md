# API dự án CRMS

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
| GET `/api/mua` ★                                         | Danh sách mùa xuân/hạ/thu/đông                    |
| GET `/api/quan-tri/san-pham` ★                           | Danh sách quản lý: phân trang, tìm, lọc           |
| GET `/api/quan-tri/san-pham/{id}`                        | Chi tiết để sửa                                   |
| POST `/api/quan-tri/san-pham`                            | Thêm sản phẩm (check trùng tên trong danh mục)    |
| PUT `/api/quan-tri/san-pham/{id}`                        | Sửa sản phẩm                                      |
| PATCH `/api/quan-tri/san-pham/{id}/trang-thai`           | Bật / tắt bán (trả lý do nếu bị chặn)             |
| POST `/api/quan-tri/san-pham/{id}/anh`                   | Gắn ảnh vào sản phẩm                              |
| DELETE `/api/quan-tri/san-pham/{id}/anh/{anhId}`         | Xóa ảnh                                           |
| PATCH `/api/quan-tri/san-pham/{id}/anh/{anhId}/dai-dien` | Đặt ảnh đại diện                                  |
| PUT `/api/quan-tri/san-pham/{id}/mua`                    | Gắn mùa cho sản phẩm                              |
| GET `/api/quan-tri/loai-cay`                             | Danh sách loại cây (tính hạn dùng)                |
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
| GET `/api/quan-tri/nha-cung-cap`                   | Danh sách nhà cung cấp                                                                       |
| POST `/api/quan-tri/nha-cung-cap`                  | Thêm (check trùng SĐT)                                                                       |
| PUT `/api/quan-tri/nha-cung-cap/{id}`              | Sửa                                                                                          |
| PATCH `/api/quan-tri/nha-cung-cap/{id}/trang-thai` | Ngừng nhà cung cấp                                                                           |
| GET `/api/quan-tri/phieu-mua`                      | Danh sách, lọc theo NCC / ngày                                                               |
| GET `/api/quan-tri/phieu-mua/{id}`                 | Chi tiết phiếu mua                                                                           |
| POST `/api/quan-tri/phieu-mua`                     | Lập phiếu, tự sinh lô MN + QR                                                                |
| GET `/api/quan-tri/lo` ★                           | Danh sách lô, lọc nguon (THU_HOACH/MUA_NGOAI), trạng thái, sắp hết hạn, mã, sản phẩm, mùa vụ |
| GET `/api/quan-tri/lo/{id}` ★                      | Chi tiết lô: nguồn gốc, kg đạt, đã đóng, hạn, người thu hoạch, ảnh, lịch sử xử lý            |
| POST `/api/quan-tri/lo/{id}/kiem-tra`              | Ghi kg đạt / không đạt                                                                       |
| GET `/api/quan-tri/lo/lich-su-khoa`                | Lịch sử khóa lô                                                                              |
| POST `/api/quan-tri/tac-vu/khoa-lo-het-han` ★      | Chạy khóa lô hết hạn                                                                         |

## Kho, đóng gói, xuất kho

| Method và đường dẫn                                     | Làm gì                                        |
|---------------------------------------------------------|-----------------------------------------------|
| GET `/api/quan-tri/ton-kho/tong-quan`                   | SKU tồn thấp, số đơn chờ xuất, lô sắp hết hạn |
| GET `/api/quan-tri/ton-kho?sku=&loId=`                  | Tồn thực tế / đang giữ / khả dụng             |
| POST `/api/quan-tri/phieu-kho/dong-goi`                 | Đóng gói theo SKU + lô, tăng tồn              |
| POST `/api/quan-tri/phieu-kho/hao-hut`                  | Ghi hao hụt                                   |
| POST `/api/quan-tri/phieu-kho/huy`                      | Phiếu hủy, trừ tồn                            |
| POST `/api/quan-tri/phieu-kho/dieu-chinh`               | Điều chỉnh tồn theo thực đếm                  |
| GET `/api/quan-tri/phieu-kho` ★                         | Danh sách phiếu kho, lọc loại                 |
| GET `/api/quan-tri/phieu-kho/{id}`                      | Chi tiết phiếu kho                            |
| GET `/api/quan-tri/hang-doi-xuat`                       | Đơn đã duyệt chờ xuất                         |
| GET `/api/quan-tri/hang-doi-xuat/{donHangId}`           | Hàng cần lấy theo đơn (SKU, lô, SL)           |
| POST `/api/quan-tri/hang-doi-xuat/{donHangId}/quet-qr`  | Đối chiếu SKU + lô                            |
| POST `/api/quan-tri/hang-doi-xuat/{donHangId}/doi-lo`   | Đổi lô hợp lệ                                 |
| POST `/api/quan-tri/hang-doi-xuat/{donHangId}/hoan-tat` | Lập phiếu xuất, trừ tồn, đơn Đã xuất kho      |
| POST `/api/quan-tri/phieu-kho/hoan-ve`                  | Nhận hàng hoàn, nhập lại hàng đạt             |

## Cửa hàng công khai

| Method và đường dẫn               | Làm gì                                          |
|-----------------------------------|-------------------------------------------------|
| GET `/api/trang-chu`              | Thông tin shop, danh mục, nổi bật, đang vào mùa |
| GET `/api/san-pham`               | Duyệt, tìm (tuKhoa), lọc, sắp xếp, phân trang   |
| GET `/api/san-pham/{id}`          | Chi tiết, biến thể, giá, tồn khả dụng           |
| GET `/api/tim-kiem/goi-y?tuKhoa=` | Gợi ý khi gõ                                    |
| GET `/api/tim-kiem/de-xuat`       | Sản phẩm đề xuất khi mở ô tìm                   |
| GET `/api/chien-dich`             | Chiến dịch đang diễn ra                         |
| GET `/api/chien-dich/{id}`        | Chi tiết chiến dịch                             |
| GET `/api/combo`                  | Combo đang bán                                  |
| GET `/api/combo/{id}`             | Chi tiết combo, so giá mua lẻ                   |
| GET `/api/cua-hang/trang-thai` ★  | Cửa hàng đang mở/đóng                           |

## Giỏ hàng, đặt hàng, thanh toán

| Method và đường dẫn                              | Làm gì                                                                        |
|--------------------------------------------------|-------------------------------------------------------------------------------|
| GET `/api/gio-hang`                              | Xem giỏ, báo đổi giá / ngừng bán                                              |
| POST `/api/gio-hang/dong`                        | Thêm SKU hoặc combo                                                           |
| PATCH `/api/gio-hang/dong/{id}`                  | Sửa số lượng                                                                  |
| DELETE `/api/gio-hang/dong/{id}`                 | Xóa dòng                                                                      |
| DELETE `/api/gio-hang`                           | Xóa toàn bộ giỏ                                                               |
| POST `/api/gio-hang/dong/{id}/chap-nhan-gia-moi` | Chấp nhận giá mới                                                             |
| GET `/api/dat-hang/khung-gio`                    | Khung giờ giao còn chỗ                                                        |
| POST `/api/dat-hang/tinh-tam`                    | Kiểm giỏ, phí ship, voucher, điểm, tổng tiền (gọi khi mở và khi đổi lựa chọn) |
| POST `/api/don-hang`                             | Đặt đơn (chống trùng)                                                         |
| GET `/api/don-hang` ★                            | Đơn của tôi + lịch sử mua (gomDonGuest=true để lấy đơn Guest trùng SĐT)       |
| GET `/api/don-hang/{id}` ★                       | Chi tiết + timeline, hạn giữ hàng (cả màn đặt thành công)                     |
| POST `/api/don-hang/{id}/huy`                    | Hủy đơn                                                                       |
| POST `/api/don-hang/{id}/xac-nhan-da-nhan`       | Xác nhận đã nhận                                                              |
| POST `/api/thanh-toan/tao-link`                  | Tạo link thanh toán, dùng cả khi trả lại (hủy giao dịch cũ)                   |
| POST `/api/thanh-toan/ipn`                       | Cổng thanh toán gọi về (kiểm chữ ký)                                          |
| GET `/api/thanh-toan/ket-qua`                    | Kết quả đọc từ DB                                                             |
| GET `/api/quan-tri/don-hang?trangThai=` ★        | Danh sách đơn theo trạng thái (chờ duyệt, đã xuất...)                         |
| GET `/api/quan-tri/don-hang/{id}` ★              | Chi tiết đơn, khách, thanh toán                                               |
| POST `/api/quan-tri/don-hang/{id}/duyet`         | Duyệt đơn                                                                     |
| POST `/api/quan-tri/don-hang/{id}/tu-choi`       | Từ chối đơn kèm lý do                                                         |
| GET `/api/quan-tri/ngoai-le`                     | Giao dịch ngoại lệ                                                            |
| POST `/api/quan-tri/ngoai-le/{id}/xu-ly`         | Đánh dấu đã xử lý                                                             |
| POST `/api/quan-tri/tac-vu/huy-don-qua-han`      | Chạy ngay hủy đơn quá hạn                                                     |
| POST `/api/quan-tri/tac-vu/tu-hoan-tat-don`      | Chạy ngay tự hoàn tất đơn                                                     |

## Voucher, điểm, combo, chiến dịch

| Method và đường dẫn                              | Làm gì                                           |
|--------------------------------------------------|--------------------------------------------------|
| GET `/api/voucher` ★                             | Voucher đang phát của shop                       |
| POST `/api/voucher/{id}/luu`                     | Lưu voucher vào kho                              |
| GET `/api/ho-so/voucher` ★                       | Kho voucher cá nhân (trang tài khoản + checkout) |
| GET `/api/ho-so/diem` ★                          | Số dư điểm                                       |
| GET `/api/ho-so/diem/lich-su`                    | Lịch sử cộng/trừ/hoàn điểm                       |
| GET `/api/quan-tri/voucher`                      | Danh sách, lọc, tìm voucher                      |
| GET `/api/quan-tri/voucher/{id}`                 | Chi tiết voucher                                 |
| POST `/api/quan-tri/voucher`                     | Tạo voucher (kể cả voucher riêng)                |
| PUT `/api/quan-tri/voucher/{id}`                 | Sửa voucher                                      |
| PATCH `/api/quan-tri/voucher/{id}/trang-thai`    | Bật / tạm dừng / kết thúc                        |
| GET `/api/quan-tri/voucher/{id}/thong-ke`        | Thống kê lượt lưu, dùng, tổng giảm               |
| GET `/api/quan-tri/quy-tac-diem`                 | Xem quy tắc tích điểm                            |
| PUT `/api/quan-tri/quy-tac-diem`                 | Lưu quy tắc tích điểm                            |
| GET `/api/quan-tri/combo`                        | Danh sách combo                                  |
| GET `/api/quan-tri/combo/{id}`                   | Chi tiết combo                                   |
| POST `/api/quan-tri/combo`                       | Tạo combo                                        |
| PUT `/api/quan-tri/combo/{id}`                   | Sửa combo                                        |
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

## Khiếu nại

| Method và đường dẫn                                 | Làm gì                                    |
|-----------------------------------------------------|-------------------------------------------|
| POST `/api/khieu-nai`                               | Tạo khiếu nại (trong 24h)                 |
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

## Đánh giá

| Method và đường dẫn                           | Làm gì                                    |
|-----------------------------------------------|-------------------------------------------|
| GET `/api/san-pham/{id}/danh-gia`             | Đánh giá công khai, lọc sao/ảnh           |
| POST `/api/danh-gia`                          | Viết đánh giá                             |
| PATCH `/api/danh-gia/{id}`                    | Sửa đánh giá (7 ngày)                     |
| DELETE `/api/danh-gia/{id}`                   | Xóa mềm đánh giá                          |
| GET `/api/quan-tri/danh-gia`                  | Danh sách đánh giá để phản hồi/kiểm duyệt |
| POST `/api/quan-tri/danh-gia/{id}/phan-hoi`   | Phản hồi công khai                        |
| POST `/api/quan-tri/danh-gia/{id}/kiem-duyet` | Ẩn đánh giá vi phạm                       |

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
