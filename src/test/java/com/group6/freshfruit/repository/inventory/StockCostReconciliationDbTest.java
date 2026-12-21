package com.group6.freshfruit.repository.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

@Tag("db")
@SpringBootTest
@Transactional(readOnly = true)
class StockCostReconciliationDbTest {
    @Autowired JdbcClient jdbc;

    record Anchor(long id, long shop, BigDecimal cost, LocalDateTime createdAt) {}

    @Test
    void reconcileOnlyExactLegacyGramErrorWithEarlierPackingProofFromSameShop() {
        var anchor = jdbc.sql("""
                SELECT l.id,d.shop_id,l.unit_cost_snapshot,d.created_at
                FROM stock_document_lines l JOIN stock_documents d ON d.id=l.document_id
                JOIN lots lt ON lt.id=l.lot_id
                JOIN product_variants v ON v.id=l.variant_id
                JOIN weight_units u ON u.id=v.weight_unit_id
                WHERE d.doc_type_code='packing' AND l.quantity_delta>0 AND u.code='g'
                  AND u.factor_to_kg=0.001 AND l.unit_cost_snapshot>0
                  AND l.unit_cost_snapshot=ROUND(lt.unit_cost_per_kg*v.quantity*u.factor_to_kg,2)
                ORDER BY l.id LIMIT 1""")
                .query((rs,n) -> new Anchor(rs.getLong(1),rs.getLong(2),rs.getBigDecimal(3),
                        rs.getTimestamp(4).toLocalDateTime())).single();
        var old = anchor.cost().multiply(new BigDecimal("1000"));
        var later = anchor.createdAt().plusSeconds(1);
        equal(anchor.cost(), value(anchor,old,"issue",anchor.shop(),later,"g"));
        equal(anchor.cost(), value(anchor,old,"return_in",anchor.shop(),later,"g"));
        equal(anchor.cost(), value(anchor,anchor.cost(),"issue",anchor.shop(),later,"g"));
        equal(old, value(anchor,old,"issue",anchor.shop(),LocalDateTime.of(2000,1,1,0,0),"g"));
        equal(old, value(anchor,old,"issue",anchor.shop()+999,later,"g"));
        equal(old, value(anchor,old,"issue",anchor.shop(),later,"kg"));
        equal(old, value(anchor,old,"disposal",anchor.shop(),later,"g"));
        equal(old.add(BigDecimal.ONE), value(anchor,old.add(BigDecimal.ONE),"issue",anchor.shop(),later,"g"));
        equal(anchor.cost(),jdbc.sql("SELECT unit_cost_snapshot FROM stock_document_lines WHERE id=?")
                .param(anchor.id()).query(BigDecimal.class).single());
    }

    private BigDecimal value(Anchor a, BigDecimal recorded, String type, long shop,
            LocalDateTime at, String unit) {
        return jdbc.sql("""
                SELECT %s
                FROM (SELECT lot_id,variant_id,:cost AS unit_cost_snapshot
                      FROM stock_document_lines WHERE id=:id) l
                JOIN lots lt ON lt.id=l.lot_id JOIN product_variants v ON v.id=l.variant_id
                CROSS JOIN (SELECT :shop AS shop_id,:type AS doc_type_code,:at AS created_at) d
                CROSS JOIN (SELECT :unit AS code,0.001 AS factor_to_kg) u
                """.formatted(StockCostReconciliation.COST_SQL))
                .param("id",a.id()).param("cost",recorded).param("shop",shop)
                .param("type",type).param("at",at).param("unit",unit).query(BigDecimal.class).single();
    }

    private static void equal(BigDecimal expected, BigDecimal actual) {
        assertEquals(0,expected.compareTo(actual));
    }
}
