package com.group6.freshfruit.dto;
import jakarta.validation.constraints.*;
public record XacNhanHoanTienRequest(@NotBlank @Size(max=100) String ma_giao_dich,@NotBlank @Size(max=500) String bang_chung) {}
