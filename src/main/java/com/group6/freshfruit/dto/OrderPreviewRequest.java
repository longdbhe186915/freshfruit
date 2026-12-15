package com.group6.freshfruit.dto;

<<<<<<< HEAD:src/main/java/com/group6/freshfruit/dto/TinhTamRequest.java
/** Tính tạm trước khi đặt: giỏ + địa chỉ + voucher + điểm. Không ghi gì vào DB. */
public record TinhTamRequest(Long dia_chi_id, Long voucher_id, Integer diem_su_dung) {}
=======
import java.time.LocalDate;

/** Tính tạm trước khi đặt: giỏ + địa chỉ + ngày giao + voucher + điểm. Không ghi gì vào DB. `ngay_giao` trống thì chưa kiểm ngày. */
public record OrderPreviewRequest(Long dia_chi_id, LocalDate ngay_giao, Long voucher_id, Integer diem_su_dung) {}
>>>>>>> origin/develop:src/main/java/com/group6/freshfruit/dto/OrderPreviewRequest.java
