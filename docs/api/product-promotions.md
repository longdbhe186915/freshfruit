# Khuyến mãi của Shop Owner

Trang `/shop-owner/khuyen-mai` dùng API `/api/quan-tri/khuyen-mai`. Chỉ SHOP_OWNER được truy cập. Mọi yêu cầu ghi cần CSRF. Thời gian là giờ Việt Nam, mốc kết thúc không tính vào lịch.

| Phương thức và đường dẫn tương đối | Nội dung |
|---|---|
| GET | Trả `bien_the` của shop kèm giá gốc, giá đang bán, hạn dùng và `su_kien` gồm lịch mới và cũ. |
| POST | Tạo một sự kiện cho nhiều SKU, trả `{id}`. |
| PUT /{id} | Sửa sự kiện chưa bắt đầu, gửi như POST kèm `phien_ban`. |
| PATCH /{id}/thoi-gian | Gửi `{bat_dau,ket_thuc,phien_ban}` cho lịch đang chạy. Cả hai mốc được sửa nếu lịch vẫn đang chạy. |
| DELETE /{id}?phien_ban=... | Chỉ xóa lịch chưa bắt đầu. |
| POST /{id}/ket-thuc | Gửi `{phien_ban}` để kết thúc sớm, giữ mốc dự kiến. |

Ví dụ tạo sự kiện

```json
{
  "ten": "Tết",
  "bat_dau": "2027-02-05T08:00",
  "ket_thuc": "2027-02-12T22:00",
  "so_tien_giam": 5000,
  "bien_the": [{"id": 11}, {"id": 17, "so_tien_giam": 8000}]
}
```

Mức giảm riêng thay mức chung cho biến thể đó. Lấy giá gốc trừ mức giảm, không cộng dồn. Tên dịp có sẵn hoặc tự nhập, không liên kết chiến dịch. Khi tạo hoặc sửa danh sách, mỗi biến thể cần giá bán, hàng đủ bán và danh mục hiển thị. Bỏ qua chính sự kiện đang sửa khi kiểm tra trùng thời gian theo sản phẩm. Hai khoảng liền nhau được phép.

Trả 400 khi tên, thời gian, danh sách hoặc tiền sai. Trả 403 khi thiếu quyền hoặc CSRF, 404 khi không thuộc shop, 409 khi thiếu hàng hoặc giá, trùng lịch, sai phiên bản hoặc trạng thái. Mọi thay đổi của một sự kiện cùng transaction. Lỗi nghiệp vụ có errorCode, message, requestId và field nếu có.

## Dữ liệu trả về

- `bien_the` có `id`, `san_pham_id`, `ten`, `sku`, `quy_cach`, `gia_goc`, `gia_dang_ban`, `han_gan_nhat`, `sap_het_han`. Hạn trống khi không đủ điều kiện tạo lịch. Giá đang bán tính tại thời điểm đọc.
- `su_kien` có `id`, `ten`, `bat_dau`, `ket_thuc`, `ket_thuc_du_kien`, `so_tien_giam`, `phien_ban` và các dòng `bien_the` gồm ID và số tiền giảm thực tế. Kết thúc sớm giữ mốc ban đầu trong `ket_thuc_du_kien`. Khi ghi thành công, tải lại để lấy phiên bản mới.
- `GET /api/trang-chu` giữ `khuyen_mai` và `khuyen_mai_sap_dien_ra`. Mỗi dòng sắp giảm có `san_pham_id`, `sku_id`, `ten` sản phẩm, `anh`, `quy_cach`, `gia`, `gia_du_kien`, `bat_dau`, `ket_thuc`. Hai mốc công khai là ISO UTC. Giỏ và thanh toán dùng cùng lịch với Shop Owner.

## Tương thích lịch đơn

Trong `GET /api/quan-tri/bien-the`, chỉ chủ shop nhận thông tin `khuyen_mai`. Ưu tiên lịch đang chạy, rồi lịch sắp tới gần nhất, cuối cùng là lịch đã hết hạn gần nhất. Dùng API sự kiện để đọc đủ các lịch.

API cũ `/api/quan-tri/bien-the/{id}/khuyen-mai` chỉ thao tác lịch đơn. PUT nhận tên, giờ, số tiền và phiên bản lịch đơn nếu có. DELETE kèm `?phien_ban=...` chỉ xóa trước giờ bắt đầu. POST `/ket-thuc` nhận `{phien_ban}` để kết thúc sớm. Khi ghi vẫn kiểm tra trùng theo sản phẩm.
