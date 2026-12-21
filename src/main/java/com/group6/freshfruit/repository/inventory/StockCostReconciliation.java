package com.group6.freshfruit.repository.inventory;

/** Đối soát lỗi g/kg cũ bằng phiếu packing gốc; không cập nhật snapshot lịch sử. */
public final class StockCostReconciliation {
    private StockCostReconciliation() {}

    // Các alias d/l/lt/v/u phải là cùng một dòng phiếu, lô, SKU và đơn vị tính.
    public static final String COST_SQL = """
        CASE WHEN d.doc_type_code IN ('reserve','release','issue','return_in')
          AND u.code='g' AND u.factor_to_kg=0.001 AND lt.unit_cost_per_kg>0
          AND l.unit_cost_snapshot=ROUND(lt.unit_cost_per_kg*v.quantity,2)
          AND ROUND(lt.unit_cost_per_kg*v.quantity*u.factor_to_kg,2)>0
          AND EXISTS (
            SELECT 1 FROM stock_document_lines proof
            JOIN stock_documents pd ON pd.id=proof.document_id
            WHERE proof.lot_id=l.lot_id AND proof.variant_id=l.variant_id
              AND pd.shop_id=d.shop_id AND lt.shop_id=d.shop_id
              AND pd.doc_type_code='packing' AND proof.quantity_delta>0
              AND pd.created_at<=d.created_at
              AND proof.unit_cost_snapshot=ROUND(lt.unit_cost_per_kg*v.quantity*u.factor_to_kg,2))
        THEN ROUND(l.unit_cost_snapshot*u.factor_to_kg,2)
        ELSE l.unit_cost_snapshot END
        """;
}
