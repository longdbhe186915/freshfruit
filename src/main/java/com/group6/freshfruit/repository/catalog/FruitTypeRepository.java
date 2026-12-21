package com.group6.freshfruit.repository.catalog;

import com.group6.freshfruit.entity.catalog.FruitType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Đọc loại cây. */
public interface FruitTypeRepository extends JpaRepository<FruitType, Long> {

    List<FruitType> findByActiveTrueOrderByName();
}
