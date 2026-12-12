package com.group6.freshfruit.repository;

import com.group6.freshfruit.entity.LoaiCay;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Đọc loại cây. */
public interface LoaiCayRepository extends JpaRepository<LoaiCay, Long> {

    List<LoaiCay> findByActiveTrueOrderByName();
}
