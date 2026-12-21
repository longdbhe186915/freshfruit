package com.group6.freshfruit.dto.report;

import java.math.BigDecimal;
import java.util.List;

/** Kết quả báo cáo doanh thu, lãi/lỗ gộp, dòng tiền, phí ship và truy vết cho Chủ shop. */
public record RevenueReportDto(
        Filter bo_loc,
        Summary tong,
        Cashflow dong_tien,
        Shipping van_chuyen,
        Warnings canh_bao,
        List<DailyRow> theo_ngay,
        List<ProductRow> theo_san_pham,
        List<TraceRow> truy_vet) {

    public record Filter(String tu_ngay, String den_ngay, String mui_gio, long shop_id) {}

    public record Summary(
            BigDecimal doanh_thu_hang,
            BigDecimal hoan_tien_hang,
            BigDecimal doanh_thu_thuan,
            BigDecimal gia_von,
            BigDecimal ton_that_hoan,
            BigDecimal ton_that_kho,
            BigDecimal ton_that_hang,
            BigDecimal lai_lo_gop,
            BigDecimal lai_du_kien_sau_hoan,
            int so_don_giao_thanh_cong,
            BigDecimal hang_nhan_hoan_dat_gia_tri,
            BigDecimal hang_dang_giao_gia_tri,
            int hang_dang_giao_so_van_don,
            String ghi_chu_chi_phi) {}

    public record Cashflow(
            BigDecimal tien_thuc_thu,
            BigDecimal tien_thuc_thu_cod,
            BigDecimal tien_thuc_thu_online,
            BigDecimal tien_thuc_hoan,
            BigDecimal tien_thuc_hoan_don_chua_giao,
            BigDecimal cho_hoan,
            int cho_hoan_so_phieu,
            BigDecimal cho_hoan_don_da_giao,
            BigDecimal cho_hoan_don_chua_giao,
            BigDecimal khach_tra_truoc_chua_giao,
            int khach_tra_truoc_so_don) {}

    public record Shipping(
            BigDecimal phi_ship_thu_don_giao,
            BigDecimal phi_ship_thuc_thu,
            BigDecimal phi_ship_hoan,
            BigDecimal phi_ship_rong,
            String ghi_chu) {}

    public record CostIssueWarning(
            String loai,
            String ma_don,
            String ma_lo,
            String ma_phieu,
            String sku,
            String ten_hang,
            String chi_tiet) {}

    public record LegacyRefundComplaint(long khieu_nai_id, String ma_don, String trang_thai, BigDecimal so_tien) {}

    public record LockedStockWarning(
            String ma_lo, String ten_san_pham, String sku, long ton_hien_tai, String han_dung, String trang_thai_lo) {}

    public record CostReconciliation(String ma_phieu, String ma_lo, String sku,
            BigDecimal gia_von_goc, BigDecimal gia_von_doi_soat) {}

    public record Warnings(
            boolean co_canh_bao_gia_von,
            String thieu_gia_von_thong_bao,
            List<CostIssueWarning> thieu_gia_von,
            boolean hoan_khac_ky,
            String hoan_khac_ky_thong_bao,
            List<LegacyRefundComplaint> khieu_nai_cu_chua_co_phieu_hoan,
            List<LockedStockWarning> lo_khoa_het_han_cho_huy,
            List<CostReconciliation> gia_von_da_doi_soat) {
        public Warnings(boolean co_canh_bao_gia_von, String thieu_gia_von_thong_bao,
                List<CostIssueWarning> thieu_gia_von, boolean hoan_khac_ky, String hoan_khac_ky_thong_bao,
                List<LegacyRefundComplaint> khieu_nai_cu_chua_co_phieu_hoan,
                List<LockedStockWarning> lo_khoa_het_han_cho_huy) {
            this(co_canh_bao_gia_von,thieu_gia_von_thong_bao,thieu_gia_von,hoan_khac_ky,
                    hoan_khac_ky_thong_bao,khieu_nai_cu_chua_co_phieu_hoan,lo_khoa_het_han_cho_huy,List.of());
        }
    }

    public record DailyRow(
            String ngay,
            int so_don,
            BigDecimal doanh_thu_hang,
            BigDecimal hoan_tien_hang,
            BigDecimal doanh_thu_thuan,
            BigDecimal gia_von,
            BigDecimal ton_that,
            BigDecimal lai_lo_gop) {}

    public record ProductRow(
            String key,
            String loai_hang,
            String sku,
            String ten_hang,
            long so_luong_ban,
            BigDecimal doanh_thu_hang,
            BigDecimal hoan_tien_hang,
            BigDecimal doanh_thu_thuan,
            BigDecimal gia_von,
            BigDecimal ton_that,
            BigDecimal lai_lo_gop,
            boolean canh_bao_gia_von) {}

    public record TraceRow(
            String loai_su_kien,
            String ngay,
            String thoi_diem,
            Long don_id,
            String ma_don,
            String key,
            String ten_hang,
            String ma_lo,
            String ma_phieu_kho,
            Long phieu_hoan_id,
            String ma_giao_dich_hoan,
            BigDecimal doanh_thu_hang,
            BigDecimal hoan_tien_hang,
            BigDecimal gia_von,
            BigDecimal ton_that,
            BigDecimal lai_lo_gop,
            boolean canh_bao_gia_von,
            String ghi_chu) {}
}
