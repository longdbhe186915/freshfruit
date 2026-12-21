package com.group6.freshfruit.service.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.report.RevenueReportDto;
import com.group6.freshfruit.repository.report.RevenueReportRepository;
import com.group6.freshfruit.repository.report.RevenueReportRepository.CashInRow;
import com.group6.freshfruit.repository.report.RevenueReportRepository.ComboComponentRow;
import com.group6.freshfruit.repository.report.RevenueReportRepository.ComplaintItemRow;
import com.group6.freshfruit.repository.report.RevenueReportRepository.DeliveredOrderRow;
import com.group6.freshfruit.repository.report.RevenueReportRepository.InTransitLineRow;
import com.group6.freshfruit.repository.report.RevenueReportRepository.IssueLineRow;
import com.group6.freshfruit.repository.report.RevenueReportRepository.LegacyComplaintRow;
import com.group6.freshfruit.repository.report.RevenueReportRepository.LockedStockRow;
import com.group6.freshfruit.repository.report.RevenueReportRepository.OrderItemRow;
import com.group6.freshfruit.repository.report.RevenueReportRepository.PrepaidOrderRow;
import com.group6.freshfruit.repository.report.RevenueReportRepository.RefundRow;
import com.group6.freshfruit.repository.report.RevenueReportRepository.ShipmentReturnRow;
import com.group6.freshfruit.repository.report.RevenueReportRepository.VariantInfoRow;
import com.group6.freshfruit.repository.report.RevenueReportRepository.WarehouseLossRow;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.service.report.RevenueReportService.ReportInput;
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

/** Kiểm thử đầy đủ các quy tắc tính doanh thu, hoàn tiền, giá vốn, tổn thất và đối khớp chi tiết. */
class RevenueReportCalculationTest {

    private static final LocalDate D1 = LocalDate.of(2026, 12, 15);
    private static final LocalDate D2 = LocalDate.of(2026, 12, 16);
    private static final LocalDateTime T_DELIVERED = LocalDateTime.of(2026, 12, 15, 3, 0); // 10:00 VN

