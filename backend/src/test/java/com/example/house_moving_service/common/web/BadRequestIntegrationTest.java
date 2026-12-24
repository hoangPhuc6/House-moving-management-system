package com.example.house_moving_service.common.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Request sai từ phía người gọi phải trả 4xx, không phải 500. */
@SpringBootTest
@AutoConfigureMockMvc
class BadRequestIntegrationTest {

    private static final String BOOKINGS = "/api/v1/management/bookings";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Sai đường dẫn 404, sai method 405, sai Content-Type 415")
    void wrongRoute() throws Exception {
        mockMvc.perform(get("/api/v1/management/khong-co").with(user("admin@example.com").roles("ADMIN"))).andExpect(status().isNotFound());
        mockMvc.perform(delete(BOOKINGS).with(user("admin@example.com").roles("ADMIN"))).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(post("/api/v1/admin/vouchers").with(user("admin@example.com").roles("ADMIN")).contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    @DisplayName("Sắp xếp theo trường lạ, trang quá lớn → 400")
    void wrongPaging() throws Exception {
        mockMvc.perform(get(BOOKINGS).with(user("admin@example.com").roles("ADMIN")).param("sort", "khongCo,asc")).andExpect(status().isBadRequest());
        mockMvc.perform(get(BOOKINGS).with(user("admin@example.com").roles("ADMIN")).param("page", "2147483647").param("size", "100"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Phần tử null trong danh sách → 400")
    void nullListElement() throws Exception {
        mockMvc.perform(post("/api/v1/pricing/preview").with(user("admin@example.com").roles("ADMIN")).contentType(MediaType.APPLICATION_JSON).content("""
                        {"vehicles":[null],"workers":1,"estimatedHours":2,"distanceKm":3,"depotToPickupKm":1,
                         "depotToDropoffKm":1}"""))
                .andExpect(status().isBadRequest());
    }
}
