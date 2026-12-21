package com.group6.freshfruit.dto.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import com.group6.freshfruit.dto.catalog.AddCategoryRequest;
import com.group6.freshfruit.dto.catalog.PriceRequest;

class ValidationMessageTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void inlineValidationMessagesWorkWithoutPropertiesFile() {
        var blankDto = new AddCategoryRequest(" ", null);
        var violations = validator.validate(blankDto);
        assertFalse(violations.isEmpty());
        assertEquals("Không được để trống.", violations.iterator().next().getMessage());

        var minDto = new PriceRequest(1L, BigDecimal.ZERO);
        var minViolations = validator.validate(minDto);
        assertFalse(minViolations.isEmpty());
        assertEquals("Giá trị phải từ 1 trở lên.", minViolations.iterator().next().getMessage());
    }
}
