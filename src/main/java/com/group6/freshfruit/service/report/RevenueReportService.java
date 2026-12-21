package com.group6.freshfruit.service.report;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.report.RevenueReportDto;
import com.group6.freshfruit.dto.report.RevenueReportDto.Cashflow;
import com.group6.freshfruit.dto.report.RevenueReportDto.CostIssueWarning;
import com.group6.freshfruit.dto.report.RevenueReportDto.DailyRow;
import com.group6.freshfruit.dto.report.RevenueReportDto.Filter;
import com.group6.freshfruit.dto.report.RevenueReportDto.LegacyRefundComplaint;
import com.group6.freshfruit.dto.report.RevenueReportDto.LockedStockWarning;
import com.group6.freshfruit.dto.report.RevenueReportDto.ProductRow;
import com.group6.freshfruit.dto.report.RevenueReportDto.Shipping;
import com.group6.freshfruit.dto.report.RevenueReportDto.Summary;
import com.group6.freshfruit.dto.report.RevenueReportDto.TraceRow;
import com.group6.freshfruit.dto.report.RevenueReportDto.Warnings;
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
import com.group6.freshfruit.util.TimeUtil;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Báo cáo doanh thu thuần, giá vốn, tổn thất và lãi/lỗ gộp theo giờ Asia/Ho_Chi_Minh.
 * Tách phần tính toán thuần trong compute() để mọi nhánh nghiệp vụ đều kiểm thử được bằng BigDecimal chính xác.
 */
@Service
@Transactional(readOnly = true)
public class RevenueReportService {

    static final String COST_WARNING_TEXT = "Chưa đủ dữ liệu giá vốn";
    static final String COST_NOTE_TEXT = "Chưa bao gồm chi phí vận hành và chi phí giao hàng thực tế";
    static final String SHIPPING_NOTE_TEXT =
            "Chỉ thống kê phí ship thu khách và hoàn khách; không phải lợi nhuận giao hàng vì hệ thống chưa có chi phí giao hàng thực tế.";
    static final String UNALLOCATED_KEY = "CHUA_PHAN_BO";

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal COST_DIFF_TOLERANCE = new BigDecimal("0.05");
    private static final BigDecimal CENTS_IN_UNIT = new BigDecimal("100");
    private static final int MAX_RANGE_DAYS = 366;

    record ReportInput(
            List<DeliveredOrderRow> deliveredOrders,
            List<String> deliveredOrdersWithoutHistory,
            List<OrderItemRow> orderItems,
            List<IssueLineRow> issueLines,
            List<ComboComponentRow> comboComponents,
            List<RefundRow> refunds,
            List<ComplaintItemRow> complaintItems,
            List<ShipmentReturnRow> shipmentReturns,
            List<VariantInfoRow> variantInfos,
            List<WarehouseLossRow> warehouseLosses,
            List<InTransitLineRow> inTransitLines,
            List<CashInRow> cashInCod,
            List<CashInRow> cashInOnline,
            List<PrepaidOrderRow> prepaidUndelivered,
            List<LegacyComplaintRow> legacyRefundComplaints,
            List<LockedStockRow> lockedStock) {}

    private record ItemAllocationTarget(long orderItemId, String key, String sku, String name, BigDecimal weight) {}

    private static final class DailyAcc {
        final String ngay;
        int orders;
        BigDecimal revenue = ZERO;
        BigDecimal refunds = ZERO;
        BigDecimal cogs = ZERO;
        BigDecimal loss = ZERO;

        DailyAcc(String ngay) {
            this.ngay = ngay;
        }
    }

    private static final class ProductAcc {
        final String key;
        final String type;
        final String sku;
        final String name;
        long soldQty;
        BigDecimal revenue = ZERO;
        BigDecimal refunds = ZERO;
        BigDecimal cogs = ZERO;
        BigDecimal loss = ZERO;
        boolean costWarning;

        ProductAcc(String key, String type, String sku, String name) {
            this.key = key;
            this.type = type;
            this.sku = sku;
            this.name = name;
        }
    }

    private final RevenueReportRepository repo;
    private final UserRepository users;
    private final Clock clock;
    private final ObjectMapper json;

    RevenueReportService(RevenueReportRepository repo, UserRepository users, Clock clock, ObjectMapper json) {
        this.repo = repo;
        this.users = users;
        this.clock = clock;
        this.json = json;
    }

    public RevenueReportDto report(String tuRaw, String denRaw, String email) {
        return report(parseDate(tuRaw, "tu"), parseDate(denRaw, "den"), email);
    }

