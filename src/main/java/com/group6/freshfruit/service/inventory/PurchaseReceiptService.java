package com.group6.freshfruit.service.inventory;

import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.order.LineCheckRequest;
import com.group6.freshfruit.dto.inventory.PurchaseReceiptRequest;
import com.group6.freshfruit.repository.inventory.InventoryRepository;
import com.group6.freshfruit.repository.inventory.PurchaseReceiptRepository;
import com.group6.freshfruit.repository.inventory.SupplierProductRepository;
import com.group6.freshfruit.util.DocumentCode;
import com.group6.freshfruit.util.DriveLink;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.dto.inventory.PurchaseReceiptLineRequest;
import com.group6.freshfruit.service.notification.NotificationService;

/**
 * Quy tắc phiếu mua: nhà cung cấp còn hoạt động và hợp đồng chưa hết hạn, hạn dùng sau ngày thu hoạch, kiểm chất lượng một lần, lô chỉ sinh khi có kg đạt.
 * LUỒNG: staff/nhap-hang.js -> PurchaseReceiptController -> PurchaseReceiptService -> PurchaseReceiptRepository.
 *
 * LƯU Ý KHI SỬA:
 * - Lô chỉ sinh khi kiểm chất lượng có kg đạt (DB không cho tạo lô trước đó). Đừng chuyển việc tạo lô sang lúc lập phiếu.
 */
@Service
@Transactional
public class PurchaseReceiptService {

    private final PurchaseReceiptRepository receipts;
    private final InventoryRepository kho;
    private final UserRepository people;
    private final SupplierProductRepository supplierProducts;

    private final NotificationService notifications;

    PurchaseReceiptService(PurchaseReceiptRepository receipts, InventoryRepository kho, UserRepository people,
            NotificationService notifications, SupplierProductRepository supplierProducts) {
        this.supplierProducts = supplierProducts;
        this.notifications = notifications;
        this.people = people;
        this.receipts = receipts;
        this.kho = kho;
    }

    /** Danh sách phiếu mua cho màn Nhập hàng: mã, nhà cung cấp, ngày, tổng tiền, số dòng chưa kiểm. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> list() {
        return receipts.list();
    }

    /** Chi tiết một phiếu mua: thông tin chung kèm các dòng hàng (khóa "dong"). */
    @Transactional(readOnly = true)
    public Map<String, Object> get(long id) {
        var detail = new LinkedHashMap<>(receipts.find(id).orElseThrow(() -> ApiException.notFound("Không có phiếu mua này.")));
        detail.put("dong", receipts.lines(id));
        return detail;
    }

    /** Ghi link hợp đồng mua bán của phiếu (chủ shop); chuỗi rỗng là xóa. Trả link đã lưu, null nếu đã xóa. */
    public String saveContractLink(long id, String raw) {
        receipts.find(id).orElseThrow(() -> ApiException.notFound("Không có phiếu mua này."));
        String url = DriveLink.clean("url", raw, "Link hợp đồng");
        receipts.updateDocumentUrl(id, url);
        return url;
    }

    /** Lập phiếu mua (chủ shop): kiểm hết điều kiện rồi mới lưu phiếu và các dòng. Chưa sinh lô. Trả về id phiếu. */
    public long create(PurchaseReceiptRequest form, String email) {
        // Nhà cung cấp phải đang hợp tác và hợp đồng còn hạn
        if (!receipts.supplierActive(form.ncc_id())) {
            throw ApiException.invalid("ncc_id", "Nhà cung cấp không tồn tại hoặc đã ngừng.");
        }
        var today = DocumentCode.homNay();
        if (receipts.contractExpired(form.ncc_id(), today)) {
            throw ApiException.invalid("ncc_id", "Hợp đồng với nhà cung cấp đã hết hạn, gia hạn hợp đồng trước khi nhập hàng.");
        }
        String contractUrl = DriveLink.clean("hop_dong_url", form.hop_dong_url(), "Link hợp đồng");
        if (form.han_giao() != null && form.han_giao().isBefore(today)) {
            throw ApiException.invalid("han_giao", "Hạn giao hàng không được ở quá khứ.");
        }
        // Kiểm từng dòng: sản phẩm phải gắn với nhà cung cấp này và các ngày phải hợp lệ
        for (int i = 0; i < form.dong().size(); i++) {
            var line = form.dong().get(i);
            String at = "dong[" + i + "].";
            if (!receipts.productExists(line.san_pham_id())) throw ApiException.invalid(at + "san_pham_id", "Sản phẩm không tồn tại.");
            if (!supplierProducts.belongs(line.san_pham_id(), form.ncc_id())) {
                throw ApiException.invalid(at + "san_pham_id", "Sản phẩm chưa gắn với nhà cung cấp này. Gắn ở trang Nhà cung cấp trước khi nhập.");
            }
            var harvested = harvestDate(line, today);
            if (harvested.isAfter(today)) throw ApiException.invalid(at + "ngay_thu_hoach", "Ngày thu hoạch không được ở tương lai.");
            if (!line.han_dung().isAfter(harvested)) throw ApiException.invalid(at + "han_dung", "Hạn sử dụng phải sau ngày lập phiếu.");
            if (line.han_dung().isBefore(today)) throw ApiException.invalid(at + "han_dung", "Hạn sử dụng không được ở quá khứ.");
            if (form.han_giao() != null && !form.han_giao().isBefore(line.han_dung())) {
                throw ApiException.invalid("han_giao", "Hạn giao hàng phải trước hạn sử dụng.");
            }
        }
        // Mọi dòng hợp lệ mới lưu: phiếu trước, rồi từng dòng theo id phiếu
        long userId = user(email);
        long id = receipts.insertReceipt(people.shopId(), form.ncc_id(), DocumentCode.tao("PM"), today, userId,
                contractUrl, form.han_giao());
        for (var line : form.dong()) {
            receipts.insertLine(id, line.san_pham_id(), line.khoi_luong_kg(), line.don_gia(), harvestDate(line, today),
                    line.han_dung());
        }
        return id;
    }

