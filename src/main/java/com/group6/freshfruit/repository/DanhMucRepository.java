package com.group6.freshfruit.repository;

import com.group6.freshfruit.entity.DanhMuc;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Đọc/ghi danh mục. Spring Data tự sinh SQL từ tên hàm. */
public interface DanhMucRepository extends JpaRepository<DanhMuc, Long> {

    List<DanhMuc> findAllByOrderBySortOrderAscIdAsc();

    Optional<DanhMuc> findByName(String name);
}
