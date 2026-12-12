package com.group6.freshfruit.repository;

import com.group6.freshfruit.entity.DonViCan;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Đọc đơn vị cân. */
public interface DonViCanRepository extends JpaRepository<DonViCan, Long> {

    List<DonViCan> findByActiveTrueOrderById();

    Optional<DonViCan> findByCode(String code);
}
