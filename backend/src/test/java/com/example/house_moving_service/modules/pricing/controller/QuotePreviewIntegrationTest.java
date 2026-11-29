package com.example.house_moving_service.modules.pricing.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Chạy trên DB thật với V2__seed.sql, không giả lập gì: gọi API xem trước với đơn mẫu, phải ra đúng đặc tả. */
@SpringBootTest
@AutoConfigureMockMvc
class QuotePreviewIntegrationTest {

    private static final String URL = "/api/v1/pricing/preview";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    private Integer serviceId(String name) {
        return jdbc.queryForObject("SELECT id FROM services WHERE name = ?", Integer.class, name);
    }

    private Integer twoTonId() {
        return jdbc.queryForObject("SELECT id FROM vehicle_types WHERE capacity_tons = 2.00", Integer.class);
    }

    /** Đơn mẫu BK-2026-0001 dạng JSON, dùng id thật trong DB; workers truyền vào để thử trường hợp sai. */
    private String sampleOrder(int workers) {
        return """
                {"distanceKm": 14, "depotToPickupKm": 6, "depotToDropoffKm": 24,
                 "vehicles": [{"vehicleTypeId": %d, "quantity": 1}],
                 "workers": %d, "estimatedHours": 5, "floorsFrom": 2, "floorsTo": 0,
                 "materials": [{"serviceId": %d, "quantity": 10}, {"serviceId": %d, "quantity": 2}],
                 "extras": [{"serviceId": %d, "quantity": 2, "note": "Tủ 3 cánh + giường 1m8"}]}
                """.formatted(twoTonId(), workers, serviceId("Thùng carton 60x40x40 (vừa)"),
                serviceId("Băng keo đóng gói"), serviceId("Tháo lắp tủ / giường"));
    }

    @Test
    @DisplayName("Đơn mẫu v1 qua API: 7 dòng, tổng 2.188.000, cọc 437.600, căn cứ 14 / 6 / 24 km; không lưu báo giá nào")
    void sampleOrder() throws Exception {
        Integer quotationsBefore = jdbc.queryForObject("SELECT COUNT(*) FROM quotations", Integer.class);

        mockMvc.perform(post(URL).with(user("hung@example.com").roles("STAFF"))
                        .contentType(MediaType.APPLICATION_JSON).content(sampleOrder(3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.lines.length()").value(7))
                .andExpect(jsonPath("$.data.lines[0].category").value("VEHICLE"))
                .andExpect(jsonPath("$.data.lines[0].isOffCatalog").value(false))
                .andExpect(jsonPath("$.data.basis.floorsFrom").value(2))
                .andExpect(jsonPath("$.data.lines[0].note").value("14 km: 10 × 30.000 + 4 × 20.000"))
                .andExpect(jsonPath("$.data.lines[1].lineAmount").value(28000))
                .andExpect(jsonPath("$.data.amount").value(2188000))
                .andExpect(jsonPath("$.data.finalAmount").value(2188000))
                .andExpect(jsonPath("$.data.depositRequired").value(437600))
                .andExpect(jsonPath("$.data.basis.distanceKm").value(14))
                .andExpect(jsonPath("$.data.basis.depotToDropoffKm").value(24))
                .andExpect(jsonPath("$.data.basis.serviceRadiusKm").value(20));

        assertEquals(quotationsBefore, jdbc.queryForObject("SELECT COUNT(*) FROM quotations", Integer.class));
    }

    @Test
    @DisplayName("Đơn mẫu với 5 người cho 1 xe 2 tấn (tối đa 4) → 400, mã 3016")
    void exceedsCapacity() throws Exception {
        mockMvc.perform(post(URL).with(user("hung@example.com").roles("STAFF"))
                        .contentType(MediaType.APPLICATION_JSON).content(sampleOrder(5)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(3016));
    }

    @Test
    @DisplayName("Loại xe không có trong bảng giá → 400, mã 3007")
    void unknownVehicleType() throws Exception {
        mockMvc.perform(post(URL).with(user("chau@example.com").roles("COORDINATOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"distanceKm": 14, "depotToPickupKm": 6, "depotToDropoffKm": 24,
                                 "vehicles": [{"vehicleTypeId": 9999, "quantity": 1}], "workers": 2}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(3007));
    }
}
