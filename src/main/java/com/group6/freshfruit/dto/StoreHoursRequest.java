package com.group6.freshfruit.dto;

/** Giờ mở và đóng cửa dạng `HH:mm` (giờ Việt Nam). Kiểm định dạng và thứ tự ở StoreHours.tuChuoi(). */
public record StoreHoursRequest(String gio_mo, String gio_dong) {}
