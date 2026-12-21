package com.group6.freshfruit.dto.account;

/** Hồ sơ người đang đăng nhập. Email không đổi từ màn này. */
public record HoSoDto(long id, String ho_ten, String email, String sdt, String anh) {}
