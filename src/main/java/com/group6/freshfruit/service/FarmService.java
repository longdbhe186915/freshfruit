package com.group6.freshfruit.service;

import static com.group6.freshfruit.repository.FarmRepository.DanhSach.*;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.FarmRequest.*;
import com.group6.freshfruit.repository.ProductRepository;
import com.group6.freshfruit.repository.FarmRepository;
import com.group6.freshfruit.repository.FarmRepository.DanhSach;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc: mã nhà kính không trùng; quy trình đã dùng cho mùa vụ thì không sửa hoặc xóa.
 * LUỒNG: farm-owner/*.js -> FarmController -> FarmService -> FarmRepository.
 */
@Service
@Transactional
public class FarmService {

    private final FarmRepository farm;
    private final ProductRepository products;

    FarmService(FarmRepository farm, ProductRepository products) {
        this.farm = farm;
        this.products = products;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> page(DanhSach list, int page, int size, String keyword) {
        int limit = Math.min(Math.max(size, 1), 100);
        int offset = (Math.min(Math.max(page, 1), 100_000) - 1) * limit;
        String like = "%" + keyword.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        long shop = products.shopId();
        return Map.of("data", farm.page(list, shop, like, limit, offset),
                "meta", Map.of("tong", farm.count(list, shop, like)));
    }

    // ---------- Nhà kính ----------

    public long createGreenhouse(NhaKinh f) {
        String code = "NK-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
        return farm.insert("INSERT INTO greenhouses (shop_id, code, name, area_m2, description, status_code) VALUES (?, ?, ?, ?, ?, 'active')",
                products.shopId(), code, f.name().trim(), f.area_m2(), text(f.description()));
    }

    public void updateGreenhouse(long id, NhaKinh f) {
        requireGreenhouse(id);
        if (occupied(id) && !farm.exists("SELECT COUNT(*) FROM greenhouses WHERE id = ? AND area_m2 = ?", id, f.area_m2())) {
            throw ApiException.conflict("area_m2", "Không thể đổi diện tích khi đang trồng.");
        }
        farm.update("UPDATE greenhouses SET name = ?, area_m2 = ?, description = ? WHERE id = ?",
                f.name().trim(), f.area_m2(), text(f.description()), id);
    }

    public void setGreenhouseStatus(long id, String status) {
        requireGreenhouse(id);
        if (!"active".equals(status) && occupied(id)) {
            throw ApiException.conflict("status_code", "Nhà kính đang có mùa vụ, chưa thể ngừng hoặc bảo trì.");
        }
        farm.update("UPDATE greenhouses SET status_code = ? WHERE id = ?", status, id);
    }

    private boolean occupied(long id) {
        return !farm.rows("SELECT id FROM crop_cycles WHERE greenhouse_id = ? AND occupies_greenhouse = 1 FOR UPDATE", id).isEmpty();
    }

    private void requireGreenhouse(long id) {
        if (farm.rows("SELECT id FROM greenhouses WHERE id = ? AND shop_id = ? FOR UPDATE", id, products.shopId()).isEmpty()) {
            throw ApiException.notFound("Không có nhà kính này.");
        }
    }

    // ---------- Giống cây ----------

    public long createPlantType(PlantType type) {
        uniqueTypeName(type.name().strip(),0);
        return farm.insert("INSERT INTO plant_types (name,shelf_life_days,is_active) VALUES (?,?,1)",
                type.name().trim(), type.shelf_life_days());
    }

    private void uniqueTypeName(String name, long id) {
        if (GENERIC_TYPE.equalsIgnoreCase(name) || farm.exists("SELECT COUNT(*) FROM plant_types WHERE name=? AND id<>?",name,id))
            throw ApiException.conflict("name","Tên loại cây đã tồn tại hoặc được dành riêng cho shop.");
    }

    private void lockType(long id) {
        if (farm.rows("SELECT id FROM plant_types WHERE id=? AND name<>? FOR UPDATE",id,GENERIC_TYPE).isEmpty())
            throw ApiException.notFound("Không tìm thấy loại cây trong danh mục canh tác.");
    }

    public void updatePlantType(long id, PlantType type) {
        lockType(id);
        uniqueTypeName(type.name().strip(),id);
        for (var row:farm.rows("SELECT name FROM plant_varieties WHERE plant_type_id=? FOR UPDATE",id))
            checkVarietyName(type.name(),row.get("name").toString());
        farm.update("UPDATE plant_types SET name=?,shelf_life_days=? WHERE id=?",type.name().strip(),type.shelf_life_days(),id);
    }

    public void setPlantTypeActive(long id, boolean active) {
        lockType(id);
        if (!active && !farm.rows("SELECT id FROM plant_varieties WHERE plant_type_id=? AND is_active=1 LIMIT 1 FOR UPDATE",id).isEmpty())
            throw ApiException.conflict(null,"Ngừng tất cả giống đang hoạt động trước khi ngừng loại cây.");
        farm.update("UPDATE plant_types SET is_active=? WHERE id=?",active,id);
    }

    public void deletePlantType(long id) {
        lockType(id);
        if (!farm.rows("SELECT id FROM plant_varieties WHERE plant_type_id=? LIMIT 1 FOR UPDATE",id).isEmpty()
                || !farm.rows("SELECT id FROM cultivation_procedures WHERE plant_type_id=? LIMIT 1 FOR UPDATE",id).isEmpty()
                || !farm.rows("SELECT id FROM products WHERE plant_type_id=? LIMIT 1 FOR UPDATE",id).isEmpty())
            throw ApiException.conflict(null,"Chỉ xóa loại cây khi không còn giống, quy trình hoặc sản phẩm liên kết.");
        farm.update("DELETE FROM plant_types WHERE id=?",id);
    }

    public void deleteVariety(long id) {
        long shop=products.shopId();
        farm.rows("SELECT v.id, pr.id AS product_id FROM plant_varieties v LEFT JOIN products pr ON pr.id=v.product_id WHERE v.id=? FOR UPDATE",id);
        var rows=farm.rows("SELECT v.product_id FROM plant_varieties v LEFT JOIN products pr ON pr.id=v.product_id AND pr.shop_id=? "
                + "WHERE v.id=? AND "+FarmRepository.UNUSED_DRAFT+" FOR UPDATE",shop,id);
        if (rows.isEmpty()) throw ApiException.conflict(null,"Giống không tồn tại hoặc sản phẩm không còn là bản nháp nguyên gốc chưa dùng.");
        if (!farm.rows("SELECT id FROM crop_cycles WHERE variety_id=? LIMIT 1 FOR UPDATE",id).isEmpty())
            throw ApiException.conflict(null,"Giống đã từng lập vụ. Hãy ngừng sử dụng để giữ lịch sử.");
        var product=rows.getFirst().get("product_id");
        if (farm.update("DELETE FROM plant_varieties WHERE id=?",id)!=1)
            throw ApiException.conflict(null,"Không thể xóa giống.");
        if (product!=null && farm.update("DELETE FROM products WHERE id=? AND shop_id=? AND status_code='draft'",product,shop)!=1)
            throw ApiException.conflict(null,"Không thể xóa sản phẩm nháp. Giống đã được giữ lại.");
    }

    static void checkVarietyName(String type, String name) {
        String prefix = normalized(type), value = normalized(name);
        if (!value.equals(prefix) && !value.startsWith(prefix+" ") && !value.startsWith(prefix+"-"))
            throw ApiException.invalid("name","Tên giống phải bắt đầu bằng “"+type+"”.");
    }

    private static String normalized(String name) {
        return java.text.Normalizer.normalize(name,java.text.Normalizer.Form.NFC)
                .replaceAll("(?U)\\s+"," ").strip().toLowerCase(java.util.Locale.ROOT);
    }

    public long createVariety(GiongCay f) {
        validateVariety(f, 0);
        long product = draft(f);
        addPhoto(product, f.photo());
        return farm.insert("INSERT INTO plant_varieties (plant_type_id,name,traits,expected_growth_days,suitable_conditions,is_active,product_id,density,default_procedure_id) VALUES (?,?,?,?,?,1,?,?,?)",
                f.plant_type_id(), f.name().strip(), f.traits().strip(), f.expected_growth_days(), text(f.suitable_conditions()), product, f.density(), f.procedure_id());
    }

    private long draft(GiongCay f) {
        long shop = products.shopId();
        farm.rows("SELECT id FROM shops WHERE id=? FOR UPDATE", shop);
        long category = pendingCategory(shop);
        checkProductName(category, f.name().strip(), 0);
        return farm.insert("INSERT INTO products(shop_id,category_id,plant_type_id,name,description,status_code) VALUES (?,?,?,?,?,'draft')",
                shop, category, f.plant_type_id(), f.name().strip(), f.traits().strip());
    }

    long pendingCategory(long shop) {
        var found = farm.rows("SELECT id, is_visible + 0 AS visible FROM categories WHERE shop_id=? AND name=? FOR UPDATE", shop, PENDING);
        if (found.isEmpty()) return farm.insert("INSERT INTO categories(shop_id,name,is_visible) VALUES (?,?,0)", shop, PENDING);
        if (((Number) found.getFirst().get("visible")).intValue()!=0)
            throw ApiException.conflict("name","Danh mục Chờ phân loại phải được ẩn.");
        return ((Number) found.getFirst().get("id")).longValue();
    }

    private void checkProductName(long category, String name, long product) {
        if (!farm.rows("SELECT id FROM products WHERE category_id=? AND name=? AND id<>? FOR UPDATE",category,name,product).isEmpty())
            throw ApiException.conflict("name","Danh mục đã có sản phẩm cùng tên.");
    }

    public void updateVariety(long id, GiongCay f) {
        validateVariety(f, id);
        var rows = farm.rows("SELECT v.product_id,v.name,v.plant_type_id,p.category_id FROM plant_varieties v LEFT JOIN products p ON p.id=v.product_id AND p.shop_id=? WHERE v.id=? FOR UPDATE",products.shopId(),id);
        if (rows.isEmpty()) throw ApiException.notFound("Không có giống cây này.");
        var row = rows.getFirst();
        String name = f.name().strip();
        boolean changed = !name.equals(row.get("name")) || !f.plant_type_id().toString().equals(row.get("plant_type_id").toString());
        if (changed && farm.exists("SELECT COUNT(*) FROM crop_cycles WHERE variety_id=?", id))
            throw ApiException.conflict("name","Giống đã lập vụ, không thể đổi tên hoặc loại cây.");
        long product;
        if (row.get("product_id") == null) product = draft(f);
        else {
            if (row.get("category_id") == null) throw ApiException.conflict("name","Sản phẩm không thuộc shop.");
            product = ((Number) row.get("product_id")).longValue();
            if (changed) {
                checkProductName(((Number) row.get("category_id")).longValue(),name,product);
                farm.update("UPDATE products SET name=?,plant_type_id=? WHERE id=?",name,f.plant_type_id(),product);
            }
        }
        addPhoto(product, f.photo());
        farm.update("UPDATE plant_varieties SET plant_type_id=?,name=?,traits=?,expected_growth_days=?,suitable_conditions=?,product_id=?,density=?,default_procedure_id=? WHERE id=?",
                f.plant_type_id(), name, f.traits().strip(), f.expected_growth_days(), text(f.suitable_conditions()), product,f.density(),f.procedure_id(),id);
    }

    private void addPhoto(long product, String photo) {
        if (photo == null || photo.isBlank()) return;
        if (!photo.matches("/uploads/[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}[.](jpg|png|webp)"))
            throw ApiException.invalid("photo", "Hãy tải ảnh JPG, PNG hoặc WebP lên.");
        if (!farm.rows("SELECT id FROM product_images WHERE product_id=? LIMIT 1 FOR UPDATE", product).isEmpty())
            throw ApiException.conflict("photo", "Sản phẩm đã có ảnh. Tải lại danh sách giống.");
        farm.update("INSERT INTO product_images(product_id,url,is_primary) VALUES (?,?,1)", product, photo);
    }

    private void validateVariety(GiongCay f, long id) {
        var types=farm.rows("SELECT name FROM plant_types WHERE id=? AND is_active=1 AND name<>? FOR UPDATE",f.plant_type_id(),GENERIC_TYPE);
        if (types.isEmpty()) throw ApiException.invalid("plant_type_id","Chọn loại cây đang hoạt động.");
        checkVarietyName(types.getFirst().get("name").toString(),f.name());
        if (f.procedure_id() != null && farm.rows("SELECT id FROM cultivation_procedures WHERE id=? AND plant_type_id=? AND status_code='active' FOR UPDATE",f.procedure_id(),f.plant_type_id()).isEmpty())
            throw ApiException.invalid("procedure_id","Quy trình phải đang hoạt động và cùng loại cây.");
        if (!farm.rows("SELECT id FROM plant_varieties WHERE plant_type_id=? AND name=? AND id<>? FOR UPDATE",f.plant_type_id(),f.name().strip(),id).isEmpty())
            throw ApiException.conflict("name","Tên giống đã tồn tại trong loại cây này.");
    }

    public void setVarietyActive(long id, boolean active) {
        var rows=farm.rows("SELECT t.is_active+0 AS type_active FROM plant_varieties v JOIN plant_types t ON t.id=v.plant_type_id WHERE v.id=? FOR UPDATE",id);
        if (rows.isEmpty()) throw ApiException.notFound("Không có giống cây này.");
        if (active && ((Number) rows.getFirst().get("type_active")).intValue()==0)
            throw ApiException.conflict(null,"Hãy kích hoạt loại cây trước khi kích hoạt giống.");
        if (!active && !farm.rows("SELECT id FROM crop_cycles WHERE variety_id=? AND (occupies_greenhouse=1 OR status_code NOT IN ('completed','cancelled')) LIMIT 1 FOR UPDATE",id).isEmpty())
            throw ApiException.conflict(null,"Giống còn trong kế hoạch, mùa vụ hoặc nhà kính đang sử dụng.");
        farm.update("UPDATE plant_varieties SET is_active = ? WHERE id = ?", active, id);
    }

    static final String PENDING = "Chờ phân loại";
    static final String GENERIC_TYPE = "Trái cây tươi";

    private void requirePlantType(long id) {
        if (farm.rows("SELECT id FROM plant_types WHERE id=? AND is_active=1 AND name<>? FOR UPDATE", id,GENERIC_TYPE).isEmpty()) {
            throw ApiException.invalid("plant_type_id", "Loại cây không tồn tại.");
        }
    }

    // ---------- Quy trình ----------

    @Transactional(readOnly = true)
    public Map<String, Object> procedure(long id) {
        var found = farm.rows("SELECT id, plant_type_id, name, version, standards_note, status_code FROM cultivation_procedures WHERE id = ?", id);
        if (found.isEmpty()) throw ApiException.notFound("Không có quy trình này.");
        var result = new java.util.LinkedHashMap<>(found.get(0));
        result.put("applied", farm.rows("SELECT c.id, g.name AS greenhouse_name, v.name AS variety_name FROM crop_cycles c "
                + "JOIN greenhouses g ON g.id=c.greenhouse_id JOIN plant_varieties v ON v.id=c.variety_id "
                + "WHERE c.shop_id=? AND c.procedure_id=? ORDER BY c.id DESC", products.shopId(), id));
        result.put("stages", farm.rows("SELECT id, seq, name, expected_days, watering_guide, fertilizing_guide, pest_guide, environment_guide "
                + "FROM procedure_stages WHERE procedure_id = ? ORDER BY seq", id));
        return result;
    }

    public long createProcedure(QuyTrinh f) {
        requirePlantType(f.plant_type_id());
        if (farm.exists("SELECT COUNT(*) FROM cultivation_procedures WHERE plant_type_id = ? AND name = ?", f.plant_type_id(), f.name().trim())) {
            throw ApiException.conflict("name", "Quy trình đã tồn tại.");
        }
        long id = farm.insert("INSERT INTO cultivation_procedures (plant_type_id, name, version, standards_note, status_code) "
                + "VALUES (?, ?, 1, ?, 'active')", f.plant_type_id(), f.name().trim(), text(f.standards_note()));
        saveStages(id, f.stages());
        return id;
    }

    private Map<String, Object> unusedProcedure(long id) {
        var rows = farm.rows("SELECT name, plant_type_id FROM cultivation_procedures WHERE id = ? FOR UPDATE", id);
        if (rows.isEmpty()) throw ApiException.notFound("Không có quy trình này.");
        if (!farm.rows("SELECT id FROM crop_cycles WHERE procedure_id = ? LIMIT 1 FOR UPDATE", id).isEmpty()) {
            throw ApiException.conflict(null, "Quy trình đã áp dụng cho mùa vụ, không thể sửa hoặc xóa.");
        }
        if (!farm.rows("SELECT id FROM plant_varieties WHERE default_procedure_id=? LIMIT 1 FOR UPDATE", id).isEmpty()) {
            throw ApiException.conflict(null, "Hãy gỡ quy trình khỏi giống cây trước.");
        }
        return rows.getFirst();
    }

    public void deleteProcedure(long id) {
        unusedProcedure(id);
        farm.update("DELETE FROM procedure_stages WHERE procedure_id = ?", id);
        farm.update("DELETE FROM cultivation_procedures WHERE id = ?", id);
    }

    public void updateProcedure(long id, QuyTrinh f) {
        var current = unusedProcedure(id);
        requirePlantType(f.plant_type_id());
        boolean renamed = !Objects.equals(current.get("name"), f.name().trim())
                || ((Number) current.get("plant_type_id")).longValue() != f.plant_type_id();
        if (renamed && farm.exists("SELECT COUNT(*) FROM cultivation_procedures WHERE plant_type_id = ? AND name = ?",
                f.plant_type_id(), f.name().trim())) {
            throw ApiException.conflict("name", "Quy trình đã tồn tại.");
        }
        farm.update("UPDATE cultivation_procedures SET plant_type_id = ?, name = ?, standards_note = ? WHERE id = ?",
                f.plant_type_id(), f.name().trim(), text(f.standards_note()), id);
        farm.update("DELETE FROM procedure_stages WHERE procedure_id = ?", id);
        saveStages(id, f.stages());
    }

    private void saveStages(long procedureId, List<GiaiDoan> stages) {
        int seq = 1;
        for (var s : stages) {
            farm.update("INSERT INTO procedure_stages (procedure_id, seq, name, expected_days, watering_guide, fertilizing_guide, pest_guide, environment_guide) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    procedureId, seq++, s.name().trim(), s.expected_days(), text(s.watering_guide()),
                    text(s.fertilizing_guide()), text(s.pest_guide()), text(s.environment_guide()));
        }
    }

    private static String text(String value) {
        return value == null ? "" : value.trim();
    }
}
