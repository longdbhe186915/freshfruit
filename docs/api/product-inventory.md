# API Product và Inventory (đề xuất từ FE, chưa duyệt, backend chưa có)

Đường dẫn và method theo đặc tả. Tên trường do FE đặt, backend đổi thì sửa JS tương ứng.

## Quy ước chung

- Mọi response, kể cả POST/PATCH/PUT/DELETE, trả JSON (ít nhất `{}`). Không trả JSON, FE coi là lỗi.
- Lỗi: `{errorCode, message, requestId, field?}`. `message` tiếng Việt, nêu lý do. `field` trùng tên ô nhập (vd. `ten`, `dong[0].don_gia`) để hiện lỗi tại ô.
- Danh sách trả mảng đầy đủ; FE lọc và phân trang. Ngày `yyyy-MM-dd` hoặc ISO 8601 giờ Việt Nam. Tiền là số nguyên đồng.
- Ảnh QR do server sinh, trả trong `qr_url`.

## Endpoint

| Method và đường dẫn | Gửi | Nhận |
|---|---|---|
| GET `/api/ton-kho/tong-quan` | | `{sku_ton_thap, lo_sap_het_han, don_cho_xuat}` |
| GET `/api/danh-muc` | | `[{id, ten, mo_ta, so_san_pham, hien_thi, thu_tu}]` |
| POST `/api/danh-muc` | `{ten, mo_ta}` | |
| PATCH `/api/danh-muc/{id}` | một phần của `{ten, mo_ta, hien_thi, thu_tu}` | |
| GET `/api/san-pham` | | `[{id, ten, danh_muc_id, ten_danh_muc, loai_cay_id, so_bien_the_dang_ban, dang_ban, anh_dai_dien}]` |
| GET `/api/san-pham/{id}` | | thêm `mo_ta, mua: [ma], anh: [{id, url, dai_dien}]` |
| POST `/api/san-pham`, PUT `/api/san-pham/{id}` | `{ten, danh_muc_id, loai_cay_id, mo_ta, mua}` | |
| PATCH `/api/san-pham/{id}/trang-thai` | `{dang_ban}` | |
| POST `/api/san-pham/{id}/anh` | multipart `file` | |
| PATCH, DELETE `/api/san-pham/{id}/anh/{anhId}` | PATCH `{dai_dien: true}` | |
| GET `/api/loai-cay`, GET `/api/mua` | | `[{id, ten}]`, `[{ma, ten}]` |
| GET `/api/don-vi-can` | | `[{ma, ten, he_so}]` |
| GET `/api/bien-the?san_pham_id=` | | `[{id, sku, so_luong, don_vi, gia, ton, dang_ban, co_phat_sinh}]` |
| POST `/api/bien-the`, PUT `/api/bien-the/{id}` | `{san_pham_id (POST), so_luong, don_vi}` | |
| PATCH `/api/bien-the/{id}/trang-thai` | `{dang_ban}` | |
| GET `/api/gia?san_pham_id=` | | `[{sku, gia_cu, gia_moi, thoi_diem, nguoi_doi}]` |
| POST `/api/gia` | `{sku_id, gia}` | lỗi giá thấp kèm `gia_toi_thieu` |
| GET, POST `/api/nha-cung-cap`, PATCH `/api/nha-cung-cap/{id}` | `{ten, sdt, dia_chi, hoat_dong}` | `[{id, ten, sdt, dia_chi, hoat_dong}]` |
| GET `/api/phieu-mua` | | `[{id, ma, ncc_id, ten_ncc, ngay, tong_tien}]` |
| POST `/api/phieu-mua` | `{ncc_id, dong: [{san_pham_id, khoi_luong_kg, don_gia, ngay_thu_hoach, han_dung, ma_lo_ncc}]}` | `{id}` |
| GET `/api/phieu-mua/{id}` | | `{id, ma, ten_ncc, ngay, dong: [{id, ten_san_pham, khoi_luong_kg, don_gia, ngay_thu_hoach, han_dung, ma_lo_ncc, lo_id, ma_lo, qr_url, kg_dat, kg_khong_dat, ly_do}]}` |
| PATCH `/api/phieu-mua/dong/{id}` | `{kg_dat, kg_khong_dat, ly_do}` | |
| GET `/api/lo` | | `[{id, ma_lo, ten_san_pham, nguon: thu_hoach/mua_ngoai, han_dung, kg_dat, kg_da_dong, dat, sap_het_han, can_huy, bi_khoa, sku: [{id, sku, kg_moi_don_vi}]}]` |
| GET `/api/lo/{id}` | | thêm `ten_nguon, ngay_thu_hoach, gia_nhap_kg, lich_su_khoa: [{thoi_diem, ly_do}]` |
| PATCH `/api/lo/{id}` | `{gia_nhap_kg}` | |
| GET `/api/lo/{id}/tem?sku_id=` | | `{ma_lo, sku, ten_san_pham, han_dung, qr_url}` |
| POST `/api/quan-tri/tac-vu/khoa-lo-het-han` | `{}` | `{so_lo_khoa}` |
| GET `/api/ton-kho` | | `[{sku_id, sku, ten_san_pham, lo_id, ma_lo, thuc_te, dang_giu, ton_thap}]` |
| POST `/api/phieu-kho` | `{loai: dong_goi, lo_id, sku_id, so_luong}`, `{loai: hao_hut, lo_id, khoi_luong_kg, ly_do}`, `{loai: huy, lo_id, sku_id, so_luong, ly_do}`, `{loai: dieu_chinh, lo_id, sku_id, so_dem, ly_do}` | |
| GET `/api/phieu-kho?loai=` | | `[{id, ma, loai, ngay, nguoi_lap, ma_don}]`; `loai`: dong_goi, nhap, giu, nha, xuat, huy, hao_hut, dieu_chinh, khoa_lo, hoan_ve |
| GET `/api/phieu-kho/{id}` | | thêm `ly_do, dong: [{sku_id, sku, lo_id, ma_lo, so_luong, khoi_luong_kg, da_hoan}]` |
| POST `/api/phieu-kho/hoan-ve` | `{phieu_xuat_id, dong: [{sku_id, lo_id, so_luong_nhan, so_luong_dat}], ghi_chu}` | |
| GET `/api/hang-doi-xuat` | | `[{don_id, ma_don, khach, ngay_giao, so_dong, phieu_nhat_id}]` |
| POST `/api/phieu-nhat` | `{don_id}` | `{id}` |
| GET `/api/phieu-nhat/{id}` | | `{id, ma_don, ngay_giao, dong: [{id, sku, ten_san_pham, so_luong, lo_id, ma_lo, han_dung, da_doi_chieu, lo_thay_the: [{lo_id, ma_lo, han_dung, ton_kha_dung}]}]}` |
| PATCH `/api/phieu-nhat/dong/{id}` | `{ma_qr}` hoặc `{lo_id, ly_do}` | |
| PATCH `/api/phieu-nhat/{id}` | `{hoan_tat: true}` | |
| GET `/api/bao-cao/loi-nhuan-san-pham?tu=&den=` | | `[{ten_san_pham, doanh_thu, gia_von, loi_nhuan}]` |
| GET `/api/bao-cao/doanh-thu-ngay?tu=&den=` | | `[{ngay, doanh_thu, loi_nhuan}]` |
| GET `/api/bao-cao/gia-san-pham?tu=&den=` | | `[{ten_san_pham, sku, gia_nhap_kg_tb, gia_ban, gia_ban_kg}]` |
