package com.group6.freshfruit.repository.inventory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/**
 * Phiếu mua và dòng phiếu mua. Mỗi dòng kết quả đặt tên cột đúng tên JSON mà static/js/shared/nhap-hang.js đọc.
 * shortcut: trả Map thay vì DTO cho dữ liệu chỉ để hiển thị; tạo DTO khi cần kiểm kiểu ở nơi khác.
 */
@Repository
public class PurchaseReceiptRepository {

    private final JdbcClient jdbc;

    PurchaseReceiptRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Mọi phiếu mua, mới nhất trước, kèm tên nhà cung cấp, tổng tiền (kg x đơn giá) và số dòng chưa kiểm. LEFT JOIN để phiếu chưa có dòng vẫn hiện. */
    public List<Map<String, Object>> list() {
        return jdbc.sql("""
                SELECT r.id, r.receipt_no AS ma, r.supplier_id AS ncc_id, s.name AS ten_ncc,
                       DATE_FORMAT(r.receipt_date, '%Y-%m-%d') AS ngay,
                       COALESCE(SUM(l.quantity_kg * l.unit_price_per_kg), 0) AS tong_tien,
                       COALESCE(SUM(l.passed_kg IS NULL), 0) AS chua_kiem, r.document_url AS hop_dong_url
                FROM purchase_receipts r
                JOIN suppliers s ON s.id = r.supplier_id
                LEFT JOIN purchase_receipt_lines l ON l.receipt_id = r.id
                GROUP BY r.id, r.receipt_no, r.supplier_id, s.name, r.receipt_date, r.document_url
                ORDER BY r.id DESC""").query().listOfRows();
    }

    /** Phiếu mua của một nhà cung cấp, mới nhất trước: số dòng, tổng kg, tổng tiền và số dòng chưa kiểm chất lượng. */
    public List<Map<String, Object>> listBySupplier(long supplierId) {
        return jdbc.sql("""
                SELECT r.id, r.receipt_no AS ma, DATE_FORMAT(r.receipt_date, '%Y-%m-%d') AS ngay,
                       COUNT(l.id) AS so_dong, COALESCE(SUM(l.quantity_kg), 0) AS tong_kg,
                       COALESCE(SUM(l.quantity_kg * l.unit_price_per_kg), 0) AS tong_tien,
                       COALESCE(SUM(l.passed_kg IS NULL), 0) AS chua_kiem, r.document_url AS hop_dong_url,
                       DATE_FORMAT(r.supplier_delivered_on, '%Y-%m-%d') AS han_giao
                FROM purchase_receipts r
                LEFT JOIN purchase_receipt_lines l ON l.receipt_id = r.id
                WHERE r.supplier_id = ?
                GROUP BY r.id, r.receipt_no, r.receipt_date, r.document_url, r.supplier_delivered_on
                ORDER BY r.id DESC""").param(supplierId).query().listOfRows();
    }

    /** Số phiếu và ngày phiếu mới nhất của từng nhà cung cấp, khoá theo supplier_id. */
    public Map<Long, Map<String, Object>> summaryBySupplier() {
        var out = new java.util.HashMap<Long, Map<String, Object>>();
        jdbc.sql("""
                SELECT supplier_id, COUNT(*) AS so_phieu, DATE_FORMAT(MAX(receipt_date), '%Y-%m-%d') AS lan_cuoi
                FROM purchase_receipts GROUP BY supplier_id""").query().listOfRows()
                .forEach(r -> out.put(((Number) r.get("supplier_id")).longValue(), r));
        return out;
    }

    /** Lưu link hợp đồng của phiếu; url null là xóa link. */
    public void updateDocumentUrl(long id, String url) {
        jdbc.sql("UPDATE purchase_receipts SET document_url = ? WHERE id = ?").params(url, id).update();
    }

