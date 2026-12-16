-- Chạy bằng tools/db/UpdateComboImage.java để kiểm tra database và cột trước khi ALTER.
ALTER TABLE combos
    ADD COLUMN image_url VARCHAR(500) NULL DEFAULT NULL;
