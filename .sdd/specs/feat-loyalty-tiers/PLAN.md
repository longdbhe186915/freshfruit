# Plan: Hạng thành viên theo điểm

## Lớp và luồng

- `PointConfigRepository`: đọc/ghi cấu hình bốn hạng (ngưỡng cho Bạc/Vàng/Kim Cương và hệ số cho cả bốn hạng) trong `app_settings`; dùng mặc định khi thiếu khóa, báo lỗi nếu dữ liệu hiện có sai.
- `PointConfigService` / `PointConfigController` / `PointRuleRequest`: xác thực bốn hạng cố định, ngưỡng tăng nghiêm ngặt và hệ số x0,01–x10; GET/PUT cấu hình nguyên tử, chỉ Shop Owner.
- `RewardPointRepository`: truy vấn tổng `earn` dương theo khách làm điểm xét hạng.
- `RewardPointService`: xác định hạng theo điểm xét hạng; khi đơn hoàn tất cộng `floor(tiền_hàng_thực_trả × hệ_số / points_earn_per_amount)`, giữ idempotency và không sửa giao dịch cũ.
- `RewardPointController` / `diem-thuong.js` / `diem-thuong.html`: trả và hiển thị tên hạng, hệ số, điểm xét hạng của khách đang đăng nhập.
- `cau-hinh-diem.js`: hiển thị và lưu ngưỡng/hệ số trên màn cấu hình điểm hiện có.

## Dữ liệu và transaction

- Đọc/ghi `app_settings` theo `shop_id`; đọc `loyalty_transactions`; không sửa schema hoặc SQL.
- Lưu cấu hình gốc và hạng bằng transaction hiện có của `PointConfigService`.
- Cộng điểm vẫn nằm trong transaction hoàn tất đơn của `OrderService`; sổ điểm chỉ thêm giao dịch `earn`.

## Kiểm thử

- Unit test cấu hình: mặc định, ngưỡng không tăng, hệ số biên/ngoài biên và ghi đủ cấu hình.
- Unit test điểm: hạng theo `earn` trọn đời, loại trừ refund/adjust/redeem, hệ số được áp dụng trước khi làm tròn xuống, hạng mới áp dụng từ đơn tiếp theo, cộng trùng không tạo giao dịch mới.
- Controller/API test xác nhận hợp đồng và quyền hiện có; JS test cho render/submit cấu hình và hiển thị hạng khách.
- Chạy test Maven mục tiêu và test JS; sau đó chạy `mvn -o verify -DexcludedGroups=db` nếu môi trường cho phép.