    /** Số dòng phiếu mua của nhà cung cấp chưa kiểm chất lượng. */
    public long uncheckedLines(long supplierId) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM purchase_receipt_lines l JOIN purchase_receipts r ON r.id = l.receipt_id
                WHERE r.supplier_id = ? AND l.passed_kg IS NULL""").param(supplierId).query(Long.class).single();
    }

    /** Thông tin chung của một phiếu; rỗng nếu không có phiếu. */
    public Optional<Map<String, Object>> find(long id) {
        return jdbc.sql("""
                SELECT r.id, r.receipt_no AS ma, s.name AS ten_ncc, DATE_FORMAT(r.receipt_date, '%Y-%m-%d') AS ngay,
                       r.document_url AS hop_dong_url, DATE_FORMAT(r.supplier_delivered_on, '%Y-%m-%d') AS han_giao
                FROM purchase_receipts r JOIN suppliers s ON s.id = r.supplier_id WHERE r.id = ?""")
                .param(id).query().listOfRows().stream().findFirst();
    }

    /** Các dòng của phiếu; LEFT JOIN lots vì dòng chưa kiểm hoặc không đạt thì không có lô. */
    public List<Map<String, Object>> lines(long receiptId) {
        return jdbc.sql("""
                SELECT l.id, p.name AS ten_san_pham, l.quantity_kg AS khoi_luong_kg, l.unit_price_per_kg AS don_gia,
                       DATE_FORMAT(l.harvested_on, '%Y-%m-%d') AS ngay_thu_hoach, DATE_FORMAT(l.expires_on, '%Y-%m-%d') AS han_dung,
                       lt.id AS lo_id, lt.lot_code AS ma_lo, DATE_FORMAT(lt.expires_on, '%Y-%m-%d') AS han_dung_lo,
                       l.passed_kg AS kg_dat, l.failed_kg AS kg_khong_dat, l.fail_reason AS ly_do
                FROM purchase_receipt_lines l
                JOIN products p ON p.id = l.product_id
                LEFT JOIN lots lt ON lt.purchase_line_id = l.id
                WHERE l.receipt_id = ? ORDER BY l.id""").param(receiptId).query().listOfRows();
    }

    /** Nhà cung cấp có tồn tại và đang hợp tác không. */
    public boolean supplierActive(long supplierId) {
        return jdbc.sql("SELECT COUNT(*) FROM suppliers WHERE id = ? AND is_active = 1").param(supplierId)
                .query(Long.class).single() > 0;
    }

    /** Hợp đồng của nhà cung cấp có ngày hết hạn đã qua so với ngày cho trước. Không ghi ngày hết hạn thì không bao giờ hết. */
    public boolean contractExpired(long supplierId, LocalDate today) {
        return jdbc.sql("SELECT COUNT(*) FROM suppliers WHERE id = ? AND contract_valid_to < ?").params(supplierId, today)
                .query(Long.class).single() > 0;
    }

    /** Sản phẩm có tồn tại không. */
    public boolean productExists(long productId) {
        return jdbc.sql("SELECT COUNT(*) FROM products WHERE id = ?").param(productId).query(Long.class).single() > 0;
    }

    /** Thêm phần đầu phiếu mua, trả id vừa sinh để gắn các dòng. */
    public long insertReceipt(long shopId, long supplierId, String receiptNo, LocalDate date, long userId,
                              String documentUrl, LocalDate deliveredOn) {
        var key = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO purchase_receipts (shop_id, supplier_id, receipt_no, receipt_date, created_by, document_url, supplier_delivered_on)
                VALUES (?, ?, ?, ?, ?, ?, ?)""").params(shopId, supplierId, receiptNo, date, userId, documentUrl, deliveredOn).update(key);
        return key.getKey().longValue();
    }

    /** Thêm một dòng hàng vào phiếu; lúc này chưa kiểm nên passed_kg còn trống. */
    public void insertLine(long receiptId, long productId, BigDecimal kg, BigDecimal pricePerKg, LocalDate harvested,
                           LocalDate expires) {
        jdbc.sql("""
                INSERT INTO purchase_receipt_lines
                    (receipt_id, product_id, quantity_kg, unit_price_per_kg, harvested_on, expires_on)
                VALUES (?, ?, ?, ?, ?, ?)""")
                .params(receiptId, productId, kg, pricePerKg, harvested, expires).update();
    }

    /** Khối lượng nhập của dòng chưa kiểm; rỗng nếu dòng không có hoặc đã kiểm. */
    public Optional<BigDecimal> uncheckedQuantity(long lineId) {
        return jdbc.sql("SELECT quantity_kg FROM purchase_receipt_lines WHERE id = ? AND passed_kg IS NULL")
                .param(lineId).query(BigDecimal.class).optional();
    }

    /** Ngày thu hoạch (ngày nhập) và hạn cam kết của dòng: {harvested_on, expires_on}. */
    public Optional<LocalDate[]> lineDates(long lineId) {
        return jdbc.sql("SELECT harvested_on, expires_on FROM purchase_receipt_lines WHERE id = ?").param(lineId)
                .query((rs, i) -> new LocalDate[] {rs.getObject(1, LocalDate.class), rs.getObject(2, LocalDate.class)}).optional();
    }

    /** Ghi kết quả kiểm: kg đạt, kg không đạt, lý do, người kiểm và thời điểm. */
    public void markChecked(long lineId, BigDecimal passed, BigDecimal failed, String reason, long userId) {
        jdbc.sql("""
                UPDATE purchase_receipt_lines
                SET passed_kg = ?, failed_kg = ?, fail_reason = ?, checked_by = ?, checked_at = NOW(3) WHERE id = ?""")
                .params(passed, failed, reason, userId, lineId).update();
    }

    /** Mã phiếu và tên sản phẩm của một dòng, dùng cho nội dung thông báo. */
    public Map<String, Object> describeLine(long lineId) {
        return jdbc.sql("""
                SELECT r.receipt_no AS ma, p.name AS ten_san_pham
                FROM purchase_receipt_lines l JOIN purchase_receipts r ON r.id = l.receipt_id
                JOIN products p ON p.id = l.product_id WHERE l.id = ?""").param(lineId).query().singleRow();
    }

    /** Số phiếu đã quá Hạn giao hàng mà vẫn còn dòng chưa kiểm (cột supplier_delivered_on lưu Hạn giao hàng). */
    public long overdueDeliveries() {
        return jdbc.sql("""
                SELECT COUNT(*) FROM purchase_receipts r
                WHERE r.supplier_delivered_on < CURDATE()
                  AND EXISTS (SELECT 1 FROM purchase_receipt_lines l WHERE l.receipt_id = r.id AND l.passed_kg IS NULL)""")
                .query(Long.class).single();
    }

    /** Lô mua ngoài sinh từ dòng đã kiểm: giá nhập lấy từ phiếu, trạng thái đạt (DB chỉ cho tạo lô sau khi có passed_kg). */
    public void insertLot(long lineId, String lotCode, LocalDate expiresOn) {
        jdbc.sql("""
                INSERT INTO lots (shop_id, lot_code, source_code, purchase_line_id, product_id, harvested_on, expires_on,
                                  accepted_kg, unit_cost_per_kg, status_code)
                SELECT r.shop_id, ?, 'purchased', l.id, l.product_id, l.harvested_on, ?,
                       l.passed_kg, l.unit_price_per_kg, 'passed'
                FROM purchase_receipt_lines l JOIN purchase_receipts r ON r.id = l.receipt_id WHERE l.id = ?""")
                .params(lotCode, expiresOn, lineId).update();
    }
}
