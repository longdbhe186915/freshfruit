package com.group6.freshfruit.controller.order;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.group6.freshfruit.config.SecurityConfig;
import com.group6.freshfruit.service.order.OrderService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Hai lần gửi cùng khóa chống trùng chạy song song: lần sau đụng UNIQUE thì trả đơn đầu của chính khách. */
@WebMvcTest(OrderController.class)
@Import(SecurityConfig.class)
class OrderPlaceRetryTest {

    private static final String DON = "{\"dia_chi_id\":1,\"phuong_thuc\":\"cod\",\"khoa_chong_trung\":\"k1\"}";

    @Autowired MockMvc mvc;
    @MockitoBean OrderService orders;

    @Test
    @WithMockUser(username = "khach@x.vn", roles = "CUSTOMER")
    void trungKhoaCuaChinhKhachThiTraDonDau() throws Exception {
        when(orders.place(any(), eq("khach@x.vn"))).thenThrow(new DuplicateKeyException("uq_orders_idem"));
        when(orders.donTheoKhoa("k1", "khach@x.vn")).thenReturn(Optional.of(42L));
        mvc.perform(post("/api/don-hang").with(csrf()).contentType("application/json").content(DON))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(42));
    }

    @Test
    @WithMockUser(username = "khach@x.vn", roles = "CUSTOMER")
    void khoaCuaKhachKhacThiVan409() throws Exception {
        when(orders.place(any(), eq("khach@x.vn"))).thenThrow(new DuplicateKeyException("uq_orders_idem"));
        when(orders.donTheoKhoa("k1", "khach@x.vn")).thenReturn(Optional.empty());
        mvc.perform(post("/api/don-hang").with(csrf()).contentType("application/json").content(DON))
                .andExpect(status().isConflict());
    }
}
