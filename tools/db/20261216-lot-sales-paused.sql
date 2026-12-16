-- Chạy bằng tools/db/UpdateLotSalesPaused.java (kiểm cột trước khi ALTER, chạy lại an toàn).
-- Chủ shop tạm dừng bán một lô để bán lô khác trước. Chỉ chặn đơn mới lấy hàng từ lô; hạn dùng, tồn kho và giá vốn giữ nguyên.
-- Cột mới mặc định 0 nên mọi lô cũ và code cũ chạy như trước.
ALTER TABLE lots
    ADD COLUMN sales_paused TINYINT(1) NOT NULL DEFAULT 0;
