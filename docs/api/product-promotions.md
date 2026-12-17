# Khuyến mãi theo quy cách

[Đặc tả](../../.sdd/specs/feat-product-promotions/SPEC.md) · [Danh mục API](CRMS-API.md#giảm-giá-theo-quy-cách)

## Hành vi hiện tại trên nhánh Hieu

- `GET /shop-owner/khuyen-mai` mở màn quản lý của `SHOP_OWNER`. Giao diện lấy sản phẩm từ `GET /api/quan-tri/san-pham` và quy cách từ `GET /api/quan-tri/bien-the`. API quy cách dùng chung với nhân viên. Chủ shop nhận thêm `han_gan_nhat` và `sap_het_han` để ưu tiên hàng cận hạn.
- Mỗi quy cách có `gia` gốc và `khuyen_mai` bằng null hoặc lịch gồm `so_tien_giam`, `bat_dau`, `ket_thuc` và các trường bên dưới. Giờ nhập theo Việt Nam, định dạng `yyyy-MM-ddTHH:mm`. Giá giảm áp dụng từ giờ bắt đầu đến trước giờ kết thúc.
- Chỉ tạo hoặc sửa lịch khi có hàng đủ bán. `han_gan_nhat` trống nghĩa là không có lô đạt, còn hạn và đủ ít nhất một đơn vị của quy cách đang bán. Máy chủ kiểm tra lại khi lưu. Không yêu cầu tồn khi xóa hoặc kết thúc sớm.
- `GET /api/trang-chu` trả `khuyen_mai` và `khuyen_mai_sap_dien_ra`. Mỗi dòng sắp giảm có `san_pham_id`, `sku_id`, `ten` sản phẩm, `anh`, `quy_cach`, `gia`, `gia_du_kien`, `bat_dau`, `ket_thuc`. Hai mốc này là ISO UTC. Không công khai hạn lô trong danh sách này.

## Quản lý lịch của Shop Owner

Giữ nguyên đường dẫn theo ID quy cách. Mọi thao tác ghi yêu cầu `SHOP_OWNER` và CSRF. Chỉ thay đổi dữ liệu lịch của shop. Không đổi API giá công khai, giỏ hàng, đơn hàng hoặc voucher.

### Đọc lịch

Trong `GET /api/quan-tri/bien-the`, chỉ chủ shop nhận thông tin `khuyen_mai` khi có lịch.

| Trường | Ý nghĩa |
|---|---|
| `ten` | Tên khuyến mãi. Lịch cũ thiếu tên dùng `Khuyến mãi · <SKU>` khi hiển thị. |
| `phien_ban` | Chuỗi do máy chủ cấp, thay đổi sau mỗi lần ghi. Dùng để phát hiện form cũ. |
| `ket_thuc_du_kien` | Mốc kết thúc gốc nếu kết thúc sớm, còn lại null. `ket_thuc` luôn là mốc thực tế để tính giá. |

### Tạo và sửa

`PUT /api/quan-tri/bien-the/{id}/khuyen-mai`

```json
{
  "ten": "Cuối tuần · Nho 500 g",
  "so_tien_giam": 5000,
  "bat_dau": "2026-12-19T09:00",
  "ket_thuc": "2026-12-19T12:00",
  "phien_ban": null
}
```

- Gửi `phien_ban` null hoặc bỏ qua khi SKU chưa có lịch. Nếu đã có lịch, gửi phiên bản vừa đọc. Chỉ sửa trước giờ bắt đầu. Lịch đang chạy không được thay thế. Nếu lịch đã kết thúc, tạo lịch kế tiếp và lưu bản cũ trong cùng transaction.
- `ten` bắt buộc, 1–100 ký tự sau khi cắt khoảng trắng đầu cuối. `so_tien_giam` là số nguyên đồng từ 1 đến giá gốc. Mốc kết thúc phải sau mốc bắt đầu và sau hiện tại. Không nhận giá sau giảm hay mốc kết thúc dự kiến từ giao diện để tính giá.

### Xóa và kết thúc sớm

| Yêu cầu sau xác nhận | Điều kiện và kết quả |
|---|---|
| `DELETE /api/quan-tri/bien-the/{id}/khuyen-mai?phien_ban=...` | Chỉ xóa lịch chưa bắt đầu. Nếu vừa đến giờ bắt đầu, trả 409 và hướng dẫn kết thúc sớm. |
| `POST /api/quan-tri/bien-the/{id}/khuyen-mai/ket-thuc` với JSON `{"phien_ban":"..."}` | Chỉ áp dụng với lịch đang chạy. Ghi giờ máy chủ làm mốc kết thúc thực tế và giữ lại mốc dự kiến. Không thay đổi đơn đã chốt. |

### Phản hồi

Ghi thành công trả 200 `{"ok":true}`. Tải lại danh sách để lấy lịch và phiên bản mới. Khi hủy, giao diện không gửi yêu cầu.

| HTTP | Tình huống |
|---|---|
| 400 | Tên, tiền, thời gian sai định dạng hoặc dữ liệu vượt sức chứa bản ghi. |
| 403 | Thiếu quyền ghi hoặc CSRF không hợp lệ. |
| 404 | SKU không tồn tại trong shop. |
| 409 | Thiếu giá bán, không còn hàng đủ bán khi tạo hoặc sửa, thao tác sai trạng thái, phiên bản thiếu khi đã có lịch hoặc không còn khớp. Tải lại trước khi thử lại. |

Lỗi nghiệp vụ trả `errorCode`, `message`, `requestId` và `field` nếu có. Khi có lỗi lưu trữ, rollback và báo lỗi theo cơ chế xử lý chung, không trả SQL hay stack trace.
