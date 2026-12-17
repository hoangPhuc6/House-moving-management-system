package com.example.house_moving_service.modules.pricing.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Chạy trên DB thật với bảng giá trong V2__seed.sql, gọi không kèm token.
 * Nhân công 160.000 / người đã gồm 2 giờ, giờ thêm 80.000 / người·giờ; xe 2 tấn 0–10 km 30.000, 10–30 km 20.000.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SampleEstimateIntegrationTest {

    private static final String URL = "/api/v1/public/pricing/sample-estimates";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    @Test
    @DisplayName("Không token, km = 14: tạm tính 1.350.000 (xe 380.000 + nhân công 480.000 + giờ thêm 240.000 + carton 250.000); không lưu gì")
    void byDistance() throws Exception {
        int bookings = count("bookings");
        int quotations = count("quotations");

        mockMvc.perform(get(URL).param("km", "14"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.km").value(14))
                .andExpect(jsonPath("$.data.byDistance.code").value("BY_DISTANCE"))
                .andExpect(jsonPath("$.data.byDistance.finalAmount").value(1350000))
                .andExpect(jsonPath("$.data.byDistance.lines.length()").value(4))
                .andExpect(jsonPath("$.data.byDistance.lines[*].category", not(hasItem("OUT_OF_AREA"))))
                .andExpect(jsonPath("$.data.byDistance.assumptions[0]")
                        .value("14 km, trong bán kính phục vụ (chưa tính phí ngoài vùng)"));

        assertEquals(bookings, count("bookings"));
        assertEquals(quotations, count("quotations"));
    }

    @Test
    @DisplayName("3 gói mẫu ở 10 km; gói Gia đình = xe 300.000 + nhân công 640.000 + giờ thêm 640.000 + carton 500.000 + tháo lắp 300.000 = 2.380.000")
    void packages() throws Exception {
        mockMvc.perform(get(URL).param("km", "14"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.packageKm").value(10))
                .andExpect(jsonPath("$.data.packages.length()").value(3))
                .andExpect(jsonPath("$.data.packages[0].code").value("SMALL_APARTMENT"))
                .andExpect(jsonPath("$.data.packages[1].code").value("FAMILY"))
                .andExpect(jsonPath("$.data.packages[1].finalAmount").value(2380000))
                .andExpect(jsonPath("$.data.packages[2].code").value("OFFICE"))
                .andExpect(jsonPath("$.data.packages[2].lines.length()").value(3));
    }

    @ParameterizedTest(name = "km = {0} → 400, mã 3001")
    @ValueSource(strings = {"0", "-5", "300.5"})
    @DisplayName("Quãng đường ≤ 0 hoặc > 300 km → 400, mã 3001")
    void invalidKm(String km) throws Exception {
        mockMvc.perform(get(URL).param("km", km))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(3001));
    }

    @Test
    @DisplayName("Vùng công khai chỉ mở GET: POST không token → 401")
    void onlyGetIsPublic() throws Exception {
        mockMvc.perform(post(URL).param("km", "14"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional
    @DisplayName("Admin tắt xe 5 tấn → gói Văn phòng không hiện, 2 gói còn lại vẫn tính được")
    void missingVehicleSkipsPackage() throws Exception {
        jdbc.update("UPDATE vehicle_types SET is_active = false WHERE capacity_tons = 5.00");

        mockMvc.perform(get(URL).param("km", "14"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.packages.length()").value(2))
                .andExpect(jsonPath("$.data.packages[*].code", not(hasItem("OFFICE"))));
    }
}
