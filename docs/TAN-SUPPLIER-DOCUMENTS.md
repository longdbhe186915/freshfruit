# Hợp đồng NCC và chứng từ phiếu nhập — 15/12/2026

Người dùng chuyển yêu cầu của Hoàng Tấn và yêu cầu cập nhật DB dùng chung. Phạm vi: thêm cột/ràng buộc, chuyển link cũ, không đổi nghiệp vụ kho hay tự thêm API/form.

| Bảng | Cột mới (đều NULL được) | Ý nghĩa |
| --- | --- | --- |
| suppliers | contract_url varchar(500) | Một link hợp đồng/thư mục Drive |
| suppliers | contract_signed_on date | Ngày ký |
| suppliers | contract_valid_to date | Hiệu lực đến ngày |
| purchase_receipts | document_url varchar(500) | Một link chứng từ/thư mục Drive |
| purchase_receipts | supplier_delivered_on date | Ngày nhà cung cấp giao, khác receipt_date là ngày lập phiếu |

Hai link phải bắt đầu chính xác `https://` (kiểm tra nhị phân, không chấp nhận `http://`, `HTTPS://`, chuỗi rỗng). Không giới hạn riêng domain Drive. Khi cả hai ngày hợp đồng có giá trị thì ngày hết hạn >= ngày ký; được bằng nhau. Mỗi ngày có thể NULL độc lập. Không tự điền ngày giao/ký/hết hạn cho dữ liệu cũ.

Migration: `tools/db/20261215-supplier-documents.sql`, công cụ an toàn/chạy lại: `UpdateSupplierDocuments.java` và `Update-SupplierDocuments.ps1`. Tool chỉ khởi tạo DataSource từ cấu hình hiện có, không khởi tạo service, seed hoặc job. Không đọc/in mật khẩu; kiểm đúng tên database trước khi apply. DDL MySQL tự COMMIT nên hai bảng không phải một transaction: nếu dừng giữa chừng, kiểm tra log/backup và chạy lại tool để bổ sung phần thiếu, không xóa cột.

Trước DDL, tool lưu `before.json` gồm hai bảng và SHOW CREATE TABLE vào thư mục backup mới. Sau DDL, khóa các phiếu trong transaction, ghi `receipt-link-report.json` trước COMMIT, chỉ điền document_url đang NULL bằng link đầu xuất hiện trong note. Không ghi đè document_url đã có và không sửa/xóa note. Link HTTP/đầu tiên quá 500 ký tự đưa vào xử lý tay, không tự đổi sang HTTPS hay bỏ qua để lấy link sau. Link lặp giống nhau được tính một lần; hỗ trợ link markdown và dấu câu cuối link. Các link dư được ghi vào other_links; trường status chỉ rõ đã sao chép/có sẵn/xung đột/cần xử lý. Báo cáo có link thật nên để ngoài Git. Tool lưu after.json và so sánh từng giá trị cũ sau kiểm tra.

Kiểm tra CHECK bằng UPDATE trong transaction rollback: HTTPS hợp lệ, prefix sai/chữ hoa/chuỗi rỗng bị từ chối, ngày bằng nhau hợp lệ, ngày hết hạn trước ngày ký bị từ chối và các trường NULL độc lập hợp lệ. Không để lại giá trị test. Có self-test parser (`--self-test`) không cần DB. Apply lần hai không thêm cột/check trùng và không sao chép đè link đã có.

Chạy ở thư mục dự án, có Java/Maven và cấu hình DB riêng:

```powershell
.\tools\db\Update-SupplierDocuments.ps1 -Mode inspect
.\tools\db\Update-SupplierDocuments.ps1 -Mode apply -Database railway -BackupDirectory C:\Backups\freshfruit-supplier-docs-v1
.\tools\db\Update-SupplierDocuments.ps1 -Mode verify -Database railway
```

File SQL thuần dành cho DB chưa có các cột/check, phải sao lưu trước nếu chạy tay. DB chung đã áp dụng thì không nhập lại file SQL.

Đã áp dụng trên DB chung Railway/MySQL 9.7.4: 5 cột và 3 CHECK, 3 NCC/37 phiếu giữ nguyên. Cả 37 phiếu không có link trong note nên backfill 0, không có link dư. Các trường mới đều NULL. Có backup before/after và báo cáo link ngoài Git; lần apply thứ hai 0 ALTER/0 link. Test DB rollback kiểm prefix HTTPS, thứ tự ngày, NULL độc lập, phiếu nhiều link, giữ note và không ghi đè link có sẵn; dữ liệu hai bảng trước/sau test giống nhau. `mvn -o verify`: BUILD SUCCESS, 186 test qua. Chưa commit/push migration; nhóm dùng DB này đã có schema mới, không cần chạy lại DDL.

Giới hạn nhóm cần biết:

- Mỗi nhà cung cấp chỉ có một link, một ngày ký và một ngày hết hạn. Nhiều hợp đồng cần gộp vào một thư mục Drive; chưa có lịch sử phiên bản hợp đồng.
- Mỗi phiếu chỉ một link; nhiều chứng từ cần gộp thư mục. Link dư từ note được liệt kê để xử lý tay, note gốc vẫn giữ nguyên để đối chiếu.
- Hệ thống không đọc nội dung thư mục, không hiển thị ảnh/đếm tệp và không phát hiện link hỏng hay đổi quyền. CHECK chỉ kiểm prefix, không xác minh Drive tồn tại hay truy cập được.
- Code nhập/xem các trường mới thuộc task tiếp theo của Tấn. Thêm cột không tự làm trường mới xuất hiện trên giao diện; app hiện tại vẫn chạy với NULL.
