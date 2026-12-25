package com.group6.freshfruit.repository.catalog;

import com.group6.freshfruit.entity.catalog.Product;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Đọc/ghi sản phẩm. */
public interface ProductRepository extends JpaRepository<Product, Long> {

    /** Mọi sản phẩm, mới nhất trước, nạp sẵn danh mục và mùa. */
    @Query("SELECT DISTINCT p FROM Product p JOIN FETCH p.category LEFT JOIN FETCH p.seasons ORDER BY p.id DESC")
    List<Product> findAllByOrderByIdDesc();

    /** Cửa hàng chỉ lấy sản phẩm đang bán thuộc danh mục đang hiển thị. */
    @Query("SELECT DISTINCT p FROM Product p JOIN FETCH p.category c LEFT JOIN FETCH p.seasons "
            + "WHERE p.statusCode = 'on_sale' AND c.visible = true ORDER BY p.id DESC")
    List<Product> findStorefrontProducts();

    /** Tìm theo tên, dùng để kiểm trùng. */
    List<Product> findByName(String name);

    /** Số sản phẩm trong một danh mục. */
    long countByCategory_Id(Long categoryId);

    /** Hệ thống chỉ có một cửa hàng. */
    @Query(value = "SELECT id FROM shops ORDER BY id LIMIT 1", nativeQuery = true)
    long shopId();

    /** Số giống cây đã liên kết với sản phẩm. */
    @Query(value="SELECT COUNT(*) FROM plant_varieties WHERE product_id=?1",nativeQuery=true)
    long varietyCount(long productId);

    /** Tạo giống cây từ sản phẩm thuộc danh mục Nhà vườn. */
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically=true)
    @Query(value="""
            INSERT INTO plant_varieties(plant_type_id,product_id,name,traits,suitable_conditions,is_active)
            SELECT plant_type_id,id,name,LEFT(COALESCE(description,''),1000),'',0 FROM products WHERE id=?1
            """,nativeQuery=true)
    int createGardenVariety(long productId);

    /** Cập nhật tên và đặc điểm giống cây theo sản phẩm. */
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically=true)
    @Query(value="""
            UPDATE plant_varieties v JOIN products p ON p.id=v.product_id
            SET v.name=p.name,v.traits=LEFT(COALESCE(p.description,''),1000) WHERE p.id=?1
            """,nativeQuery=true)
    int syncGardenVariety(long productId);
}
