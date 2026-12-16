-- Chạy bằng tools/db/UpdateLotQrOptional.java để kiểm tra cột trước khi ALTER.
-- Lô nhập ngoài không có QR; lô tự trồng nhận QR từ nông trại. Ràng buộc duy nhất vẫn giữ (MySQL cho nhiều NULL).
ALTER TABLE lots
    MODIFY COLUMN qr_code VARCHAR(100) NULL DEFAULT NULL;