    public RevenueReportDto report(LocalDate tu, LocalDate den, String email) {
        long shopId = users.shopIdOf(email).orElseThrow(() -> ApiException.notFound("Không xác định được cửa hàng."));
        LocalDate todayVn = LocalDate.now(clock.withZone(TimeUtil.VN));
        LocalDate from = tu;
        LocalDate to = den;
        if (from == null && to == null) {
            to = todayVn;
            from = to.minusDays(29);
        } else if (from == null) {
            from = to.minusDays(29);
        } else if (to == null) {
            to = from.isAfter(todayVn) ? from : todayVn;
        }
        if (from.isAfter(to)) {
            throw ApiException.invalid("tu", "Từ ngày không được sau đến ngày.");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_RANGE_DAYS) {
            throw ApiException.invalid("den", "Khoảng thời gian báo cáo tối đa 366 ngày.");
        }

        LocalDateTime fromUtc = from.atStartOfDay(TimeUtil.VN).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        LocalDateTime toUtc = to.plusDays(1).atStartOfDay(TimeUtil.VN).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();

        var deliveredOrders = repo.deliveredOrders(shopId, fromUtc, toUtc);
        var refunds = repo.refunds(shopId, fromUtc, toUtc);
        var shipmentReturns = repo.shipmentReturns(shopId, fromUtc, toUtc);
        var warehouseLosses = repo.warehouseLosses(shopId, fromUtc, toUtc);

        Set<Long> itemOrderIds = new LinkedHashSet<>();
        for (var o : deliveredOrders) itemOrderIds.add(o.orderId());
        for (var r : refunds) itemOrderIds.add(r.orderId());
        var orderItems = repo.orderItems(itemOrderIds);

        Set<Long> issueOrderIds = new LinkedHashSet<>();
        for (var o : deliveredOrders) issueOrderIds.add(o.orderId());
        for (var sr : shipmentReturns) issueOrderIds.add(sr.orderId());
        var issueLines = repo.issueLines(issueOrderIds);

        Set<Long> comboIds = orderItems.stream()
                .map(OrderItemRow::comboId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        var comboComponents = repo.comboComponents(comboIds);

        Set<Long> complaintIds = refunds.stream()
                .map(RefundRow::complaintId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        var complaintItems = repo.complaintItems(complaintIds);

        Set<Long> returnVariantIds = collectReturnVariantIds(shipmentReturns);
        var variantInfos = repo.variantInfos(returnVariantIds);

        var inTransitLines = repo.inTransitIssuedLines(shopId, toUtc);
        var input = new ReportInput(
                deliveredOrders,
                repo.deliveredOrdersWithoutHistory(shopId),
                orderItems,
                issueLines,
                comboComponents,
                refunds,
                complaintItems,
                shipmentReturns,
                variantInfos,
                warehouseLosses,
                inTransitLines,
                repo.cashInCod(shopId, fromUtc, toUtc),
                repo.cashInOnline(shopId, fromUtc, toUtc),
                repo.prepaidUndeliveredOrders(shopId, toUtc),
                repo.legacyRefundComplaints(shopId),
                repo.lockedOrExpiredStock(shopId, todayVn));
        var result = compute(shopId, from, to, input);
        Set<String> costDocs = new LinkedHashSet<>();
        issueLines.forEach(line -> costDocs.add(line.docNo()));
        inTransitLines.forEach(line -> costDocs.add(line.docNo()));
        var w = result.canh_bao();
        var warnings = new Warnings(w.co_canh_bao_gia_von(), w.thieu_gia_von_thong_bao(),
                w.thieu_gia_von(), w.hoan_khac_ky(), w.hoan_khac_ky_thong_bao(),
                w.khieu_nai_cu_chua_co_phieu_hoan(), w.lo_khoa_het_han_cho_huy(),
                repo.costReconciliations(shopId, costDocs));
        return new RevenueReportDto(result.bo_loc(), result.tong(), result.dong_tien(), result.van_chuyen(),
                warnings, result.theo_ngay(), result.theo_san_pham(), result.truy_vet());
    }

    RevenueReportDto compute(long shopId, LocalDate from, LocalDate to, ReportInput in) {
        Map<LocalDate, DailyAcc> dailyMap = new TreeMap<>(Comparator.reverseOrder());
        Map<String, ProductAcc> productMap = new LinkedHashMap<>();
        List<TraceRow> traces = new ArrayList<>();
        List<CostIssueWarning> costWarnings = new ArrayList<>();

        for (String orderNo : in.deliveredOrdersWithoutHistory()) {
            costWarnings.add(new CostIssueWarning(
                    "THIEU_MOC_GIAO",
                    orderNo,
                    "—",
                    "—",
                    "—",
                    "Đơn đã giao thiếu lịch sử mốc delivered",
                    "Đơn " + orderNo + " ở trạng thái delivered/completed nhưng thiếu bản ghi thời điểm giao thành công."));
        }

        Map<Long, List<OrderItemRow>> itemsByOrder =
                in.orderItems().stream().collect(Collectors.groupingBy(OrderItemRow::orderId));
        Map<Long, List<IssueLineRow>> issuesByOrder =
                in.issueLines().stream().collect(Collectors.groupingBy(IssueLineRow::orderId));
        Map<Long, List<ComboComponentRow>> componentsByCombo =
                in.comboComponents().stream().collect(Collectors.groupingBy(ComboComponentRow::comboId));
        Map<Long, List<ComplaintItemRow>> itemsByComplaint =
                in.complaintItems().stream().collect(Collectors.groupingBy(ComplaintItemRow::complaintId));
        Map<Long, VariantInfoRow> variantInfoMap =
                in.variantInfos().stream().collect(Collectors.toMap(VariantInfoRow::variantId, v -> v, (a, b) -> a));

        BigDecimal totalGrossSales = ZERO;
        BigDecimal totalItemRefunds = ZERO;
        BigDecimal totalCogs = ZERO;
        BigDecimal totalReturnLoss = ZERO;
        BigDecimal totalWarehouseLoss = ZERO;
        BigDecimal returnGoodValue = ZERO;
        BigDecimal shipCollectedDelivered = ZERO;

        // 1. Đơn giao thành công: ghi nhận doanh thu sau giảm giá và giá vốn thực xuất đúng 1 lần (combo không cộng trùng).
        for (DeliveredOrderRow o : in.deliveredOrders()) {
            LocalDate vnDate = toVnDate(o.deliveredAtUtc());
            String isoTime = toIsoUtc(o.deliveredAtUtc());
            DailyAcc day = daily(dailyMap, vnDate);
            day.orders++;
            shipCollectedDelivered = shipCollectedDelivered.add(money(o.shipFee()));

            List<OrderItemRow> items = itemsByOrder.getOrDefault(o.orderId(), List.of());
            List<IssueLineRow> issues = issuesByOrder.getOrDefault(o.orderId(), List.of());

            Map<Long, BigDecimal> itemCogs = new LinkedHashMap<>();
            Map<Long, Set<String>> itemLots = new LinkedHashMap<>();
            Map<Long, Set<String>> itemDocs = new LinkedHashMap<>();
            Set<Long> itemWarned = new LinkedHashSet<>();

            if (issues.isEmpty() && !items.isEmpty()) {
                costWarnings.add(new CostIssueWarning(
                        "THIEU_PHIEU_XUAT",
                        o.orderNo(),
                        "—",
                        "—",
                        "—",
                        "Đơn đã giao chưa có phiếu xuất kho",
                        "Đơn " + o.orderNo() + " chưa có dòng phiếu issue trong kho nên không thể xác định giá vốn."));
                for (OrderItemRow oi : items) {
                    itemWarned.add(oi.id());
                }
            } else {
                allocateOrderIssueCogs(
                        o.orderNo(), items, issues, componentsByCombo, itemCogs, itemLots, itemDocs, itemWarned, costWarnings, productMap);
            }

            BigDecimal orderRevenue = ZERO;
            BigDecimal orderCogs = ZERO;
            for (OrderItemRow oi : items) {
                String key = itemKey(oi);
                String type = oi.comboId() != null ? "combo" : "sku";
                String sku = oi.comboId() != null ? "COMBO-" + oi.comboId() : nonBlank(oi.sku(), "SKU-" + oi.variantId());
                String name = itemName(oi);
                ProductAcc acc = product(productMap, key, type, sku, name);

                BigDecimal rev = money(oi.netPaid());
                BigDecimal cogs = itemCogs.getOrDefault(oi.id(), ZERO);
                boolean warned = itemWarned.contains(oi.id());
                if (warned) acc.costWarning = true;

                acc.soldQty += oi.quantity();
                acc.revenue = acc.revenue.add(rev);
                acc.cogs = acc.cogs.add(cogs);

                orderRevenue = orderRevenue.add(rev);
                orderCogs = orderCogs.add(cogs);

                traces.add(new TraceRow(
                        "BAN_HANG",
                        vnDate.toString(),
                        isoTime,
                        o.orderId(),
                        o.orderNo(),
                        key,
                        name,
                        joinOrDash(itemLots.get(oi.id())),
                        joinOrDash(itemDocs.get(oi.id())),
                        null,
                        null,
                        rev,
                        ZERO,
                        cogs,
                        ZERO,
                        rev.subtract(cogs),
                        warned,
                        oi.comboId() != null ? "Combo " + oi.quantity() + " phần" : "SL " + oi.quantity()));
            }
            // Phòng hờ dữ liệu thiếu dòng đơn nhưng có phiếu xuất: vẫn khớp tổng chi tiết với thẻ tổng.
            BigDecimal unmappedCogs = itemCogs.getOrDefault(-1L, ZERO);
            if (unmappedCogs.signum() > 0) {
                boolean warned = itemWarned.contains(-1L);
                ProductAcc unalloc = product(productMap, UNALLOCATED_KEY, "chua_phan_bo", "—", "Chưa phân bổ");
                unalloc.cogs = unalloc.cogs.add(unmappedCogs);
                if (warned) unalloc.costWarning = true;
                orderCogs = orderCogs.add(unmappedCogs);
                traces.add(new TraceRow(
                        "BAN_HANG",
                        vnDate.toString(),
                        isoTime,
                        o.orderId(),
                        o.orderNo(),
                        UNALLOCATED_KEY,
                        "Chưa phân bổ",
                        joinOrDash(itemLots.get(-1L)),
                        joinOrDash(itemDocs.get(-1L)),
                        null,
                        null,
                        ZERO,
                        ZERO,
                        unmappedCogs,
                        ZERO,
                        unmappedCogs.negate(),
                        warned,
                        "Phiếu xuất chưa khớp dòng đơn"));
            }

            day.revenue = day.revenue.add(orderRevenue);
            day.cogs = day.cogs.add(orderCogs);
            totalGrossSales = totalGrossSales.add(orderRevenue);
            totalCogs = totalCogs.add(orderCogs);
        }

        // 2. Hoàn tiền từ order_refunds: phân biệt completed và approved, tách đơn chưa từng giao & phí ship.
        BigDecimal actualRefundTotal = ZERO;
        BigDecimal actualRefundUndelivered = ZERO;
        BigDecimal pendingRefundTotal = ZERO;
        int pendingRefundCount = 0;
        BigDecimal pendingRefundDelivered = ZERO;
        BigDecimal pendingRefundUndelivered = ZERO;
        BigDecimal shipRefunded = ZERO;
        int crossPeriodRefundCount = 0;
        BigDecimal crossPeriodRefundAmount = ZERO;

        for (RefundRow r : in.refunds()) {
            boolean wasDelivered = r.deliveredAtUtc() != null
                    || List.of("delivered", "completed").contains(r.orderStatus());
            BigDecimal refundAmt = money(r.amount());
            BigDecimal orderItemsNet = money(r.itemsNetPaid());
            BigDecimal itemPart = refundAmt.min(orderItemsNet).max(ZERO);
            BigDecimal shipPart = refundAmt.subtract(itemPart).max(ZERO);

            if ("approved".equals(r.statusCode())) {
                pendingRefundTotal = pendingRefundTotal.add(refundAmt);
                pendingRefundCount++;
                if (wasDelivered) {
                    pendingRefundDelivered = pendingRefundDelivered.add(itemPart);
                } else {
                    pendingRefundUndelivered = pendingRefundUndelivered.add(refundAmt);
                }
                LocalDate appDate = toVnDate(r.approvedAtUtc());
                traces.add(new TraceRow(
                        "CHO_HOAN",
                        appDate.toString(),
                        toIsoUtc(r.approvedAtUtc()),
                        r.orderId(),
                        r.orderNo(),
                        UNALLOCATED_KEY,
                        wasDelivered ? "Chờ chuyển khoản hoàn đơn đã giao" : "Chờ hoàn đơn chưa giao",
                        "—",
                        "—",
                        r.id(),
                        "Đang chờ CK",
                        ZERO,
                        ZERO,
                        ZERO,
                        ZERO,
                        ZERO,
                        false,
                        "Chờ hoàn " + refundAmt.toPlainString() + " đ · " + nonBlank(r.reason(), "")));
                continue;
            }

            if (!"completed".equals(r.statusCode()) || r.completedAtUtc() == null) continue;

            LocalDate refDate = toVnDate(r.completedAtUtc());
            String isoTime = toIsoUtc(r.completedAtUtc());
            actualRefundTotal = actualRefundTotal.add(refundAmt);
            shipRefunded = shipRefunded.add(shipPart);

            if (!wasDelivered) {
                actualRefundUndelivered = actualRefundUndelivered.add(refundAmt);
                traces.add(new TraceRow(
                        "HOAN_TIEN_CHUA_GIAO",
                        refDate.toString(),
                        isoTime,
                        r.orderId(),
                        r.orderNo(),
                        "—",
                        "Hoàn trả trước đơn chưa giao",
                        "—",
                        "—",
                        r.id(),
                        nonBlank(r.transferRef(), "#" + r.id()),
                        ZERO,
                        ZERO,
                        ZERO,
                        ZERO,
                        ZERO,
                        false,
                        "Điều chỉnh dòng tiền: hoàn " + refundAmt.toPlainString() + " đ (hàng " + itemPart.toPlainString()
                                + " đ, ship " + shipPart.toPlainString() + " đ)"));
                continue;
            }

            if (r.deliveredAtUtc() == null || toVnDate(r.deliveredAtUtc()).isBefore(from)) {
                crossPeriodRefundCount++;
                crossPeriodRefundAmount = crossPeriodRefundAmount.add(itemPart);
            }

            totalItemRefunds = totalItemRefunds.add(itemPart);
            daily(dailyMap, refDate).refunds = daily(dailyMap, refDate).refunds.add(itemPart);

            List<ComplaintItemRow> cItems = r.complaintId() == null
                    ? List.of()
                    : itemsByComplaint.getOrDefault(r.complaintId(), List.of());
            List<OrderItemRow> oItems = itemsByOrder.getOrDefault(r.orderId(), List.of());

            Map<ItemAllocationTarget, BigDecimal> allocations = allocateRefund(itemPart, cItems, oItems);
            for (var e : allocations.entrySet()) {
                ItemAllocationTarget target = e.getKey();
                BigDecimal val = e.getValue();
                if (val.signum() == 0 && allocations.size() > 1) continue;
                String prodType = UNALLOCATED_KEY.equals(target.key())
                        ? "chua_phan_bo"
                        : (target.key().startsWith("COMBO:") ? "combo" : "sku");
                ProductAcc acc = product(productMap, target.key(), prodType, target.sku(), target.name());
                acc.refunds = acc.refunds.add(val);

                String note = "Phiếu hoàn #" + r.id()
                        + (r.complaintId() != null ? " (KN #" + r.complaintId() + ")" : "")
                        + (shipPart.signum() > 0 ? " · tách ship " + shipPart.toPlainString() + " đ" : "")
                        + (r.deliveredAtUtc() != null && toVnDate(r.deliveredAtUtc()).isBefore(from)
                                ? " · đơn giao ngày " + toVnDate(r.deliveredAtUtc())
                                : "");
                traces.add(new TraceRow(
                        "HOAN_TIEN",
                        refDate.toString(),
                        isoTime,
                        r.orderId(),
                        r.orderNo(),
                        target.key(),
                        target.name(),
                        "—",
                        "—",
                        r.id(),
                        nonBlank(r.transferRef(), "#" + r.id()),
                        ZERO,
                        val,
                        ZERO,
                        ZERO,
                        val.negate(),
                        false,
                        note));
            }
        }

        // 3. Nhận hàng hoàn kho (shipment_returns + return_in): hàng đạt nhập lại tồn không tính lỗ, phần hỏng/thiếu tính tổn thất theo giá vốn xuất.
        for (ShipmentReturnRow sr : in.shipmentReturns()) {
            LocalDate retDate = toVnDate(sr.receivedAtUtc());
            String isoTime = toIsoUtc(sr.receivedAtUtc());
            List<IssueLineRow> orderIssues = issuesByOrder.getOrDefault(sr.orderId(), List.of());
            Map<String, List<IssueLineRow>> issueByLotVariant = orderIssues.stream()
                    .collect(Collectors.groupingBy(i -> i.lotId() + ":" + i.variantId()));

            for (Map<String, Object> line : parseReturnLines(sr.lineDetailsJson())) {
                long lotId = toLong(line.get("lo_id"));
                long skuId = toLong(line.get("sku_id"));
                long issuedQty = toLong(line.get("da_xuat"));
                long goodQty = Math.max(0L, toLong(line.get("dat")));
                long damagedQty = toLong(line.get("hong"));
                long missingQty = toLong(line.get("thieu"));
                long unrecoveredQty = Math.max(0L, issuedQty - goodQty);
                String skuCode = nonBlank(str(line.get("sku")), "SKU-" + skuId);
                String lotCode = nonBlank(str(line.get("ma_lo")), "LO-" + lotId);

                VariantInfoRow info = variantInfoMap.get(skuId);
                String itemKey = "SKU:" + skuId;
                String itemName = info != null
                        ? variantLabel(info.productName(), info.packQty(), info.unitCode())
                        : skuCode;

                List<IssueLineRow> matchedIssues = issueByLotVariant.getOrDefault(lotId + ":" + skuId, List.of());
                BigDecimal unitCost = ZERO;
                boolean warned = false;
                String docs = nonBlank(sr.returnDocNo(), "Biên bản #" + sr.returnId());
                if (matchedIssues.isEmpty()) {
                    warned = true;
                    costWarnings.add(new CostIssueWarning(
                            "THIEU_PHIEU_XUAT_HOAN",
                            sr.orderNo(),
                            lotCode,
                            docs,
                            skuCode,
                            itemName,
                            "Không tìm thấy dòng phiếu issue gốc cho hàng hoàn về trên đơn " + sr.orderNo() + "."));
                } else {
                    BigDecimal totalIssuedCost = ZERO;
                    long sumQty = 0;
                    Set<String> docNos = new LinkedHashSet<>();
                    for (IssueLineRow il : matchedIssues) {
                        int q = Math.abs(il.quantityDelta());
                        sumQty += q;
                        totalIssuedCost = totalIssuedCost.add(money(il.unitCostSnapshot()).multiply(BigDecimal.valueOf(q)));
                        docNos.add(il.docNo());
                        if (checkVariantCost(
                                il.lotCostPerKg(),
                                il.packQty(),
                                il.factorToKg(),
                                il.unitCostSnapshot(),
                                "Phiếu xuất (nhận hoàn)",
                                sr.orderNo(),
                                il.lotCode(),
                                il.docNo(),
                                il.sku(),
                                itemName,
                                costWarnings)) {
                            warned = true;
                        }
                    }
                    if (sumQty > 0) {
                        unitCost = totalIssuedCost.divide(BigDecimal.valueOf(sumQty), 2, RoundingMode.HALF_UP);
                    }
                    if (sr.returnDocNo() != null) docNos.add(sr.returnDocNo());
                    docs = String.join(", ", docNos);
                }

                BigDecimal goodVal = unitCost.multiply(BigDecimal.valueOf(goodQty)).setScale(2, RoundingMode.HALF_UP);
                BigDecimal lossVal = unitCost.multiply(BigDecimal.valueOf(unrecoveredQty)).setScale(2, RoundingMode.HALF_UP);
                returnGoodValue = returnGoodValue.add(goodVal);

                if (goodQty > 0) {
                    traces.add(new TraceRow(
                            "NHAP_HOAN_DAT",
                            retDate.toString(),
                            isoTime,
                            sr.orderId(),
                            sr.orderNo(),
                            itemKey,
                            itemName,
                            lotCode,
                            docs,
                            null,
                            null,
                            ZERO,
                            ZERO,
                            ZERO,
                            ZERO,
                            ZERO,
                            warned,
                            "Giao thất bại nhập hoàn đạt " + goodQty + "/" + issuedQty + " gói (vốn nhập kho "
                                    + goodVal.toPlainString() + " đ)"));
                }
                if (unrecoveredQty > 0 || lossVal.signum() > 0) {
                    ProductAcc acc = product(productMap, itemKey, "sku", skuCode, itemName);
                    if (warned) acc.costWarning = true;
                    acc.loss = acc.loss.add(lossVal);
                    totalReturnLoss = totalReturnLoss.add(lossVal);
                    daily(dailyMap, retDate).loss = daily(dailyMap, retDate).loss.add(lossVal);

                    traces.add(new TraceRow(
                            "TON_THAT_HOAN_KHO",
                            retDate.toString(),
                            isoTime,
                            sr.orderId(),
                            sr.orderNo(),
                            itemKey,
                            itemName,
                            lotCode,
                            docs,
                            null,
                            null,
                            ZERO,
                            ZERO,
                            ZERO,
                            lossVal,
                            lossVal.negate(),
                            warned,
                            "Xuất " + issuedQty + ", đạt " + goodQty + ", hỏng " + damagedQty + ", thiếu " + missingQty));
                }
            }
        }

        // 4. Tổn thất trong kho: disposal (gói) và loss (kg hàng thô), bỏ qua reserve/release/packing/expiry_lock.
        for (WarehouseLossRow w : in.warehouseLosses()) {
            LocalDate lossDate = toVnDate(w.createdAtUtc());
            String isoTime = toIsoUtc(w.createdAtUtc());
            boolean isRawLoss = "loss".equals(w.docTypeCode()) && w.variantId() == null;

            String key;
            String prodType;
            String sku;
            String name;
            BigDecimal lossVal;
            boolean warned;
            String detailNote;

            if (isRawLoss) {
                key = "RAW_PRODUCT:" + w.productId();
                prodType = "hao_hut_tho";
                sku = "THÔ-" + w.productId();
                name = w.productName() + " (Hàng thô)";
                BigDecimal kgLost = money3(w.kgDelta()).abs();
                warned = checkRawLossCost(w, name, costWarnings);
                lossVal = kgLost.multiply(money(w.unitCostSnapshot())).setScale(2, RoundingMode.HALF_UP);
                detailNote = "Hao hụt kho " + kgLost.stripTrailingZeros().toPlainString() + " kg · " + nonBlank(w.reason(), "");
            } else {
                long qtyLost = Math.abs(w.quantityDelta());
                if (w.variantId() != null) {
                    key = "SKU:" + w.variantId();
                    prodType = "sku";
                    sku = nonBlank(w.sku(), "SKU-" + w.variantId());
                    name = variantLabel(w.productName(), w.packQty(), w.unitCode());
                    warned = checkVariantCost(
                            w.lotCostPerKg(),
                            w.packQty(),
                            w.factorToKg(),
                            w.unitCostSnapshot(),
                            "Phiếu kho (" + w.docTypeCode() + ")",
                            "—",
                            w.lotCode(),
                            w.docNo(),
                            sku,
                            name,
                            costWarnings);
                } else {
                    key = "RAW_PRODUCT:" + w.productId();
                    prodType = "hao_hut_tho";
                    sku = "THÔ-" + w.productId();
                    name = w.productName() + " (Hàng thô)";
                    warned = checkRawLossCost(w, name, costWarnings);
                }
                lossVal = money(w.unitCostSnapshot()).multiply(BigDecimal.valueOf(qtyLost)).setScale(2, RoundingMode.HALF_UP);
                detailNote = ("disposal".equals(w.docTypeCode()) ? "Hủy kho " : "Hao hụt ")
                        + qtyLost + " gói · " + nonBlank(w.reason(), "");
            }

            ProductAcc acc = product(productMap, key, prodType, sku, name);
            if (warned) acc.costWarning = true;
            acc.loss = acc.loss.add(lossVal);
            totalWarehouseLoss = totalWarehouseLoss.add(lossVal);
            daily(dailyMap, lossDate).loss = daily(dailyMap, lossDate).loss.add(lossVal);

            traces.add(new TraceRow(
                    "TON_THAT_KHO",
                    lossDate.toString(),
                    isoTime,
                    null,
                    "—",
                    key,
                    name,
                    w.lotCode(),
                    w.docNo(),
                    null,
                    null,
                    ZERO,
                    ZERO,
                    ZERO,
                    lossVal,
                    lossVal.negate(),
                    warned,
                    detailNote));
        }

        // 5. Hàng đang vận chuyển / chờ nhận hoàn kho (không tính thành tổn thất).
        BigDecimal inTransitValue = ZERO;
        Set<Long> inTransitOrders = new LinkedHashSet<>();
        for (InTransitLineRow it : in.inTransitLines()) {
            inTransitOrders.add(it.orderId());
            int q = Math.abs(it.quantityDelta());
            inTransitValue = inTransitValue.add(money(it.unitCostSnapshot()).multiply(BigDecimal.valueOf(q)));
            checkVariantCost(
                    it.lotCostPerKg(),
                    it.packQty(),
                    it.factorToKg(),
                    it.unitCostSnapshot(),
                    "Đang giao",
                    it.orderNo(),
                    it.lotCode(),
                    it.docNo(),
                    it.sku(),
                    variantLabel(it.productName(), it.packQty(), it.unitCode()),
                    costWarnings);
        }

        // 6. Khối dòng tiền và phí ship tách riêng.
        BigDecimal cashCod = ZERO;
        BigDecimal cashOnline = ZERO;
        BigDecimal cashShipCollected = ZERO;
        for (CashInRow c : in.cashInCod()) {
            BigDecimal amt = money(c.amount());
            cashCod = cashCod.add(amt);
            cashShipCollected = cashShipCollected.add(money(c.shipFee()).min(amt));
        }
        for (CashInRow c : in.cashInOnline()) {
            BigDecimal amt = money(c.amount());
            cashOnline = cashOnline.add(amt);
            cashShipCollected = cashShipCollected.add(money(c.shipFee()).min(amt));
        }
        BigDecimal cashTotalIn = cashCod.add(cashOnline);

        BigDecimal prepaidUndeliveredTotal = ZERO;
        for (PrepaidOrderRow p : in.prepaidUndelivered()) {
            prepaidUndeliveredTotal = prepaidUndeliveredTotal.add(money(p.netPrepaidAmount()));
        }

        BigDecimal totalLoss = totalReturnLoss.add(totalWarehouseLoss);
        BigDecimal netRevenue = totalGrossSales.subtract(totalItemRefunds);
        BigDecimal grossProfit = netRevenue.subtract(totalCogs).subtract(totalLoss);
        BigDecimal expectedProfitAfterPending = grossProfit.subtract(pendingRefundDelivered);

        List<DailyRow> dailyRows = dailyMap.values().stream()
                .map(d -> {
                    BigDecimal dNet = d.revenue.subtract(d.refunds);
                    BigDecimal dProfit = dNet.subtract(d.cogs).subtract(d.loss);
                    return new DailyRow(d.ngay, d.orders, d.revenue, d.refunds, dNet, d.cogs, d.loss, dProfit);
                })
                .toList();

        List<ProductRow> productRows = productMap.values().stream()
                .map(p -> {
                    BigDecimal pNet = p.revenue.subtract(p.refunds);
                    BigDecimal pProfit = pNet.subtract(p.cogs).subtract(p.loss);
                    return new ProductRow(
                            p.key, p.type, p.sku, p.name, p.soldQty, p.revenue, p.refunds, pNet, p.cogs, p.loss, pProfit, p.costWarning);
                })
                .sorted(Comparator.comparing((ProductRow p) -> UNALLOCATED_KEY.equals(p.key()) ? 1 : 0)
                        .thenComparing(p -> p.doanh_thu_hang().add(p.ton_that()).add(p.hoan_tien_hang()), Comparator.reverseOrder())
                        .thenComparing(ProductRow::ten_hang))
                .toList();

        traces.sort(Comparator.comparing(TraceRow::thoi_diem, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(TraceRow::ngay, Comparator.reverseOrder()));

        boolean hasCostWarning = !costWarnings.isEmpty();
        boolean crossPeriod = crossPeriodRefundCount > 0;
        String crossPeriodNote = crossPeriod
                ? "Kỳ này có " + crossPeriodRefundCount + " phiếu hoàn tiền (" + crossPeriodRefundAmount.toPlainString()
                        + " đ) của đơn đã giao ở kỳ trước. Nếu tiền hoàn lớn hơn doanh thu phát sinh trong kỳ, doanh thu thuần có thể âm."
                : null;

        List<LegacyRefundComplaint> legacyList = in.legacyRefundComplaints().stream()
                .map(c -> new LegacyRefundComplaint(c.complaintId(), c.orderNo(), c.statusCode(), c.amount()))
                .toList();

        List<LockedStockWarning> lockedList = in.lockedStock().stream()
                .map(l -> new LockedStockWarning(
                        l.lotCode(),
                        l.productName(),
                        l.sku(),
                        l.onHand(),
                        l.expiresOn() == null ? "—" : l.expiresOn().toString(),
                        l.lotStatus()))
                .toList();

        return new RevenueReportDto(
                new Filter(from.toString(), to.toString(), TimeUtil.VN.getId(), shopId),
                new Summary(
                        totalGrossSales,
                        totalItemRefunds,
                        netRevenue,
                        totalCogs,
                        totalReturnLoss,
                        totalWarehouseLoss,
                        totalLoss,
                        grossProfit,
                        expectedProfitAfterPending,
                        in.deliveredOrders().size(),
                        returnGoodValue,
                        inTransitValue,
                        inTransitOrders.size(),
                        COST_NOTE_TEXT),
                new Cashflow(
                        cashTotalIn,
                        cashCod,
                        cashOnline,
                        actualRefundTotal,
                        actualRefundUndelivered,
                        pendingRefundTotal,
                        pendingRefundCount,
                        pendingRefundDelivered,
                        pendingRefundUndelivered,
                        prepaidUndeliveredTotal,
                        in.prepaidUndelivered().size()),
                new Shipping(
                        shipCollectedDelivered,
                        cashShipCollected,
                        shipRefunded,
                        shipCollectedDelivered.subtract(shipRefunded),
                        SHIPPING_NOTE_TEXT),
                new Warnings(
                        hasCostWarning,
                        hasCostWarning ? COST_WARNING_TEXT : null,
                        costWarnings,
                        crossPeriod,
                        crossPeriodNote,
                        legacyList,
                        lockedList),
                dailyRows,
                productRows,
                traces);
    }

    /** Phân bổ giá vốn các phiếu issue của một đơn về từng order_item (SKU hoặc Combo), đảm bảo tổng khớp tuyệt đối. */
    private static void allocateOrderIssueCogs(
            String orderNo,
            List<OrderItemRow> items,
            List<IssueLineRow> issues,
            Map<Long, List<ComboComponentRow>> componentsByCombo,
            Map<Long, BigDecimal> itemCogsOut,
            Map<Long, Set<String>> itemLotsOut,
            Map<Long, Set<String>> itemDocsOut,
            Set<Long> itemWarnedOut,
            List<CostIssueWarning> costWarnings,
            Map<String, ProductAcc> productMap) {

        Map<Long, List<IssueLineRow>> issuesByVariant =
                issues.stream().collect(Collectors.groupingBy(IssueLineRow::variantId));

        for (var entry : issuesByVariant.entrySet()) {
            long variantId = entry.getKey();
            List<IssueLineRow> variantIssues = entry.getValue();

            BigDecimal variantTotalCogs = ZERO;
            boolean warned = false;
            Set<String> lotCodes = new LinkedHashSet<>();
            Set<String> docNos = new LinkedHashSet<>();
            for (IssueLineRow il : variantIssues) {
                int q = Math.abs(il.quantityDelta());
                BigDecimal lineCost = money(il.unitCostSnapshot()).multiply(BigDecimal.valueOf(q)).setScale(2, RoundingMode.HALF_UP);
                variantTotalCogs = variantTotalCogs.add(lineCost);
                lotCodes.add(il.lotCode());
                docNos.add(il.docNo());
                if (checkVariantCost(
                        il.lotCostPerKg(),
                        il.packQty(),
                        il.factorToKg(),
                        il.unitCostSnapshot(),
                        "Phiếu xuất",
                        orderNo,
                        il.lotCode(),
                        il.docNo(),
                        il.sku(),
                        variantLabel(il.productName(), il.packQty(), il.unitCode()),
                        costWarnings)) {
                    warned = true;
                }
            }

            List<ItemAllocationTarget> consumers = new ArrayList<>();
            for (OrderItemRow oi : items) {
                if (oi.comboId() != null) {
                    int qtyInCombo = componentsByCombo.getOrDefault(oi.comboId(), List.of()).stream()
                            .filter(c -> c.variantId() == variantId)
                            .mapToInt(ComboComponentRow::qtyInCombo)
                            .sum();
                    if (qtyInCombo > 0) {
                        BigDecimal demand = BigDecimal.valueOf((long) oi.quantity() * qtyInCombo);
                        consumers.add(new ItemAllocationTarget(oi.id(), itemKey(oi), "COMBO-" + oi.comboId(), itemName(oi), demand));
                    }
                } else if (Objects.equals(oi.variantId(), variantId)) {
                    consumers.add(new ItemAllocationTarget(
                            oi.id(), itemKey(oi), nonBlank(oi.sku(), "SKU-" + variantId), itemName(oi), BigDecimal.valueOf(oi.quantity())));
                }
            }

            if (consumers.isEmpty()) {
                itemCogsOut.merge(-1L, variantTotalCogs, BigDecimal::add);
                itemLotsOut.computeIfAbsent(-1L, k -> new LinkedHashSet<>()).addAll(lotCodes);
                itemDocsOut.computeIfAbsent(-1L, k -> new LinkedHashSet<>()).addAll(docNos);
                if (warned) itemWarnedOut.add(-1L);
                continue;
            }

            Map<ItemAllocationTarget, BigDecimal> split = distributeProportional(variantTotalCogs, consumers);
            for (var alloc : split.entrySet()) {
                long oiId = alloc.getKey().orderItemId();
                itemCogsOut.merge(oiId, alloc.getValue(), BigDecimal::add);
                itemLotsOut.computeIfAbsent(oiId, k -> new LinkedHashSet<>()).addAll(lotCodes);
                itemDocsOut.computeIfAbsent(oiId, k -> new LinkedHashSet<>()).addAll(docNos);
                if (warned) itemWarnedOut.add(oiId);
            }
        }
    }

    /** Phân bổ khoản hoàn tiền hàng theo complaint_items; không đủ căn cứ thì đưa vào Chưa phân bổ. */
    static Map<ItemAllocationTarget, BigDecimal> allocateRefund(
            BigDecimal itemRefund, List<ComplaintItemRow> complaintItems, List<OrderItemRow> orderItems) {
        if (itemRefund.signum() <= 0) return Map.of();

        if (!complaintItems.isEmpty()) {
            List<ItemAllocationTarget> targets = new ArrayList<>();
            for (ComplaintItemRow ci : complaintItems) {
                if (ci.claimQty() <= 0 || ci.orderQty() <= 0 || money(ci.netPaidSnapshot()).signum() <= 0) {
                    return Map.of(unallocatedTarget(), itemRefund);
                }
                BigDecimal weight = money(ci.netPaidSnapshot())
                        .multiply(BigDecimal.valueOf(ci.claimQty()))
                        .divide(BigDecimal.valueOf(ci.orderQty()), 6, RoundingMode.HALF_UP);
                String key = ci.comboId() != null ? "COMBO:" + ci.comboId() : "SKU:" + ci.variantId();
                String sku = ci.comboId() != null ? "COMBO-" + ci.comboId() : nonBlank(ci.sku(), "SKU-" + ci.variantId());
                String name = ci.comboId() != null
                        ? nonBlank(ci.comboName(), "Combo #" + ci.comboId())
                        : variantLabel(ci.productName(), ci.packQty(), ci.unitCode());
                targets.add(new ItemAllocationTarget(ci.orderItemId(), key, sku, name, weight));
            }
            // Gộp các complaint_item trùng key trong cùng khiếu nại trước khi chia.
            return mergeByKey(distributeProportional(itemRefund, targets));
        }

        // Hoàn không gắn complaint_id: chỉ gán cho SKU/Combo nếu toàn đơn chỉ có đúng 1 loại hàng.
        Map<String, ItemAllocationTarget> distinctItems = new LinkedHashMap<>();
        for (OrderItemRow oi : orderItems) {
            String key = itemKey(oi);
            String sku = oi.comboId() != null ? "COMBO-" + oi.comboId() : nonBlank(oi.sku(), "SKU-" + oi.variantId());
            distinctItems.putIfAbsent(key, new ItemAllocationTarget(oi.id(), key, sku, itemName(oi), BigDecimal.ONE));
        }
        if (distinctItems.size() == 1) {
            return Map.of(distinctItems.values().iterator().next(), itemRefund);
        }
        return Map.of(unallocatedTarget(), itemRefund);
    }

    /** Chia số tiền theo trọng số bằng phương pháp phần dư lớn nhất ở đơn vị 0.01 để tổng luôn bằng total. */
    static Map<ItemAllocationTarget, BigDecimal> distributeProportional(
            BigDecimal total, List<ItemAllocationTarget> targets) {
        Map<ItemAllocationTarget, BigDecimal> result = new LinkedHashMap<>();
        if (targets.isEmpty() || total.signum() == 0) {
            for (var t : targets) result.put(t, ZERO);
            return result;
        }
        if (targets.size() == 1) {
            result.put(targets.get(0), total.setScale(2, RoundingMode.HALF_UP));
            return result;
        }
        BigDecimal totalWeight = targets.stream().map(ItemAllocationTarget::weight).reduce(ZERO, BigDecimal::add);
        if (totalWeight.signum() <= 0) {
            result.put(targets.get(0), total.setScale(2, RoundingMode.HALF_UP));
            for (int i = 1; i < targets.size(); i++) result.put(targets.get(i), ZERO);
            return result;
        }

        long totalCents = total.setScale(2, RoundingMode.HALF_UP).multiply(CENTS_IN_UNIT).longValueExact();
        long[] floors = new long[targets.size()];
        BigDecimal[] remainders = new BigDecimal[targets.size()];
        long assigned = 0;

        for (int i = 0; i < targets.size(); i++) {
            BigDecimal exactCents = BigDecimal.valueOf(totalCents)
                    .multiply(targets.get(i).weight())
                    .divide(totalWeight, 10, RoundingMode.DOWN);
            long f = exactCents.longValue();
            floors[i] = f;
            remainders[i] = exactCents.subtract(BigDecimal.valueOf(f));
            assigned += f;
        }
        long leftover = totalCents - assigned;
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < targets.size(); i++) order.add(i);
        order.sort((a, b) -> {
            int cmp = remainders[b].compareTo(remainders[a]);
            return cmp != 0 ? cmp : Integer.compare(a, b);
        });
        for (int k = 0; k < leftover; k++) {
            floors[order.get(k % order.size())]++;
        }
        for (int i = 0; i < targets.size(); i++) {
            result.put(targets.get(i), BigDecimal.valueOf(floors[i]).divide(CENTS_IN_UNIT, 2, RoundingMode.UNNECESSARY));
        }
        return result;
    }

    private static Map<ItemAllocationTarget, BigDecimal> mergeByKey(Map<ItemAllocationTarget, BigDecimal> raw) {
        Map<String, ItemAllocationTarget> canonical = new LinkedHashMap<>();
        Map<String, BigDecimal> sums = new LinkedHashMap<>();
        for (var e : raw.entrySet()) {
            canonical.putIfAbsent(e.getKey().key(), e.getKey());
            sums.merge(e.getKey().key(), e.getValue(), BigDecimal::add);
        }
        Map<ItemAllocationTarget, BigDecimal> merged = new LinkedHashMap<>();
        for (var e : sums.entrySet()) {
            merged.put(canonical.get(e.getKey()), e.getValue());
        }
        return merged;
    }

    private static boolean checkVariantCost(
            BigDecimal lotCostPerKg,
            BigDecimal packQty,
            BigDecimal factorToKg,
            BigDecimal recordedSnapshot,
            String source,
            String orderNo,
            String lotCode,
            String docNo,
            String sku,
            String itemName,
            List<CostIssueWarning> out) {
        if (lotCostPerKg == null || lotCostPerKg.signum() <= 0 || recordedSnapshot == null || recordedSnapshot.signum() <= 0) {
            out.add(new CostIssueWarning(
                    "THIEU_GIA_VON",
                    orderNo,
                    lotCode,
                    docNo,
                    sku,
                    itemName,
                    source + " " + docNo + " (lô " + lotCode + ", " + sku + "): thiếu giá nhập lô hoặc giá vốn snapshot <= 0."));
            return true;
        }
        if (packQty != null && factorToKg != null) {
            BigDecimal expected = lotCostPerKg.multiply(packQty).multiply(factorToKg).setScale(2, RoundingMode.HALF_UP);
            if (recordedSnapshot.subtract(expected).abs().compareTo(COST_DIFF_TOLERANCE) > 0) {
                out.add(new CostIssueWarning(
                        "NGHI_SAI_GIA_VON",
                        orderNo,
                        lotCode,
                        docNo,
                        sku,
                        itemName,
                        source + " " + docNo + " (lô " + lotCode + ", " + sku + "): giá vốn ghi nhận "
                                + recordedSnapshot.toPlainString() + " đ/gói lệch so với giá chuẩn theo biến thể lô "
                                + expected.toPlainString() + " đ/gói."));
                return true;
            }
        }
        return false;
    }

    private static boolean checkRawLossCost(WarehouseLossRow w, String itemName, List<CostIssueWarning> out) {
        if (w.lotCostPerKg() == null || w.lotCostPerKg().signum() <= 0
                || w.unitCostSnapshot() == null || w.unitCostSnapshot().signum() <= 0) {
            out.add(new CostIssueWarning(
                    "THIEU_GIA_VON",
                    "—",
                    w.lotCode(),
                    w.docNo(),
                    "THÔ-" + w.productId(),
                    itemName,
                    "Phiếu hao hụt " + w.docNo() + " (lô " + w.lotCode() + "): thiếu giá vốn/kg."));
            return true;
        }
        BigDecimal expected = w.lotCostPerKg().setScale(2, RoundingMode.HALF_UP);
        if (w.unitCostSnapshot().subtract(expected).abs().compareTo(COST_DIFF_TOLERANCE) > 0) {
            out.add(new CostIssueWarning(
                    "NGHI_SAI_GIA_VON",
                    "—",
                    w.lotCode(),
                    w.docNo(),
                    "THÔ-" + w.productId(),
                    itemName,
                    "Phiếu hao hụt " + w.docNo() + " (lô " + w.lotCode() + "): giá vốn ghi nhận "
                            + w.unitCostSnapshot().toPlainString() + " đ/kg lệch với giá nhập lô "
                            + expected.toPlainString() + " đ/kg."));
            return true;
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> parseReturnLines(String lineDetailsJson) {
        if (lineDetailsJson == null || lineDetailsJson.isBlank()) return List.of();
        try {
            return List.of(json.readValue(lineDetailsJson, Map[].class));
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    private Set<Long> collectReturnVariantIds(List<ShipmentReturnRow> shipmentReturns) {
        Set<Long> ids = new LinkedHashSet<>();
        for (ShipmentReturnRow sr : shipmentReturns) {
            for (Map<String, Object> row : parseReturnLines(sr.lineDetailsJson())) {
                long skuId = toLong(row.get("sku_id"));
                if (skuId > 0) ids.add(skuId);
            }
        }
        return ids;
    }

    private static LocalDate parseDate(String raw, String field) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return LocalDate.parse(raw.trim());
        } catch (java.time.format.DateTimeParseException e) {
            throw ApiException.invalid(field, "Ngày không hợp lệ (định dạng YYYY-MM-DD).");
        }
    }

    private static DailyAcc daily(Map<LocalDate, DailyAcc> map, LocalDate date) {
        return map.computeIfAbsent(date, d -> new DailyAcc(d.toString()));
    }

    private static ProductAcc product(Map<String, ProductAcc> map, String key, String type, String sku, String name) {
        return map.computeIfAbsent(key, k -> new ProductAcc(k, type, sku, name));
    }

    private static ItemAllocationTarget unallocatedTarget() {
        return new ItemAllocationTarget(-1L, UNALLOCATED_KEY, "—", "Chưa phân bổ", BigDecimal.ONE);
    }

    private static String itemKey(OrderItemRow oi) {
        return oi.comboId() != null ? "COMBO:" + oi.comboId() : "SKU:" + oi.variantId();
    }

    private static String itemName(OrderItemRow oi) {
        if (oi.comboId() != null) return nonBlank(oi.comboName(), "Combo #" + oi.comboId());
        return variantLabel(oi.productName(), oi.packQty(), oi.unitCode());
    }

    private static String variantLabel(String productName, BigDecimal packQty, String unitCode) {
        String p = nonBlank(productName, "Sản phẩm");
        if (packQty == null || unitCode == null) return p;
        return p + " (" + packQty.stripTrailingZeros().toPlainString() + " " + unitCode + ")";
    }

    private static LocalDate toVnDate(LocalDateTime utc) {
        return utc.atZone(ZoneOffset.UTC).withZoneSameInstant(TimeUtil.VN).toLocalDate();
    }

    private static String toIsoUtc(LocalDateTime utc) {
        return utc == null ? null : utc.atZone(ZoneOffset.UTC).toInstant().toString();
    }

    private static BigDecimal money(BigDecimal v) {
        return v == null ? ZERO : v.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal money3(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static long toLong(Object v) {
        return v instanceof Number n ? n.longValue() : 0L;
    }

    private static String str(Object v) {
        return v == null ? null : v.toString();
    }

    private static String nonBlank(String s, String fallback) {
        return (s == null || s.isBlank()) ? fallback : s;
    }

    private static String joinOrDash(Set<String> values) {
        return values == null || values.isEmpty() ? "—" : String.join(", ", values);
    }
}
