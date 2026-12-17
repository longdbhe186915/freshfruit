package com.group6.freshfruit.service;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.UpdateSupplierRequest;
import com.group6.freshfruit.dto.AddSupplierRequest;
import com.group6.freshfruit.dto.SupplierDto;
import com.group6.freshfruit.dto.SupplierProductsRequest;
import com.group6.freshfruit.entity.Supplier;
import com.group6.freshfruit.repository.ProductRepository;
import com.group6.freshfruit.repository.PurchaseReceiptRepository;
import com.group6.freshfruit.repository.SupplierProductRepository;
import com.group6.freshfruit.repository.SupplierRepository;
import com.group6.freshfruit.util.DriveLink;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc nhà cung cấp: số điện thoại và tên không trùng; chỉ ngừng hợp tác khi không còn dòng phiếu mua chờ kiểm chất lượng.
 * LUỒNG: shop-owner/nha-cung-cap.js -> SupplierController -> SupplierService -> SupplierRepository.
 */
@Service
@Transactional
public class SupplierService {

    private final SupplierRepository suppliers;
    private final ProductRepository products;
    private final PurchaseReceiptRepository receipts;
    private final SupplierProductRepository supplierProducts;

    SupplierService(SupplierRepository suppliers, ProductRepository products, PurchaseReceiptRepository receipts,
                    SupplierProductRepository supplierProducts) {
        this.suppliers = suppliers;
        this.products = products;
        this.receipts = receipts;
        this.supplierProducts = supplierProducts;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> receiptsOf(Long id) {
        suppliers.findById(id).orElseThrow(() -> ApiException.notFound("Không có nhà cung cấp này."));
        return receipts.listBySupplier(id);
    }

    @Transactional(readOnly = true)
    public List<SupplierDto> list() {
        var summary = receipts.summaryBySupplier();
        return suppliers.findAllByOrderByName().stream().map(s -> {
            var r = summary.get(s.getId());
            return new SupplierDto(s.getId(), s.getName(), s.getPhone(), s.getAddress(), s.isActive(),
                    r == null ? 0 : ((Number) r.get("so_phieu")).longValue(), r == null ? null : (String) r.get("lan_cuoi"),
                    s.getContractUrl(),
                    s.getContractSignedOn() == null ? null : s.getContractSignedOn().toString(),
                    s.getContractValidTo() == null ? null : s.getContractValidTo().toString());
        }).toList();
    }

    /** Mọi sản phẩm kèm nhà cung cấp hiện tại và cờ da_nhap (đã có dòng phiếu mua nên không đổi nhà cung cấp được nữa). */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> productAssignments() {
        return supplierProducts.listAll();
    }

    /**
     * Thay toàn bộ tập sản phẩm của nhà cung cấp. Sản phẩm đã từng nhập (có dòng phiếu mua) thì cố định: không bỏ, không chuyển đi.
     * Sản phẩm đang thuộc nhà cung cấp khác chỉ chuyển sang được khi chưa từng nhập.
     */
    public void setProducts(Long id, SupplierProductsRequest form) {
        var supplier = suppliers.findById(id).orElseThrow(() -> ApiException.notFound("Không có nhà cung cấp này."));
        var wanted = new HashSet<>(form.san_pham_ids());
        var current = new HashSet<Long>();
        for (var row : supplierProducts.listAll()) {
            // ncc_id là BIGINT UNSIGNED nên driver trả BigInteger; so theo số, không so equals với Long.
            if (row.get("ncc_id") instanceof Number owner && owner.longValue() == id) current.add(((Number) row.get("id")).longValue());
        }
        var touched = new HashSet<>(wanted);
        touched.addAll(current);
        if (touched.isEmpty()) return;
        var rows = supplierProducts.lockProducts(List.copyOf(touched));
        var found = new HashSet<Long>();
        var toAdd = new java.util.ArrayList<Long>();
        var toRemove = new java.util.ArrayList<Long>();
        for (var row : rows) {
            long pid = ((Number) row.get("id")).longValue();
            found.add(pid);
            var owner = row.get("ncc_id") == null ? null : ((Number) row.get("ncc_id")).longValue();
            boolean mine = id.equals(owner);
            if (wanted.contains(pid) == mine) continue;
            if (((Number) row.get("da_nhap")).intValue() != 0 && (mine || owner != null)) {
                throw ApiException.conflict("san_pham_ids", "Sản phẩm \"" + row.get("ten")
                        + "\" đã nhập hàng từ nhà cung cấp hiện tại nên không đổi được nữa.");
            }
            (mine ? toRemove : toAdd).add(pid);
        }
        if (!found.containsAll(wanted)) throw ApiException.notFound("Có sản phẩm không tồn tại.");
        if (!toAdd.isEmpty() && !supplier.isActive()) {
            throw ApiException.conflict(null, "Nhà cung cấp đã ngừng hợp tác, không gắn thêm sản phẩm được.");
        }
        if (!toRemove.isEmpty()) supplierProducts.unassign(toRemove);
        if (!toAdd.isEmpty()) supplierProducts.assign(id, toAdd);
    }

    public Long create(AddSupplierRequest form) {
        checkPhone(form.sdt(), null);
        checkName(form.ten(), null);
        var supplier = new Supplier();
        supplier.setShopId(products.shopId());
        supplier.setName(form.ten().trim());
        supplier.setPhone(form.sdt());
        supplier.setAddress(form.dia_chi().trim());
        supplier.setActive(true);
        setContract(supplier, form.hop_dong_url(), form.ngay_ky(), form.het_han());
        return suppliers.save(supplier).getId();
    }

    public void update(Long id, UpdateSupplierRequest form) {
        var supplier = suppliers.findById(id).orElseThrow(() -> ApiException.notFound("Không có nhà cung cấp này."));
        if (form.sdt() != null) {
            checkPhone(form.sdt(), id);
            supplier.setPhone(form.sdt());
        }
        if (form.ten() != null) {
            checkName(form.ten(), id);
            supplier.setName(form.ten().trim());
        }
        if (form.dia_chi() != null) supplier.setAddress(form.dia_chi());
        setContract(supplier, form.hop_dong_url(), form.ngay_ky(), form.het_han());
        if (form.hoat_dong() != null) {
            long unchecked = Boolean.FALSE.equals(form.hoat_dong()) ? receipts.uncheckedLines(id) : 0;
            if (unchecked > 0) {
                throw ApiException.conflict(null, "Còn " + unchecked + " dòng phiếu mua chưa kiểm chất lượng, kiểm xong mới ngừng hợp tác được.");
            }
            supplier.setActive(form.hoat_dong());
        }
    }

    /** null = giữ nguyên, chuỗi rỗng = xóa. Tính giá trị mới và kiểm xong mới gán, để lỗi không để lại entity đã đổi nửa chừng. */
    private static void setContract(Supplier supplier, String urlRaw, String signedRaw, String validRaw) {
        var url = urlRaw == null ? supplier.getContractUrl() : DriveLink.clean("hop_dong_url", urlRaw, "Link hợp đồng");
        var signed = signedRaw == null ? supplier.getContractSignedOn() : parseDate("ngay_ky", signedRaw);
        var validTo = validRaw == null ? supplier.getContractValidTo() : parseDate("het_han", validRaw);
        if (signed != null && validTo != null && validTo.isBefore(signed)) {
            throw ApiException.invalid("het_han", "Ngày hết hạn không được trước ngày ký.");
        }
        supplier.setContractUrl(url);
        supplier.setContractSignedOn(signed);
        supplier.setContractValidTo(validTo);
    }

    /** Chuỗi rỗng = xóa ngày. */
    private static java.time.LocalDate parseDate(String field, String raw) {
        if (raw.isEmpty()) return null;
        try {
            return java.time.LocalDate.parse(raw);
        } catch (java.time.format.DateTimeParseException e) {
            throw ApiException.invalid(field, "Ngày không hợp lệ.");
        }
    }

    private void checkName(String name, Long exceptId) {
        suppliers.findByNameIgnoreCase(name.trim()).filter(s -> !s.getId().equals(exceptId)).ifPresent(s -> {
            throw ApiException.conflict("ten", "Đã có nhà cung cấp cùng tên.");
        });
    }

    private void checkPhone(String phone, Long exceptId) {
        suppliers.findByPhone(phone).filter(s -> !s.getId().equals(exceptId)).ifPresent(s -> {
            throw ApiException.conflict("sdt", "Số điện thoại đã thuộc nhà cung cấp khác.");
        });
    }
}
