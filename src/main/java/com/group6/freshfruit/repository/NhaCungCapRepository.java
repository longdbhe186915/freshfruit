package com.group6.freshfruit.repository;

import com.group6.freshfruit.entity.NhaCungCap;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Đọc/ghi nhà cung cấp. */
public interface NhaCungCapRepository extends JpaRepository<NhaCungCap, Long> {

    List<NhaCungCap> findAllByOrderByName();

    Optional<NhaCungCap> findByPhone(String phone);
}
