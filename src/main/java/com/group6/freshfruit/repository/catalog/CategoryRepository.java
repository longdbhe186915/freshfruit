package com.group6.freshfruit.repository.catalog;

import com.group6.freshfruit.entity.catalog.Category;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Đọc/ghi danh mục. Spring Data tự sinh SQL từ tên hàm. */
public interface CategoryRepository extends JpaRepository<Category, Long> {

    /** Mọi danh mục theo thứ tự hiển thị. */
    List<Category> findAllByOrderBySortOrderAscIdAsc();

    /** Tìm theo tên, dùng để kiểm trùng. */
    Optional<Category> findByName(String name);
}