    private final RevenueReportRepository repo = mock(RevenueReportRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-16T03:00:00Z"), TimeUtil.VN);
    private final RevenueReportService service = new RevenueReportService(repo, users, clock, new ObjectMapper());

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    private static void assertMoney(String expected, BigDecimal actual, String msg) {
        assertEquals(0, bd(expected).compareTo(actual), msg + " (expected " + expected + ", got " + actual + ")");
    }

    private static void assertDetailSumsMatchSummary(RevenueReportDto dto) {
        BigDecimal dRev = dto.theo_ngay().stream().map(RevenueReportDto.DailyRow::doanh_thu_hang).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal dRef = dto.theo_ngay().stream().map(RevenueReportDto.DailyRow::hoan_tien_hang).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal dNet = dto.theo_ngay().stream().map(RevenueReportDto.DailyRow::doanh_thu_thuan).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal dCogs = dto.theo_ngay().stream().map(RevenueReportDto.DailyRow::gia_von).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal dLoss = dto.theo_ngay().stream().map(RevenueReportDto.DailyRow::ton_that).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal dProfit = dto.theo_ngay().stream().map(RevenueReportDto.DailyRow::lai_lo_gop).reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(0, dto.tong().doanh_thu_hang().compareTo(dRev), "theo_ngay doanh_thu_hang != tong");
        assertEquals(0, dto.tong().hoan_tien_hang().compareTo(dRef), "theo_ngay hoan_tien_hang != tong");
        assertEquals(0, dto.tong().doanh_thu_thuan().compareTo(dNet), "theo_ngay doanh_thu_thuan != tong");
        assertEquals(0, dto.tong().gia_von().compareTo(dCogs), "theo_ngay gia_von != tong");
        assertEquals(0, dto.tong().ton_that_hang().compareTo(dLoss), "theo_ngay ton_that != tong");
        assertEquals(0, dto.tong().lai_lo_gop().compareTo(dProfit), "theo_ngay lai_lo_gop != tong");

        BigDecimal pRev = dto.theo_san_pham().stream().map(RevenueReportDto.ProductRow::doanh_thu_hang).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pRef = dto.theo_san_pham().stream().map(RevenueReportDto.ProductRow::hoan_tien_hang).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pNet = dto.theo_san_pham().stream().map(RevenueReportDto.ProductRow::doanh_thu_thuan).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pCogs = dto.theo_san_pham().stream().map(RevenueReportDto.ProductRow::gia_von).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pLoss = dto.theo_san_pham().stream().map(RevenueReportDto.ProductRow::ton_that).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pProfit = dto.theo_san_pham().stream().map(RevenueReportDto.ProductRow::lai_lo_gop).reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(0, dto.tong().doanh_thu_hang().compareTo(pRev), "theo_san_pham doanh_thu_hang != tong");
        assertEquals(0, dto.tong().hoan_tien_hang().compareTo(pRef), "theo_san_pham hoan_tien_hang != tong");
        assertEquals(0, dto.tong().doanh_thu_thuan().compareTo(pNet), "theo_san_pham doanh_thu_thuan != tong");
        assertEquals(0, dto.tong().gia_von().compareTo(pCogs), "theo_san_pham gia_von != tong");
        assertEquals(0, dto.tong().ton_that_hang().compareTo(pLoss), "theo_san_pham ton_that != tong");
        assertEquals(0, dto.tong().lai_lo_gop().compareTo(pProfit), "theo_san_pham lai_lo_gop != tong");
    }

    private static ReportInput emptyInput() {
        return new ReportInput(
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }

    private static DeliveredOrderRow delivered(long id, String no, String status, String shipFee, LocalDateTime atUtc) {
        return new DeliveredOrderRow(id, no, status, bd(shipFee), atUtc);
    }

    private static OrderItemRow skuItem(long id, long orderId, long variantId, String sku, String name, int qty, String price, String netPaid) {
        return new OrderItemRow(id, orderId, variantId, sku, 100L + variantId, name, BigDecimal.ONE, "kg", null, null, qty, bd(price), bd(netPaid));
    }

    private static IssueLineRow issueLine(long docId, long orderId, long lotId, long variantId, String sku, String name,
            BigDecimal lotCostPerKg, BigDecimal packQty, BigDecimal factorToKg, int qtyDelta, String snapshot) {
        return new IssueLineRow(docId, "PK-" + docId, T_DELIVERED, orderId, lotId, "LOT-" + lotId, lotCostPerKg,
                variantId, sku, 100L + variantId, name, packQty, factorToKg.compareTo(BigDecimal.ONE) < 0 ? "g" : "kg",
                factorToKg, qtyDelta, bd(snapshot));
    }

    @Test
    void deliveredBox150kCost80kGivesProfit70k() {
        var in = new ReportInput(
                List.of(delivered(1, "DH1", "delivered", "25000", T_DELIVERED)),
                List.of(),
                List.of(skuItem(10, 1, 1, "FF-1", "Hộp Táo", 1, "150000", "150000")),
                List.of(issueLine(20, 1, 5, 1, "FF-1", "Hộp Táo", bd("80000"), BigDecimal.ONE, BigDecimal.ONE, -1, "80000")),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(new CashInRow(1, "DH1", bd("25000"), bd("175000"))),
                List.of(), List.of(), List.of(), List.of());

        var dto = service.compute(1, D1, D1, in);
        assertMoney("150000", dto.tong().doanh_thu_thuan(), "doanh thu thuần");
        assertMoney("80000", dto.tong().gia_von(), "giá vốn");
        assertMoney("0", dto.tong().ton_that_hang(), "tổn thất");
        assertMoney("70000", dto.tong().lai_lo_gop(), "lãi gộp");
        assertMoney("25000", dto.van_chuyen().phi_ship_thu_don_giao(), "ship tách riêng");
        assertMoney("175000", dto.dong_tien().tien_thuc_thu(), "tiền thực thu gồm ship");
        assertFalse(dto.canh_bao().co_canh_bao_gia_von());
        assertDetailSumsMatchSummary(dto);
    }

    @Test
    void partialRefund50kWithoutReturnGivesProfit20kAndNoDoubleLoss() {
        var in = new ReportInput(
                List.of(delivered(1, "DH1", "completed", "0", T_DELIVERED)),
                List.of(),
                List.of(skuItem(10, 1, 1, "FF-1", "Hộp Táo", 1, "150000", "150000")),
                List.of(issueLine(20, 1, 5, 1, "FF-1", "Hộp Táo", bd("80000"), BigDecimal.ONE, BigDecimal.ONE, -1, "80000")),
                List.of(),
                List.of(new RefundRow(30, 1, "DH1", 40L, bd("50000"), "Dập nhẹ", "completed", T_DELIVERED, T_DELIVERED.plusHours(1),
                        "FT50", "completed", ZERO(), null, T_DELIVERED, bd("150000"))),
                List.of(new ComplaintItemRow(40, 41, 10, 1, 1, 1L, "FF-1", "Hộp Táo", BigDecimal.ONE, "kg", null, null, 1, bd("150000"))),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        var dto = service.compute(1, D1, D1, in);
        assertMoney("150000", dto.tong().doanh_thu_hang(), "doanh thu hàng");
        assertMoney("50000", dto.tong().hoan_tien_hang(), "hoàn tiền hàng");
        assertMoney("100000", dto.tong().doanh_thu_thuan(), "doanh thu thuần");
        assertMoney("80000", dto.tong().gia_von(), "giá vốn giữ nguyên");
        assertMoney("0", dto.tong().ton_that_hang(), "không cộng lại vào tổn thất");
        assertMoney("20000", dto.tong().lai_lo_gop(), "lãi 20k");
        assertDetailSumsMatchSummary(dto);
    }

    @Test
    void fullRefund150kDamagedWithoutReturnLosses80kNot160k() {
        var in = new ReportInput(
                List.of(delivered(1, "DH1", "completed", "0", T_DELIVERED)),
                List.of(),
                List.of(skuItem(10, 1, 1, "FF-1", "Hộp Táo", 1, "150000", "150000")),
                List.of(issueLine(20, 1, 5, 1, "FF-1", "Hộp Táo", bd("80000"), BigDecimal.ONE, BigDecimal.ONE, -1, "80000")),
                List.of(),
                List.of(new RefundRow(30, 1, "DH1", 40L, bd("150000"), "Hỏng toàn bộ", "completed", T_DELIVERED, T_DELIVERED.plusHours(1),
                        "FT150", "completed", ZERO(), null, T_DELIVERED, bd("150000"))),
                List.of(new ComplaintItemRow(40, 41, 10, 1, 1, 1L, "FF-1", "Hộp Táo", BigDecimal.ONE, "kg", null, null, 1, bd("150000"))),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        var dto = service.compute(1, D1, D1, in);
        assertMoney("0", dto.tong().doanh_thu_thuan(), "doanh thu thuần 0");
        assertMoney("80000", dto.tong().gia_von(), "giá vốn 80k");
        assertMoney("0", dto.tong().ton_that_hang(), "tổn thất 0 để không lỗ kép");
        assertMoney("-80000", dto.tong().lai_lo_gop(), "lỗ đúng 80k, không lỗ 160k");
        assertDetailSumsMatchSummary(dto);
    }

    @Test
    void fullDamagedRefundIncludesShipWithoutDeductingShippingFromGoodsRevenue() {
        var in = new ReportInput(
                List.of(delivered(1, "DH1", "completed", "25000", T_DELIVERED)),
                List.of(),
                List.of(skuItem(10, 1, 1, "FF-1", "Hộp Táo", 1, "150000", "150000")),
                List.of(issueLine(20, 1, 5, 1, "FF-1", "Hộp Táo", bd("80000"), BigDecimal.ONE, BigDecimal.ONE, -1, "80000")),
                List.of(),
                List.of(new RefundRow(30, 1, "DH1", 40L, bd("175000"), "Hỏng toàn bộ", "completed", T_DELIVERED, T_DELIVERED.plusHours(1),
                        "FT175", "completed", bd("25000"), null, T_DELIVERED, bd("150000"))),
                List.of(new ComplaintItemRow(40, 41, 10, 1, 1, 1L, "FF-1", "Hộp Táo", BigDecimal.ONE, "kg", null, null, 1, bd("150000"))),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        var dto = service.compute(1, D1, D1, in);
        assertMoney("0", dto.tong().doanh_thu_thuan(), "doanh thu thuần 0");
        assertMoney("80000", dto.tong().gia_von(), "giá vốn 80k");
        assertMoney("0", dto.tong().ton_that_hang(), "tổn thất 0 để không lỗ kép");
        assertMoney("-80000", dto.tong().lai_lo_gop(), "lỗ đúng 80k, không lỗ 160k");
        assertMoney("150000", dto.tong().hoan_tien_hang(), "Goods refund excludes ship");
        assertMoney("175000", dto.dong_tien().tien_thuc_hoan(), "Total cash refund includes ship");
        assertMoney("25000", dto.van_chuyen().phi_ship_hoan(), "Shipping refunded separately");
        assertDetailSumsMatchSummary(dto);
    }

    @Test
    void failedDeliveryAllGoodReturnedHasZeroRevenueAndZeroLoss() {
        var in = new ReportInput(
                List.of(), List.of(), List.of(),
                List.of(issueLine(20, 2, 5, 1, "FF-1", "Hộp Táo", bd("80000"), BigDecimal.ONE, BigDecimal.ONE, -1, "80000")),
                List.of(), List.of(), List.of(),
                List.of(new ShipmentReturnRow(9, 19, 2, "DH2", T_DELIVERED, "Đạt hết",
                        "[{\"lo_id\":5,\"sku_id\":1,\"sku\":\"FF-1\",\"ma_lo\":\"LOT-5\",\"da_xuat\":1,\"thuc_nhan\":1,\"dat\":1,\"hong\":0,\"thieu\":0}]",
                        88L, "PK-88")),
                List.of(new VariantInfoRow(1, "FF-1", 101, "Hộp Táo", BigDecimal.ONE, "kg", BigDecimal.ONE)),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        var dto = service.compute(1, D1, D1, in);
        assertMoney("0", dto.tong().doanh_thu_thuan(), "doanh thu 0");
        assertMoney("0", dto.tong().gia_von(), "giá vốn 0");
        assertMoney("0", dto.tong().ton_that_hang(), "tổn thất 0");
        assertMoney("0", dto.tong().lai_lo_gop(), "lãi lỗ 0");
        assertMoney("80000", dto.tong().hang_nhan_hoan_dat_gia_tri(), "hàng đạt nhập lại 80k");
        assertDetailSumsMatchSummary(dto);
    }

    @Test
    void warehouseDisposalAndRawLossAreRecordedAsLoss80k() {
        var in = new ReportInput(
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(
                        new WarehouseLossRow(70, "PK-70", "disposal", T_DELIVERED, "Hư hỏng", 5, "LOT-5", 101, "Hộp Táo",
                                bd("80000"), 1L, "FF-1", BigDecimal.ONE, "kg", BigDecimal.ONE, -1, BigDecimal.ZERO, bd("80000")),
                        new WarehouseLossRow(71, "PK-71", "loss", T_DELIVERED, "Sơ chế", 6, "LOT-6", 102, "Nho Mẫu Đơn",
                                bd("80000"), null, null, null, null, null, 0, bd("-0.500"), bd("80000"))),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        var dto = service.compute(1, D1, D1, in);
        assertMoney("0", dto.tong().doanh_thu_thuan(), "doanh thu 0");
        assertMoney("0", dto.tong().gia_von(), "giá vốn 0");
        assertMoney("120000", dto.tong().ton_that_kho(), "80k + 0.5kg * 80k = 120k");
        assertMoney("-120000", dto.tong().lai_lo_gop(), "lỗ 120k");
        assertDetailSumsMatchSummary(dto);
    }

    @Test
    void issue3Return3Good2Damaged1LossesOnly1Unit() {
        var in = new ReportInput(
                List.of(), List.of(), List.of(),
                List.of(issueLine(20, 3, 5, 1, "FF-1", "Hộp Táo", bd("80000"), BigDecimal.ONE, BigDecimal.ONE, -3, "80000")),
                List.of(), List.of(), List.of(),
                List.of(new ShipmentReturnRow(9, 19, 3, "DH3", T_DELIVERED, "Hỏng 1",
                        "[{\"lo_id\":5,\"sku_id\":1,\"sku\":\"FF-1\",\"ma_lo\":\"LOT-5\",\"da_xuat\":3,\"thuc_nhan\":3,\"dat\":2,\"hong\":1,\"thieu\":0}]",
                        88L, "PK-88")),
                List.of(new VariantInfoRow(1, "FF-1", 101, "Hộp Táo", BigDecimal.ONE, "kg", BigDecimal.ONE)),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        var dto = service.compute(1, D1, D1, in);
        assertMoney("0", dto.tong().doanh_thu_thuan(), "doanh thu 0");
        assertMoney("0", dto.tong().gia_von(), "chưa bán");
        assertMoney("160000", dto.tong().hang_nhan_hoan_dat_gia_tri(), "nhập lại 2 đơn vị đạt = 160k");
        assertMoney("80000", dto.tong().ton_that_hoan(), "chỉ tổn thất 1 đơn vị hỏng = 80k");
        assertMoney("-80000", dto.tong().lai_lo_gop(), "lỗ 80k");
        assertDetailSumsMatchSummary(dto);
    }

    @Test
    void onlinePrepaidThenCancelledAndFullRefundDoesNotCreateNegativeSalesRevenue() {
        var in = new ReportInput(
                List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(new RefundRow(31, 4, "DH4", null, bd("175000"), "Hủy đơn online", "completed", T_DELIVERED, T_DELIVERED.plusHours(1),
                        "FT-CANCEL", "cancelled", bd("25000"), null, null, bd("150000"))),
                List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(),
                List.of(new CashInRow(4, "DH4", bd("25000"), bd("175000"))),
                List.of(), List.of(), List.of());

        var dto = service.compute(1, D1, D1, in);
        assertMoney("0", dto.tong().doanh_thu_hang(), "chưa giao -> doanh thu 0");
        assertMoney("0", dto.tong().hoan_tien_hang(), "hoàn trả trước không làm âm doanh thu bán hàng");
        assertMoney("0", dto.tong().doanh_thu_thuan(), "doanh thu thuần 0");
        assertMoney("0", dto.tong().lai_lo_gop(), "lãi gộp 0");
        assertMoney("175000", dto.dong_tien().tien_thuc_thu(), "tiền thu vào 175k");
        assertMoney("175000", dto.dong_tien().tien_thuc_hoan(), "tiền hoàn ra 175k");
        assertMoney("175000", dto.dong_tien().tien_thuc_hoan_don_chua_giao(), "tách hoàn trả trước");
        assertMoney("25000", dto.van_chuyen().phi_ship_hoan(), "tách phần hoàn phí ship 25k");
        assertDetailSumsMatchSummary(dto);
    }

    @Test
    void approvedRefundIsShownAsPendingAndNotDeductedFromNetRevenueYet() {
        var in = new ReportInput(
                List.of(delivered(1, "DH1", "completed", "0", T_DELIVERED)),
                List.of(),
                List.of(skuItem(10, 1, 1, "FF-1", "Hộp Táo", 1, "150000", "150000")),
                List.of(issueLine(20, 1, 5, 1, "FF-1", "Hộp Táo", bd("80000"), BigDecimal.ONE, BigDecimal.ONE, -1, "80000")),
                List.of(),
                List.of(new RefundRow(32, 1, "DH1", 40L, bd("50000"), "Chờ chuyển khoản", "approved", T_DELIVERED.plusHours(1), null,
                        null, "completed", ZERO(), null, T_DELIVERED, bd("150000"))),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        var dto = service.compute(1, D1, D1, in);
        assertMoney("150000", dto.tong().doanh_thu_thuan(), "approved chưa trừ doanh thu thuần");
        assertMoney("70000", dto.tong().lai_lo_gop(), "lãi gộp hiện tại 70k");
        assertMoney("50000", dto.dong_tien().cho_hoan(), "chờ hoàn 50k");
        assertMoney("20000", dto.tong().lai_du_kien_sau_hoan(), "lãi dự kiến sau hoàn 20k");
        assertMoney("0", dto.dong_tien().tien_thuc_hoan(), "tiền thực hoàn 0");
        assertDetailSumsMatchSummary(dto);
    }

    @Test
    void crossMonthRefundExplainsNegativeNetRevenue() {
        LocalDateTime novDelivered = LocalDateTime.of(2026, 11, 29, 3, 0);
        LocalDateTime decCompleted = LocalDateTime.of(2026, 12, 15, 4, 0);
        var in = new ReportInput(
                List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(new RefundRow(33, 5, "DH-NOV", 42L, bd("150000"), "Hoàn khác tháng", "completed", decCompleted, decCompleted,
                        "FT-DEC", "completed", ZERO(), null, novDelivered, bd("150000"))),
                List.of(new ComplaintItemRow(42, 43, 15, 1, 5, 1L, "FF-1", "Hộp Táo", BigDecimal.ONE, "kg", null, null, 1, bd("150000"))),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        var dto = service.compute(1, D1, D1, in);
        assertMoney("-150000", dto.tong().doanh_thu_thuan(), "doanh thu thuần kỳ này âm 150k");
        assertMoney("-150000", dto.tong().lai_lo_gop(), "lãi lỗ gộp kỳ này âm 150k");
        assertTrue(dto.canh_bao().hoan_khac_ky());
        assertNotNull(dto.canh_bao().hoan_khac_ky_thong_bao());
        assertTrue(dto.canh_bao().hoan_khac_ky_thong_bao().contains("kỳ trước"));
        assertDetailSumsMatchSummary(dto);
    }

    @Test
    void multiLineMultiLotDiscountAndPartialRefundWithRemainderAllocateAccurately() {
        var in = new ReportInput(
                List.of(delivered(1, "DH-MULTI", "delivered", "0", T_DELIVERED)),
                List.of(),
                List.of(
                        skuItem(101, 1, 1, "FF-1", "Táo", 2, "100000", "180000"), // sau giảm 180k
                        skuItem(102, 1, 2, "FF-2", "Lê", 1, "90000", "90000"),
                        skuItem(103, 1, 3, "FF-3", "Nho", 1, "90000", "90000")),
                List.of(
                        issueLine(201, 1, 10, 1, "FF-1", "Táo", bd("50000"), BigDecimal.ONE, BigDecimal.ONE, -1, "50000"),
                        issueLine(202, 1, 11, 1, "FF-1", "Táo", bd("60000"), BigDecimal.ONE, BigDecimal.ONE, -1, "60000"),
                        issueLine(203, 1, 12, 2, "FF-2", "Lê", bd("40000"), BigDecimal.ONE, BigDecimal.ONE, -1, "40000"),
                        issueLine(204, 1, 13, 3, "FF-3", "Nho", bd("45000"), BigDecimal.ONE, BigDecimal.ONE, -1, "45000")),
                List.of(),
                // Hoàn 100.000đ đều cho 3 dòng bằng trọng số 1:1:1 -> chia dư 33.333,34 + 33.333,33 + 33.333,33 = 100.000,00
                List.of(new RefundRow(34, 1, "DH-MULTI", 50L, bd("100000"), "Hỏng nhẹ 3 phần", "completed", T_DELIVERED, T_DELIVERED.plusHours(2),
                        "FT-PART", "delivered", ZERO(), null, T_DELIVERED, bd("360000"))),
                List.of(
                        new ComplaintItemRow(50, 51, 101, 1, 1, 1L, "FF-1", "Táo", BigDecimal.ONE, "kg", null, null, 2, bd("180000")), // 90k
                        new ComplaintItemRow(50, 52, 102, 1, 1, 2L, "FF-2", "Lê", BigDecimal.ONE, "kg", null, null, 1, bd("90000")),  // 90k
                        new ComplaintItemRow(50, 53, 103, 1, 1, 3L, "FF-3", "Nho", BigDecimal.ONE, "kg", null, null, 1, bd("90000"))), // 90k
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        var dto = service.compute(1, D1, D1, in);
        assertMoney("360000", dto.tong().doanh_thu_hang(), "tổng sau giảm");
        assertMoney("100000", dto.tong().hoan_tien_hang(), "tổng hoàn đúng 100k");
        assertMoney("260000", dto.tong().doanh_thu_thuan(), "doanh thu thuần 260k");
        assertMoney("195000", dto.tong().gia_von(), "vốn 50k+60k+40k+45k = 195k");
        assertMoney("65000", dto.tong().lai_lo_gop(), "lãi 65k");
        assertDetailSumsMatchSummary(dto);
    }

    @Test
    void package500gAnd1kgCalculateCogsCorrectlyAndComboNeverDoubleCounted() {
        var in = new ReportInput(
                List.of(
                        delivered(1, "DH-500G", "completed", "0", T_DELIVERED),
                        delivered(2, "DH-COMBO", "delivered", "0", T_DELIVERED)),
                List.of(),
                List.of(
                        new OrderItemRow(10, 1, 44L, "FF-500G", 200L, "Nho", bd("500"), "g", null, null, 3, bd("70000"), bd("210000")),
                        new OrderItemRow(11, 2, null, null, null, null, null, null, 9L, "Combo Quà", 1, bd("250000"), bd("225000"))),
                List.of(
                        issueLine(20, 1, 5, 44, "FF-500G", "Nho", bd("80000"), bd("500"), bd("0.001"), -3, "40000"),
                        issueLine(21, 2, 6, 44, "FF-500G", "Nho", bd("80000"), bd("500"), bd("0.001"), -1, "40000"),
                        issueLine(22, 2, 7, 1, "FF-1KG", "Táo", bd("90000"), BigDecimal.ONE, BigDecimal.ONE, -1, "90000")),
                List.of(new ComboComponentRow(9, 44, 1), new ComboComponentRow(9, 1, 1)),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        var dto = service.compute(1, D1, D1, in);
        assertMoney("435000", dto.tong().doanh_thu_hang(), "210k + 225k");
        assertMoney("250000", dto.tong().gia_von(), "3*40k (120k) + combo(40k+90k=130k) = 250k");
        assertMoney("185000", dto.tong().lai_lo_gop(), "435k - 250k");
        assertEquals(2, dto.theo_san_pham().size(), "chỉ có 1 dòng FF-500G và 1 dòng Combo, không hiện thừa FF-1KG hay đếm trùng");
        var comboRow = dto.theo_san_pham().stream().filter(p -> "COMBO:9".equals(p.key())).findFirst().orElseThrow();
        assertMoney("130000", comboRow.gia_von(), "giá vốn combo gom đủ 2 thành phần");
        assertMoney("95000", comboRow.lai_lo_gop(), "225k - 130k = 95k");
        assertDetailSumsMatchSummary(dto);
    }

    @Test
    void missingOrSuspectCostTriggersWarningAndNeverSilentlyZeroesProfit() {
        var in = new ReportInput(
                List.of(
                        delivered(1, "DH-MISSING-ISSUE", "delivered", "0", T_DELIVERED),
                        delivered(2, "DH-SUSPECT-500G", "delivered", "0", T_DELIVERED)),
                List.of(),
                List.of(
                        skuItem(10, 1, 1, "FF-1", "Táo", 1, "100000", "100000"),
                        new OrderItemRow(11, 2, 44L, "FF-500G", 200L, "Nho", bd("500"), "g", null, null, 1, bd("150000"), bd("150000"))),
                List.of(
                        // Snapshot lịch sử sai hệ số 500g = 52.500.000 đ thay vì 52.500 đ
                        issueLine(22, 2, 6, 44, "FF-500G", "Nho", bd("105000"), bd("500"), bd("0.001"), -1, "52500000")),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        var dto = service.compute(1, D1, D1, in);
        assertTrue(dto.canh_bao().co_canh_bao_gia_von());
        assertEquals("Chưa đủ dữ liệu giá vốn", dto.canh_bao().thieu_gia_von_thong_bao());
        assertEquals(2, dto.canh_bao().thieu_gia_von().size());
        assertTrue(dto.theo_san_pham().stream().allMatch(RevenueReportDto.ProductRow::canh_bao_gia_von));
        assertDetailSumsMatchSummary(dto);
    }

    @Test
    void unallocatedRefundAndVietnamMidnightAndPrepaidAndInTransitAreHandledCleanly() {
        // 16:59:59 UTC ngày 15 = 23:59:59 ngày 15 VN; 17:00:00 UTC ngày 15 = 00:00:00 ngày 16 VN
        LocalDateTime dec15VnLate = LocalDateTime.of(2026, 12, 15, 16, 59, 59);
        LocalDateTime dec16VnEarly = LocalDateTime.of(2026, 12, 15, 17, 0, 0);

        var in = new ReportInput(
                List.of(
                        delivered(1, "DH-15", "delivered", "0", dec15VnLate),
                        delivered(2, "DH-16", "delivered", "0", dec16VnEarly)),
                List.of(),
                List.of(
                        skuItem(10, 1, 1, "FF-1", "Táo", 1, "100000", "100000"),
                        skuItem(11, 1, 2, "FF-2", "Lê", 1, "100000", "100000"),
                        skuItem(12, 2, 1, "FF-1", "Táo", 1, "100000", "100000")),
                List.of(
                        issueLine(20, 1, 5, 1, "FF-1", "Táo", bd("50000"), BigDecimal.ONE, BigDecimal.ONE, -1, "50000"),
                        issueLine(21, 1, 6, 2, "FF-2", "Lê", bd("50000"), BigDecimal.ONE, BigDecimal.ONE, -1, "50000"),
                        issueLine(22, 2, 5, 1, "FF-1", "Táo", bd("50000"), BigDecimal.ONE, BigDecimal.ONE, -1, "50000")),
                List.of(),
                // Hoàn 40k trên đơn nhiều dòng không có complaint_items -> Chưa phân bổ
                List.of(new RefundRow(35, 1, "DH-15", null, bd("40000"), "Thỏa thuận ngoài", "completed", dec15VnLate, dec16VnEarly,
                        "FT-UNALLOC", "delivered", ZERO(), null, dec15VnLate, bd("200000"))),
                List.of(), List.of(), List.of(), List.of(),
                // Hàng đang đi giao: không tính vào tổn thất
                List.of(new InTransitLineRow(99, "DH-SHIP", "in_transit", -2, bd("60000"), bd("60000"), BigDecimal.ONE, BigDecimal.ONE,
                        "LOT-9", "PK-99", "FF-9", "Cam", "kg")),
                List.of(), List.of(),
                List.of(new PrepaidOrderRow(100, "DH-PRE", bd("300000"), dec15VnLate)),
                List.of(new LegacyComplaintRow(4, "DEMO-1", "compensating", bd("10000"))),
                List.of(new LockedStockRow("LOT-LOCK", "Xoài", "FF-X", 5, D1, "locked")));

        var dto = service.compute(1, D1, D2, in);
        assertEquals(2, dto.theo_ngay().size(), "tách đúng 2 ngày VN 2026-12-16 và 2026-12-15");
        assertEquals("2026-12-16", dto.theo_ngay().get(0).ngay());
        assertEquals("2026-12-15", dto.theo_ngay().get(1).ngay());
        assertTrue(dto.theo_san_pham().stream().anyMatch(p -> RevenueReportService.UNALLOCATED_KEY.equals(p.key())
                && bd("40000").compareTo(p.hoan_tien_hang()) == 0));
        assertMoney("120000", dto.tong().hang_dang_giao_gia_tri(), "hàng đang đi giao tracked riêng");
        assertMoney("0", dto.tong().ton_that_hang(), "hàng đang đi giao và lô khóa chưa tính tổn thất");
        assertMoney("300000", dto.dong_tien().khach_tra_truoc_chua_giao(), "khách trả trước chưa giao");
        assertDetailSumsMatchSummary(dto);
    }

    @Test
    void validatesInvalidDateOrderAndExcessiveRange() {
        when(users.shopIdOf("owner@test")).thenReturn(Optional.of(1L));
        assertThrows(ApiException.class, () -> service.report("2026-12-20", "2026-12-01", "owner@test"));
        assertThrows(ApiException.class, () -> service.report("2025-01-01", "2026-12-31", "owner@test"));
        assertThrows(ApiException.class, () -> service.report("16-12-2026", "2026-12-16", "owner@test"));
    }

    private static BigDecimal ZERO() {
        return new BigDecimal("0.00");
    }
}
