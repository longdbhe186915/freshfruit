package com.group6.freshfruit.repository.catalog;

import com.group6.freshfruit.entity.catalog.WeightUnit;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Đọc đơn vị cân. */
public interface WeightUnitRepository extends JpaRepository<WeightUnit, Long> {

    List<WeightUnit> findByActiveTrueOrderById();

    Optional<WeightUnit> findByCode(String code);
}
