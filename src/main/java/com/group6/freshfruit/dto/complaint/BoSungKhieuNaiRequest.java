package com.group6.freshfruit.dto.complaint;

import jakarta.validation.constraints.*;
import java.util.List;

public record BoSungKhieuNaiRequest(@NotBlank @Size(max = 2000) String mo_ta,
        @Size(max = 5) List<@NotBlank @Size(max = 500) String> anh) {}
