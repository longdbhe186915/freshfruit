# Baseline test tự động theo luồng (18/12/2026 13:30)

Lệnh: `mvn -o test`. Kết quả: 541 test, 103 lớp, 0 Failures, 70 Errors, 23 lớp lỗi. BUILD FAILURE.

## Nguyên nhân 70 lỗi
Cả 70 lỗi là `Communications link failure` khi test nối DB. Không có test nào fail vì logic.
Lần chạy lúc 12:00 cùng lệnh chỉ có 13 lỗi (2 Failures, 11 Errors), nên DB nối được lúc đó và mất nối lúc 13:29.
MySQL local (`MySQL80`) vẫn chạy, cổng 3306 mở. Chưa xác định DB mà test trỏ tới (không đọc `application-local.yml`).
Kiểm tra mạng: `Invoke-WebRequest https://railway.app` lỗi `Could not create SSL/TLS secure channel`.

## Theo phase (test chạy / qua / lỗi)
| Phase | Test | Qua | Lỗi | Lớp lỗi |
|---|---|---|---|---|
| 2 Xác thực, tài khoản | 68 | 67 | 1 | 1 |
| 3 Catalog, trang khách | 83 | 80 | 3 | 2 |
| 4 Giỏ hàng, đặt hàng, thanh toán | 162 | 146 | 16 | 6 |
| 5 Xử lý đơn, kho, giao hàng | 64 | 49 | 15 | 5 |
| 6 Sản phẩm, NCC, nhập hàng, tồn kho | 47 | 39 | 8 | 4 |
| 7 Khiếu nại, hoàn tiền, đánh giá | 48 | 30 | 18 | 3 |
| 8 Canh tác, báo cáo, thông báo | 69 | 60 | 9 | 2 |

Số "Lỗi" là test cần DB. Test không cần DB đều qua.

## Chưa làm
- Test tay trên giao diện (mọi phase): cần app chạy trên schema test `freshfruit_etest`, chưa tạo được (cần mật khẩu MySQL của người dùng).
- Chạy lại sau khi DB nối lại để có số liệu thật của phần DB.