    // shortcut: ngày thu hoạch nằm trong hợp đồng nên không nhập ở form; lô lấy ngày lập phiếu thay, nên ngày thu hoạch của lô là ngày nhập. Đổi khi nhóm cho phép cột harvested_on nhận NULL.
    /** Ngày thu hoạch của dòng; form không gửi thì lấy hôm nay. */
    private static java.time.LocalDate harvestDate(com.group6.freshfruit.dto.inventory.PurchaseReceiptLineRequest line, java.time.LocalDate today) {
        return line.ngay_thu_hoach() == null ? today : line.ngay_thu_hoach();
    }

    /** Kiểm một lần cả dòng: đạt thì nhận hết và sinh lô; không đạt thì từ chối nhập kho (không sinh lô). */
    public void check(long lineId, LineCheckRequest form, String email) {
        // Chỉ lấy được khối lượng khi dòng chưa kiểm, nên mỗi dòng chỉ kiểm một lần
        var quantity = receipts.uncheckedQuantity(lineId)
                .orElseThrow(() -> ApiException.conflict("dat", "Dòng không tồn tại hoặc đã được kiểm."));
        boolean passed = form.dat();
        boolean noReason = form.ly_do() == null || form.ly_do().isBlank();
        if (!passed && noReason) throw ApiException.invalid("ly_do", "Cần ghi lý do khi không đạt.");
        // Hạn sử dụng của lô: nhân viên xác nhận hoặc sửa theo hàng thật; bỏ trống thì lấy hạn trên phiếu của chủ shop.
        var dates = receipts.lineDates(lineId).orElseThrow();
        var onReceipt = dates[1];
        var expiry = form.han_dung() == null ? onReceipt : form.han_dung();
        if (passed) {
            var harvested = dates[0];
            if (expiry.isBefore(onReceipt) && noReason) throw ApiException.invalid("ly_do", "Hạn sử dụng thật sớm hơn hạn trên phiếu, cần ghi lý do.");
            if (!expiry.isAfter(harvested)) throw ApiException.invalid("han_dung", "Hạn sử dụng phải sau ngày nhập.");
            if (expiry.isBefore(DocumentCode.homNay())) throw ApiException.invalid("han_dung", "Hạn sử dụng đã quá hạn, không thể nhận là hàng đạt.");
        }
        // Đạt hay không đạt đều tính cho cả dòng; chỉ dòng đạt mới sinh lô vào kho
        var passedKg = passed ? quantity : java.math.BigDecimal.ZERO;
        var failedKg = passed ? java.math.BigDecimal.ZERO : quantity;
        receipts.markChecked(lineId, passedKg, failedKg, noReason ? null : form.ly_do().trim(), user(email));
        if (passed) receipts.insertLot(lineId, DocumentCode.tao("MN"), expiry);
        // Chỉ báo chủ shop khi có điều bất thường: bị từ chối hoặc hạn thật sớm hơn hạn trên phiếu.
        boolean earlier = passed && expiry.isBefore(onReceipt);
        if (!passed || earlier) {
            var line = receipts.describeLine(lineId);
            notifications.guiChoVaiTro("shop_owner", "system", "Kiểm hàng có bất thường: phiếu " + line.get("ma"),
                    line.get("ten_san_pham") + (passed ? "" : ": không đạt, từ chối nhập " + quantity.stripTrailingZeros().toPlainString() + " kg")
                            + (earlier ? ": hạn sử dụng thật " + expiry + " sớm hơn phiếu " + onReceipt : "")
                            + (noReason ? "" : ". Lý do: " + form.ly_do().trim()),
                    null);
        }
    }

    /** Đổi email đăng nhập thành id người dùng, để ghi ai lập phiếu hoặc ai kiểm. */
    private long user(String email) {
        return people.userId(email).orElseThrow(() -> ApiException.invalid(null, "Không xác định được người dùng."));
    }
}
