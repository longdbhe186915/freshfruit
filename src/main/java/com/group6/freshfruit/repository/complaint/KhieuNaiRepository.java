package com.group6.freshfruit.repository.complaint;

import com.group6.freshfruit.config.ApiException;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class KhieuNaiRepository {
    private final JdbcClient jdbc;

    KhieuNaiRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    private static final String ORDER = """
        SELECT o.id AS don_id,o.order_no AS ma_don,o.status_code AS trang_thai,
               fn_setting_int(o.shop_id,'complaint_window_hours') AS so_gio,
               DATE_FORMAT(NOW(3),'%Y-%m-%dT%H:%i:%s.%fZ') AS hien_tai_luc,
               DATE_FORMAT((SELECT MIN(h.changed_at) FROM order_status_history h WHERE h.order_id=o.id AND h.to_code='delivered'),
                 '%Y-%m-%dT%H:%i:%s.%fZ') AS giao_thanh_cong_luc,
               DATE_FORMAT(TIMESTAMPADD(HOUR,fn_setting_int(o.shop_id,'complaint_window_hours'),
                 (SELECT MIN(h.changed_at) FROM order_status_history h WHERE h.order_id=o.id AND h.to_code='delivered')),
                 '%Y-%m-%dT%H:%i:%s.%fZ') AS han_khieu_nai,
               (o.status_code IN ('delivered','completed') AND NOW(3)<=TIMESTAMPADD(HOUR,fn_setting_int(o.shop_id,'complaint_window_hours'),
                 (SELECT MIN(h.changed_at) FROM order_status_history h WHERE h.order_id=o.id AND h.to_code='delivered'))) AS du_dieu_kien
        FROM orders o
        """;
    private static final String CLAIM = """
        SELECT c.id,c.order_id AS don_id,o.order_no AS ma_don,o.payment_status_code AS thanh_toan,c.user_id AS khach_id,u.full_name AS khach,
               c.reason_code AS ly_do,c.description AS mo_ta,c.status_code AS trang_thai,
               CAST(c.photos AS CHAR) AS anh,c.refund_amount AS so_tien_hoan,c.resolution_note AS ket_qua,
               c.resolution_type_code AS phuong_an,c.compensation_proof_url AS bang_chung_hoan,
               DATE_FORMAT(c.created_at,'%Y-%m-%dT%H:%i:%s.%fZ') AS tao_luc,
               DATE_FORMAT(c.resolved_at,'%Y-%m-%dT%H:%i:%s.%fZ') AS xu_ly_luc,
               DATE_FORMAT(c.compensated_at,'%Y-%m-%dT%H:%i:%s.%fZ') AS boi_thuong_luc
        FROM complaints c JOIN orders o ON o.id=c.order_id JOIN users u ON u.id=c.user_id
        """;

    public List<Map<String,Object>> reasons() {
        return jdbc.sql("SELECT code AS ma,label AS ten FROM lookup_values WHERE type_code='complaint_reason' AND is_active=1 ORDER BY sort_order,code")
                .query().listOfRows();
    }
    public Optional<Map<String,Object>> ownOrder(long order, long user) {
        return jdbc.sql(ORDER + " WHERE o.id=? AND o.user_id=?").params(order,user).query().listOfRows().stream().findFirst();
    }
    public List<Map<String,Object>> orders(long user) {
        return jdbc.sql(ORDER + " WHERE o.user_id=? AND o.status_code IN ('delivered','completed') ORDER BY o.id DESC")
                .param(user).query().listOfRows();
    }
    public void lockOrder(long order, long user) {
        jdbc.sql("SELECT id FROM orders WHERE id=? AND user_id=? FOR UPDATE").params(order,user).query(Long.class)
                .optional().orElseThrow(() -> ApiException.notFound("Không có đơn hàng này."));
    }
    public void lockShopOrder(long order, long shop) {
        jdbc.sql("SELECT id FROM orders WHERE id=? AND shop_id=? FOR UPDATE").params(order,shop).query(Long.class)
                .optional().orElseThrow(() -> ApiException.notFound("Không có đơn hàng này."));
    }
    public List<Map<String,Object>> orderItems(long order) {
        return jdbc.sql("""
            SELECT oi.id AS dong_don_id,COALESCE(p.name,c.name) AS ten,v.sku,oi.quantity AS da_mua,
                   oi.net_paid_snapshot AS thuc_tra,(oi.combo_id IS NOT NULL) AS la_combo,
                   EXISTS(SELECT 1 FROM complaint_items ci WHERE ci.order_item_id=oi.id AND ci.blocks_new_claim=1) AS da_khieu_nai
            FROM order_items oi LEFT JOIN product_variants v ON v.id=oi.variant_id
            LEFT JOIN products p ON p.id=v.product_id LEFT JOIN combos c ON c.id=oi.combo_id
            WHERE oi.order_id=? ORDER BY oi.id
            """).param(order).query().listOfRows();
    }
    public void lockItems(long order) {
        jdbc.sql("SELECT id FROM order_items WHERE order_id=? ORDER BY id FOR UPDATE").param(order).query(Long.class).list();
    }
    public List<Map<String,Object>> byOrder(long order, long user) {
        return jdbc.sql("""
            SELECT c.id,c.reason_code AS ly_do,c.status_code AS trang_thai,
                   DATE_FORMAT(c.created_at,'%Y-%m-%dT%H:%i:%s.%fZ') AS tao_luc,
                   c.refund_amount AS so_tien_hoan,
                   DATE_FORMAT(c.compensated_at,'%Y-%m-%dT%H:%i:%s.%fZ') AS boi_thuong_luc
            FROM complaints c JOIN orders o ON o.id=c.order_id
            WHERE c.order_id=? AND c.user_id=? AND o.user_id=? ORDER BY c.id DESC
            """).params(order,user,user).query().listOfRows();
    }
    public Optional<Map<String,Object>> own(long id, long user) {
        return jdbc.sql(CLAIM + " WHERE c.id=? AND c.user_id=? AND o.user_id=?")
                .params(id,user,user).query().listOfRows().stream().findFirst();
    }
    public Optional<Map<String,Object>> shop(long id, long shop) {
        return jdbc.sql(CLAIM + " WHERE c.id=? AND o.shop_id=?").params(id,shop).query().listOfRows().stream().findFirst();
    }
    // shortcut: demo chỉ đọc 100 yêu cầu mới nhất; thêm phân trang khi cần tra cứu lịch sử dài hơn.
    public List<Map<String,Object>> mine(long user) {
        return jdbc.sql(CLAIM + " WHERE c.user_id=? AND o.user_id=? ORDER BY c.id DESC LIMIT 100")
                .params(user,user).query().listOfRows();
    }
    public List<Map<String,Object>> all(long shop) {
        return jdbc.sql(CLAIM + " WHERE o.shop_id=? ORDER BY c.id DESC LIMIT 100").param(shop).query().listOfRows();
    }
    public void lockClaim(long id) {
        jdbc.sql("SELECT id FROM complaints WHERE id=? FOR UPDATE").param(id).query(Long.class).single();
    }
    public List<Map<String,Object>> items(long id) {
        return jdbc.sql("""
            SELECT ci.order_item_id AS dong_don_id,COALESCE(p.name,c.name) AS ten,v.sku,ci.quantity AS so_luong,
                   oi.quantity AS da_mua,oi.net_paid_snapshot AS thuc_tra,(oi.combo_id IS NOT NULL) AS la_combo
            FROM complaint_items ci JOIN order_items oi ON oi.id=ci.order_item_id
            LEFT JOIN product_variants v ON v.id=oi.variant_id LEFT JOIN products p ON p.id=v.product_id
            LEFT JOIN combos c ON c.id=oi.combo_id WHERE ci.complaint_id=? ORDER BY ci.id
            """).param(id).query().listOfRows();
    }
    public List<Map<String,Object>> events(long id) {
        return jdbc.sql("""
            SELECT e.id,e.event_type_code AS loai,e.note AS noi_dung,CAST(e.photos AS CHAR) AS anh,
                   u.full_name AS nguoi_gui,DATE_FORMAT(e.created_at,'%Y-%m-%dT%H:%i:%s.%fZ') AS luc
            FROM complaint_events e JOIN users u ON u.id=e.actor_id WHERE e.complaint_id=? ORDER BY e.id
            """).param(id).query().listOfRows();
    }
    public long create(long order, long user, String reason, String description, String photos) {
        var key = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO complaints(order_id,user_id,reason_code,description,status_code,photos) VALUES(?,?,?,?,'submitted',CAST(? AS JSON))")
                .params(order,user,reason,description,photos).update(key);
        return key.getKey().longValue();
    }
    public void item(long claim, long item, int quantity) {
        jdbc.sql("INSERT INTO complaint_items(complaint_id,order_item_id,quantity) VALUES(?,?,?)").params(claim,item,quantity).update();
    }
    public void event(long claim, long actor, String type, String note, String photos) {
        jdbc.sql("INSERT INTO complaint_events(complaint_id,actor_id,event_type_code,note,photos) VALUES(?,?,?,?,CAST(? AS JSON))")
                .params(claim,actor,type,note,photos).update();
    }
    public int move(long id, String from, String to) {
        return jdbc.sql("UPDATE complaints SET status_code=? WHERE id=? AND status_code=? AND compensated_at IS NULL")
                .params(to,id,from).update();
    }
    public int reject(long id, String reason, long actor) {
        return jdbc.sql("""
            UPDATE complaints SET status_code='rejected',resolution_note=?,resolved_by=?,resolved_at=NOW(3)
            WHERE id=? AND status_code IN ('submitted','reviewing','awaiting_customer') AND compensated_at IS NULL AND resolution_type_code IS NULL
            """).params(reason,actor,id).update();
    }
}
