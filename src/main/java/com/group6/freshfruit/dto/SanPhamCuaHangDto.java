package com.group6.freshfruit.dto;

import java.math.BigDecimal;
import java.util.List;

/** Sản phẩm trên cửa hàng công khai: giá và quy cách của biến thể rẻ nhất đang bán (sku_id là biến thể đó, dùng để thêm vào giỏ). */
public record SanPhamCuaHangDto(Long id, String ten, String mo_ta, Long danh_muc_id, String ten_danh_muc,
                                String anh, BigDecimal gia, String quy_cach, Long sku_id, List<String> mua) {}

