package com.group6.freshfruit.controller.complaint;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import com.group6.freshfruit.config.*;
import com.group6.freshfruit.service.complaint.KhieuNaiService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(KhieuNaiController.class)
@Import(SecurityConfig.class)
class KhieuNaiControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean KhieuNaiService service;
    static final String BODY = "{\"don_id\":10,\"ly_do\":\"other\",\"mo_ta\":\"Thiếu một hộp\",\"dong\":[{\"dong_don_id\":20,\"so_luong\":1}],\"anh\":[]}";

    @Test void customerEndpointsRequireCustomerRoleAndCsrf() throws Exception {
        mvc.perform(get("/api/khieu-nai").with(user("customer@test").roles("CUSTOMER"))).andExpect(status().isOk());
        verify(service).mine("customer@test");
        mvc.perform(post("/api/khieu-nai").with(user("customer@test").roles("CUSTOMER")).contentType("application/json").content(BODY)).andExpect(status().isForbidden());
        mvc.perform(post("/api/khieu-nai").with(user("customer@test").roles("CUSTOMER")).with(csrf()).contentType("application/json").content(BODY)).andExpect(status().isOk());
        verify(service).create(any(),eq("customer@test"));
        for (String role : List.of("SHOP_OWNER","STAFF","WAREHOUSE_STAFF","DELIVERY_STAFF","ADMIN","FARM_OWNER")) {
            mvc.perform(get("/api/khieu-nai").with(user("other").roles(role))).andExpect(status().isForbidden());
            mvc.perform(post("/api/khieu-nai").with(user("other").roles(role)).with(csrf()).contentType("application/json").content(BODY)).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/khieu-nai")).andExpect(status().is3xxRedirection());
    }
    @Test void malformedBodiesAndFractionalQuantitiesNeverReachService() throws Exception {
        for (String invalid : List.of("{}", BODY.replace("Thiếu một hộp"," "), BODY.replace("\"so_luong\":1","\"so_luong\":0"),
                BODY.replace("\"so_luong\":1","\"so_luong\":1.5"), BODY.replace("[{\"dong_don_id\":20,\"so_luong\":1}]","[null]"))) {
            mvc.perform(post("/api/khieu-nai").with(user("customer").roles("CUSTOMER")).with(csrf()).contentType("application/json").content(invalid)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }
    @Test void ownershipAndStateErrorsAreMappedTo404And409() throws Exception {
        when(service.customerDetail(99,"customer")).thenThrow(ApiException.notFound("Không có khiếu nại này."));
        doThrow(ApiException.conflict(null,"Đã bồi thường.")).when(service).withdraw(7,"customer");
        mvc.perform(get("/api/khieu-nai/99").with(user("customer").roles("CUSTOMER"))).andExpect(status().isNotFound());
        mvc.perform(post("/api/khieu-nai/7/rut").with(user("customer").roles("CUSTOMER")).with(csrf())).andExpect(status().isConflict());
    }
    @Test void managementIsOwnerOnlyAndRequiresReasonsAndCsrf() throws Exception {
        mvc.perform(get("/api/quan-tri/khieu-nai").with(user("owner").roles("SHOP_OWNER"))).andExpect(status().isOk());
        for (String role : List.of("CUSTOMER","STAFF","WAREHOUSE_STAFF","ADMIN","DELIVERY_STAFF")) {
            mvc.perform(get("/api/quan-tri/khieu-nai").with(user("other").roles(role))).andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/quan-tri/khieu-nai/1/tiep-nhan").with(user("owner").roles("SHOP_OWNER"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/quan-tri/khieu-nai/1/tiep-nhan").with(user("owner").roles("SHOP_OWNER")).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/quan-tri/khieu-nai/1/tu-choi").with(user("owner").roles("SHOP_OWNER")).with(csrf()).contentType("application/json").content("{\"mo_ta\":\" \"}")).andExpect(status().isBadRequest());
        verify(service).process(1,"tiep-nhan",null,"owner");
    }
}
