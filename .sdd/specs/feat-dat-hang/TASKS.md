Status: Implemented

# TASKS: Giỏ hàng, đặt đơn, thanh toán VNPay (feat-dat-hang)

Spec: [SPEC.md](SPEC.md). Kế hoạch: [PLAN.md](PLAN.md). Mỗi task tối đa 4 giờ.

| ID | Task | Files | Est | Deps | Spec refs | Done When | Status |
|---|---|---|---|---|---|---|---|
| T001 | Làm API giỏ hàng (thêm SKU, combo, đổi số lượng, xóa, chấp nhận giá mới) | `CartController`, `CartService`, `CartRepository`, DTO `CartItemRequest`, `AddComboToCartRequest` | 4h | — | 2.1 | Thêm vượt tồn trả 409, không ghi giỏ (`CartStockTest`) | [x] |
| T002 | Làm trang giỏ hàng | `templates/customer/cart/gio-hang.html`, `static/js/customer/gio-hang.js` | 4h | T001 | 2.1 | Gõ số ngoài 1–99 thì báo và trả số cũ; xóa dòng hỏi xác nhận | [x] |
| T003 | Làm gợi ý và đổi gói lớn rẻ hơn | `CartService.doiGoi`, `DoiQuyCach` | 3h | T001 | 2.1, 2.8 | Đổi khi còn lợi, hết lợi trả 409 (`CartDoiGoiTest`, `DoiQuyCachTest`) | [x] |
| T004 | Làm giỏ khách và gộp giỏ sau đăng nhập | `CartMerge`, `CartService.sauDangNhap`, `chonGop`, `SecurityConfig` | 4h | T001 | 2.2 | Gộp cộng dồn tối đa 99, xóa giỏ tạm và cookie (`CartMergeTest`, `LoginCartMergeTest`) | [x] |
| T005 | Làm tính tạm và phí giao hàng | `OrderService.tinhTam`, `ShippingFee` | 3h | T001 | 2.4, 2.8 | Trả phí cố định 15.000 đ, phụ phí lô từ 30 kg (`ShippingFeeTest`) | [x] |
| T006 | Làm đặt đơn trong một transaction | `OrderService.place`, `OrderRepository` | 4h | T005 | 2.4 | Đơn, dòng đơn, trừ điểm, phiếu `reserve`, xóa giỏ cùng transaction (`OrderFlowTest`, `OrderMultiLotTest`) | [x] |
| T007 | Chia tiền giảm xuống từng dòng đơn | `OrderService.chiaGiam` | 2h | T006 | 2.4 | Tổng `net_paid_snapshot` = thành tiền − giảm (`DiscountSplitTest`) | [x] |
| T008 | Làm trang thanh toán | `templates/customer/checkout/thanh-toan.html`, `dat-hang-thanh-cong.html`, `static/js/customer/thanh-toan.js` | 4h | T005, T006 | 2.4 | Đổi địa chỉ, voucher, điểm thì tính tạm lại; Đặt hàng gọi tính tạm trước | [x] |
| T009 | Làm thanh toán VNPay (tạo link, URL ký, IPN, trang trả về) | `PaymentService`, `CongVnpay`, `PaymentResult`, `PaymentRepository`, `PaymentController` | 4h | T006 | 2.5 | IPN trả 97/01/04/02/00 đúng trường hợp (`PaymentServiceTest`, `PaymentResultTest`) | [x] |
| T010 | Làm trang kết quả thanh toán | `templates/customer/payment/ket-qua-thanh-toan.html`, `static/js/customer/ket-qua-thanh-toan.js` | 2h | T009 | 2.5 | Chỉ đọc trạng thái, có đếm ngược khi còn hạn | [x] |
| T011 | Làm đổi sang COD | `PaymentService.doiSangCod`, `PaymentRepository.dongGiaoDichMo`, `OrderRepository.doiSangCod` | 2h | T009 | 2.5, 6 | Giao dịch mở thành `expired`, đơn vào `pending_confirm` | [x] |
| T012 | Làm hủy đơn quá hạn | `OverdueOrderCancelJob`, `OrderService.donQuaHan`, `huyQuaHan` | 3h | T006 | 2.6 | Quá hạn thì `cancelled`, nhả hàng, hoàn điểm, báo khách (`OverdueCancelTest`, `OverdueOrderCancelJobTest`) | [x] |
| T013 | Làm Đơn của tôi, hủy, mua lại, xác nhận đã nhận | `OrderService`, `OrderController`, `templates/customer/order/*.html`, `static/js/customer/don-hang.js` | 4h | T006 | 2.7 | Chỉ thấy đơn của mình (404 đơn người khác) (`MyOrdersTest`, `MuaLaiTest`) | [x] |
| T014 | Làm duyệt, từ chối đơn cho chủ shop | `OrderService.approve`, `reject` | 2h | T006 | 2.7 | Người duyệt sau nhận 409; từ chối nhả hàng, hoàn điểm | [x] |
| T015 | Làm thông báo đơn hàng | `OrderService.baoDatDon`, `baoDaThanhToan`, `baoThanhToanThatBai` | 2h | T006, T009 | 2.9 | Đơn online chỉ báo shop khi đã trả | [x] |
| T016 | Chặn mỗi dòng giỏ quá 99 | `CartItemRequest`, `AddComboToCartRequest` (`@Max(99)`), `CartService.checkMax` | 2h | T001, T003 | 2.1 | Thêm, thêm combo, đổi số lượng, đổi gói vượt 99 trả 409 không ghi (`CartStockTest`, `CartDoiGoiTest`) | [x] |
| T017 | Chỉ cho vai CUSTOMER gọi API đặt đơn, đơn, thanh toán | `SecurityConfig` | 1h | T006, T009 | 2.7 | Staff gọi bị 403, khách gọi được, IPN vẫn công khai (`OrderApiPermissionTest`, `QuyenApiThanhToanTest`) | [x] |
| T018 | Ghi `late_payment` khi VNPay báo đã trả sau khi đổi COD | `PaymentService.xuLy`, `PaymentResult` | 2h | T009, T011 | 2.5, 6 | Ghi `success` + `late_payment`, không đổi đơn; báo lại trả 02 (`PaymentServiceTest`) | [x] |
| T019 | Ghi `signature_valid = 1` cho kết quả VNPay đã kiểm chữ ký | `PaymentRepository.ghiKetQua`, `PaymentService` | 2h | T009 | 2.5, 6 | IPN ghi 1, giả lập để NULL (`PaymentServiceTest`, `HoanTienGiaLapDbTest`) | [x] |
| T020 | Trả đơn cũ khi gửi lại cùng khóa song song | `OrderController.place`, `OrderService.donTheoKhoa` | 2h | T006 | 2.4, 6 | Khóa của chính khách trả đơn cũ, khóa của người khác 409 (`OrderPlaceRetryTest`, `OrderFlowTest`) | [x] |
| T021 | Khóa giỏ trước mọi câu đọc khi đặt đơn | `CartRepository.khoaGio`, `OrderService.place` | 2h | T006 | 2.4, 6 | `khoaGio` chạy trước đọc user và giỏ; giỏ trống trả 409 (`MyOrdersTest`) | [x] |
| T022 | Cập nhật SPEC và plan.md cho khớp code | `.sdd/specs/feat-dat-hang/SPEC.md`, `plan.md` | 1h | T016–T021 | 2.4, 2.5, 6, 7 | SPEC và plan ghi đúng hành vi đang chạy | [x] |
| T023 | Báo người giao hàng lỗi `DeliveryService.reschedule` làm `OrderFlowTest` hỏng | — | 0.5h | — | — | Người phụ trách giao hàng đã nhận lỗi | [ ] |
| T024 | Báo người báo cáo doanh thu chuyển `RevenueReportDbTest` sang IPN có chữ ký như `ipnDaTra` trong `HoanTienGiaLapDbTest` | — | 0.5h | — | 2.5 | Người phụ trách đã nhận việc | [ ] |
| T025 | Bấm thử trên trình duyệt (gồm 2 tab cùng đặt từ một giỏ) | Trang giỏ, thanh toán, đơn của tôi | 2h | T021 | 2.1–2.7 | Tab sau báo "Giỏ hàng đang trống.", chỉ có 1 đơn | [ ] |
| T026 | Thử VNPay sandbox (trả thành công, thất bại, trả sau khi đổi COD) | `PaymentService`, cấu hình VNPay | 2h | T018, T019 | 2.5 | IPN thật ghi đúng trạng thái và `signature_valid = 1` | [ ] |
| T027 | Quyết định có sửa dữ liệu cũ `signature_valid` NULL không | — | 1h | T019 | 2.5 | Nhóm đã chốt và ghi vào SPEC mục 8 | [ ] |
| T028 | Kiểm trả lại lượt voucher khi đơn bị hủy hoặc từ chối (code đếm lượt dùng bản develop: `fn_meta_flag`, `counts_voucher_usage`) | `VoucherReuseDbTest` | 2h | T006, T013, T014 | 2.7, 6 | Hủy hoặc từ chối đơn rồi đặt lại cùng voucher được; đơn còn hiệu lực vẫn chặn lượt thứ hai (`VoucherReuseDbTest`) | [x] |
