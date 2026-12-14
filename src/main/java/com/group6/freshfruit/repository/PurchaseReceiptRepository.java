package com.group6.freshfruit.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/**
 * Phiếu mua và dòng phiếu mua. Mỗi dòng kết quả đặt tên cột đúng tên JSON mà static/js/staff/nhap-hang.js đọc.
 * shortcut: trả Map thay vì DTO cho dữ liệu chỉ để hiển thị; tạo DTO khi cần kiểm kiểu ở nơi khác.
 */
@Repository
public class PurchaseReceiptRepository {

    private final JdbcClient jdbc;

    PurchaseReceiptRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> list() {
        return jdbc.sql("""
                SELECT r.id, r.receipt_no AS ma, r.supplier_id AS ncc_id, s.name AS ten_ncc,
                       DATE_FORMAT(r.receipt_date, '%Y-%m-%d') AS ngay,
                       COALESCE(SUM(l.quantity_kg * l.unit_price_per_kg), 0) AS tong_tien
                FROM purchase_receipts r
                JOIN suppliers s ON s.id = r.supplier_id
                LEFT JOIN purchase_receipt_lines l ON l.receipt_id = r.id
                GROUP BY r.id, r.receipt_no, r.supplier_id, s.name, r.receipt_date
                ORDER BY r.id DESC""").query().listOfRows();
    }

    public Optional<Map<String, Object>> find(long id) {
        return jdbc.sql("""
                SELECT r.id, r.receipt_no AS ma, s.name AS ten_ncc, DATE_FORMAT(r.receipt_date, '%Y-%m-%d') AS ngay
                FROM purchase_receipts r JOIN suppliers s ON s.id = r.supplier_id WHERE r.id = ?""")
                .param(id).query().listOfRows().stream().findFirst();
    }

    public List<Map<String, Object>> lines(long receiptId) {
        return jdbc.sql("""
                SELECT l.id, p.name AS ten_san_pham, l.quantity_kg AS khoi_luong_kg, l.unit_price_per_kg AS don_gia,
                       DATE_FORMAT(l.harvested_on, '%Y-%m-%d') AS ngay_thu_hoach, DATE_FORMAT(l.expires_on, '%Y-%m-%d') AS han_dung,
                       l.supplier_lot_code AS ma_lo_ncc, lt.id AS lo_id, lt.lot_code AS ma_lo,
                       l.passed_kg AS kg_dat, l.failed_kg AS kg_khong_dat, l.fail_reason AS ly_do
                FROM purchase_receipt_lines l
                JOIN products p ON p.id = l.product_id
                LEFT JOIN lots lt ON lt.purchase_line_id = l.id
                WHERE l.receipt_id = ? ORDER BY l.id""").param(receiptId).query().listOfRows();
    }

    public boolean supplierActive(long supplierId) {
        return jdbc.sql("SELECT COUNT(*) FROM suppliers WHERE id = ? AND is_active = 1").param(supplierId)
                .query(Long.class).single() > 0;
    }

    public boolean productExists(long productId) {
        return jdbc.sql("SELECT COUNT(*) FROM products WHERE id = ?").param(productId).query(Long.class).single() > 0;
    }

    public long insertReceipt(long shopId, long supplierId, String receiptNo, LocalDate date, long userId) {
        var key = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO purchase_receipts (shop_id, supplier_id, receipt_no, receipt_date, created_by)
                VALUES (?, ?, ?, ?, ?)""").params(shopId, supplierId, receiptNo, date, userId).update(key);
        return key.getKey().longValue();
    }

    public void insertLine(long receiptId, long productId, BigDecimal kg, BigDecimal pricePerKg, LocalDate harvested,
                           LocalDate expires, String supplierLotCode) {
        jdbc.sql("""
                INSERT INTO purchase_receipt_lines
                    (receipt_id, product_id, quantity_kg, unit_price_per_kg, harvested_on, expires_on, supplier_lot_code)
                VALUES (?, ?, ?, ?, ?, ?, ?)""")
                .params(receiptId, productId, kg, pricePerKg, harvested, expires, supplierLotCode).update();
    }

    /** Khối lượng nhập của dòng chưa kiểm; rỗng nếu dòng không có hoặc đã kiểm. */
    public Optional<BigDecimal> uncheckedQuantity(long lineId) {
        return jdbc.sql("SELECT quantity_kg FROM purchase_receipt_lines WHERE id = ? AND passed_kg IS NULL")
                .param(lineId).query(BigDecimal.class).optional();
    }

    public void markChecked(long lineId, BigDecimal passed, BigDecimal failed, String reason, long userId) {
        jdbc.sql("""
                UPDATE purchase_receipt_lines
                SET passed_kg = ?, failed_kg = ?, fail_reason = ?, checked_by = ?, checked_at = NOW(3) WHERE id = ?""")
                .params(passed, failed, reason, userId, lineId).update();
    }

    /** Lô mua ngoài sinh từ dòng đã kiểm: giá nhập lấy từ phiếu, trạng thái đạt (DB chỉ cho tạo lô sau khi có passed_kg). */
    public void insertLot(long lineId, String lotCode) {
        jdbc.sql("""
                INSERT INTO lots (shop_id, lot_code, source_code, purchase_line_id, product_id, harvested_on, expires_on,
                                  accepted_kg, unit_cost_per_kg, status_code, qr_code)
                SELECT r.shop_id, ?, 'purchased', l.id, l.product_id, l.harvested_on, l.expires_on,
                       l.passed_kg, l.unit_price_per_kg, 'passed', ?
                FROM purchase_receipt_lines l JOIN purchase_receipts r ON r.id = l.receipt_id WHERE l.id = ?""")
                .params(lotCode, "FF-" + lotCode, lineId).update();
    }
}
