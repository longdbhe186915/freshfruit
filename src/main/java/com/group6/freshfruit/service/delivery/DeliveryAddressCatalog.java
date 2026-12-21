package com.group6.freshfruit.service.delivery;

import com.group6.freshfruit.config.ApiException;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;

/** Danh mục hai cấp, trích từ Province Open API v2 (danh mục theo QĐ 19/2025/QĐ-TTg). */
public final class DeliveryAddressCatalog {
    public record Province(String code, String name) {}
    public record Ward(String province, String code, String name) {}
    public record DeliveryWard(String code, String name, long zoneId) {}

    public static final String HANOI = "1";
    public static final List<Province> PROVINCES;
    private static final List<Ward> WARDS;

    static {
        var provinces = new ArrayList<Province>();
        var wards = new ArrayList<Ward>();
        try (var input = new BufferedReader(new InputStreamReader(
                new ClassPathResource("vietnam-addresses.tsv").getInputStream(), StandardCharsets.UTF_8))) {
            for (String line; (line = input.readLine()) != null;) {
                var values = line.replace("\ufeff", "").split("\t");
                if (values.length == 2) provinces.add(new Province(values[0], values[1]));
                else wards.add(new Ward(values[0], values[1], values[2]));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Không đọc được danh mục địa chỉ.", e);
        }
        PROVINCES = List.copyOf(provinces);
        WARDS = List.copyOf(wards);
    }

    public static List<DeliveryWard> deliverable(List<Map<String, Object>> zones) {
        return WARDS.stream().filter(w -> HANOI.equals(w.province()))
                .flatMap(w -> zones.stream()
                        .filter(z -> w.name().equalsIgnoreCase(String.valueOf(z.get("ten")).strip()))
                        .findFirst().or(() -> zones.stream()
                                .filter(z -> List.of("ha noi", "ha noi (demo)").contains(normalize(String.valueOf(z.get("ten")))))
                                .findFirst())
                        .stream().map(z -> new DeliveryWard(w.code(), w.name(), ((Number) z.get("id")).longValue())))
                .toList();
    }

    public static DeliveryWard requireWard(String province, String ward, List<Map<String, Object>> zones) {
        return (HANOI.equals(province) ? deliverable(zones) : List.<DeliveryWard>of()).stream()
                .filter(w -> w.code().equals(ward)).findFirst()
                .orElseThrow(() -> ApiException.invalid("xa_ma", "Địa chỉ nằm ngoài vùng đang giao."));
    }

    private static String normalize(String value) {
        return java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(java.util.Locale.ROOT).replace('đ', 'd')
                .replaceFirst("^(thanh pho|phuong|xa|dac khu) ", "").strip();
    }
}
