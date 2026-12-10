package com.group6.freshfruit.config;

import static java.util.Map.entry;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/**
 * Màn hình back-office vận hành kho (giao diện mock, chưa có dữ liệu thật).
 * Mọi màn dùng chung một template; nội dung do JS vẽ theo {@code data-page}.
 */
@Controller
public class BackOfficePageController {

    /** group: tên file bo-{group}.js cần nạp thêm; roles: vai trò thấy màn này. */
    record Page(String title, String description, String roles, String group) {}

    static final Map<String, Page> PAGES = Map.ofEntries(
            entry("danh-muc", new Page("Danh mục", "Danh mục sản phẩm: ẩn/hiện và thứ tự hiển thị trên web.", "owner", "catalog")),
            entry("san-pham", new Page("Sản phẩm", "Danh sách sản phẩm, lọc, bật/tắt bán.", "owner", "catalog")),
            entry("san-pham-sua", new Page("Thông tin, ảnh và biến thể sản phẩm", "Ba bước: thông tin, ảnh, biến thể và giá.", "owner", "catalog")),
            entry("gia", new Page("Giá bán", "Đặt, đổi giá và xem lịch sử đổi giá theo biến thể.", "owner", "catalog")),
            entry("nha-cung-cap", new Page("Nhà cung cấp", "Nhà cung cấp bên ngoài cho phiếu mua.", "owner", "catalog")),
            entry("phieu-mua", new Page("Phiếu mua", "Nhập hàng mua ngoài, mỗi dòng sinh một lô.", "staff", "warehouse")),
            entry("phieu-mua-lap", new Page("Lập phiếu mua", "Chọn nhà cung cấp và nhập các dòng hàng.", "staff", "warehouse")),
            entry("phieu-mua-chi-tiet", new Page("Chi tiết phiếu mua", "Các lô đã sinh và kiểm tra chất lượng từng dòng.", "staff", "warehouse")),
            entry("lo", new Page("Lô hàng", "Lô thu hoạch và lô mua ngoài, hạn dùng, trạng thái.", "owner staff", "warehouse")),
            entry("lo-chi-tiet", new Page("Chi tiết lô", "Nguồn, khối lượng, hạn dùng, tem QR và lịch sử khóa.", "owner staff", "warehouse")),
            entry("tem", new Page("Tem QR", "Xem và in tem theo lô và SKU.", "owner staff", "warehouse")),
            entry("dong-goi", new Page("Đóng gói và hao hụt", "Đóng gói từ lô đã đạt, ghi hao hụt.", "staff", "warehouse")),
            entry("ton-kho", new Page("Tồn kho", "Tổng quan và bảng tồn thực tế, đang giữ, khả dụng.", "staff", "warehouse")),
            entry("xuat-kho", new Page("Xuất kho", "Hàng đợi đơn đã xác nhận, xếp theo ngày giao.", "staff", "warehouse")),
            entry("xuat-kho-chi-tiet", new Page("Lấy hàng và xuất kho", "Đối chiếu QR từng dòng rồi hoàn tất xuất.", "staff", "warehouse")),
            entry("huy-hang", new Page("Hủy hàng", "Lập phiếu hủy cho lô hết hạn hoặc hàng hư.", "staff", "warehouse")),
            entry("dieu-chinh-ton", new Page("Điều chỉnh tồn", "So sánh tồn hệ thống với số thực đếm.", "owner staff", "warehouse")),
            entry("hoan-ve", new Page("Hàng hoàn về kho", "Nhập lại tồn cho hàng đạt từ đơn đã xuất.", "staff", "warehouse")),
            entry("phieu-kho", new Page("Phiếu kho", "Tra cứu chứng từ kho, chỉ đọc.", "staff", "warehouse")),
            entry("bao-cao", new Page("Báo cáo", "Lợi nhuận gộp, doanh thu theo ngày, giá nhập và giá bán.", "owner", "report")),
            entry("khoa-lo", new Page("Khóa lô hết hạn", "Tác vụ khóa lô quá hạn và lịch sử.", "owner", "report")),
            entry("so-do", new Page("Sơ đồ điều hướng", "Các luồng nghiệp vụ và màn hình theo thứ tự bước.", "owner staff", "report"))
);

    @GetMapping("/admin/van-hanh/{page}")
    String page(@PathVariable String page, Model model) {
        Page p = PAGES.get(page);
        if (p == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        model.addAttribute("key", "bo-" + page);
        model.addAttribute("p", p);
        return "admin/van-hanh/trang";
    }
}
