package com.example.house_moving_service.modules.pricing.controller;

import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.jayway.jsonpath.JsonPath;
import com.example.house_moving_service.modules.pricing.helper.RouteDistanceHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Chạy trên DB thật với bảng giá trong V2__seed.sql. Chỉ giả lập bản đồ (km cố định 14 / 6 / 24 km)
 * để không gọi Goong. Đơn 1 xe 5 tấn + 1 xe 1,25 tấn: tối đa 6 + 2 = 8 người.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TruckOnlyEstimateIntegrationTest {

    private static final String URL = "/api/v1/pricing/truck-only/estimate";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private RouteDistanceHelper routeDistanceHelper;

    @BeforeEach
    void mapReturnsFixedKm() {
        when(routeDistanceHelper.resolveRouteDistances(any(), any())).thenReturn(RouteDistances.builder()
                .distanceKm(new BigDecimal("14")).depotToPickupKm(new BigDecimal("6"))
                .depotToDropoffKm(new BigDecimal("24")).serviceRadiusKm(new BigDecimal("20")).outOfServiceArea(true)
                .build());
    }

    private Integer vehicleTypeId(String tons) {
        return jdbc.queryForObject("SELECT id FROM vehicle_types WHERE capacity_tons = ?", Integer.class, new BigDecimal(tons));
    }

    private String body(int workers, String rentalHours) {
        return """
                {"pickup": {"lat": 10.7769, "lng": 106.7009}, "dropoff": {"lat": 10.8231, "lng": 106.6297},
                 "vehicles": [{"vehicleTypeId": %d, "quantity": 1}, {"vehicleTypeId": %d, "quantity": 1}],
                 "workers": %d, "rentalHours": %s, "floorsFrom": 3}
                """.formatted(vehicleTypeId("5.00"), vehicleTypeId("1.25"), workers, rentalHours);
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    @Test
    @DisplayName("Thuê 2 giờ, 6 người: 2 dòng xe, 2 dòng ngoài vùng, nhân công 6 × 160.000; không có giờ thêm, không phụ phí; không lưu gì")
    void twoHours() throws Exception {
        int bookings = count("bookings");
        int quotations = count("quotations");

        mockMvc.perform(post(URL).with(user("lan@example.com").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(body(6, "2")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.lines.length()").value(5))
                .andExpect(jsonPath("$.data.lines[0].category").value("VEHICLE"))
                .andExpect(jsonPath("$.data.lines[1].category").value("VEHICLE"))
                .andExpect(jsonPath("$.data.lines[2].category").value("OUT_OF_AREA"))
                .andExpect(jsonPath("$.data.lines[3].category").value("OUT_OF_AREA"))
                .andExpect(jsonPath("$.data.lines[4].category").value("LABOR"))
                .andExpect(jsonPath("$.data.lines[4].quantity").value(6))
                .andExpect(jsonPath("$.data.lines[4].lineAmount").value(960000))
                .andExpect(jsonPath("$.data.lines[*].category", not(hasItem("SURCHARGE"))))
                .andExpect(jsonPath("$.data.basis.estimatedHours").value(2))
                .andExpect(jsonPath("$.data.basis.floorsFrom").value(3));

        assertEquals(bookings, count("bookings"));
        assertEquals(quotations, count("quotations"));
    }

    @Test
    @DisplayName("Thuê 4 giờ, 6 người: thêm dòng giờ thêm 2 giờ × 6 người = 12 người·giờ × 80.000 = 960.000")
    void fourHours() throws Exception {
        mockMvc.perform(post(URL).with(user("lan@example.com").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(body(6, "4")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lines.length()").value(6))
                .andExpect(jsonPath("$.data.lines[4].lineAmount").value(960000))
                .andExpect(jsonPath("$.data.lines[5].category").value("LABOR"))
                .andExpect(jsonPath("$.data.lines[5].quantity").value(12))
                .andExpect(jsonPath("$.data.lines[5].lineAmount").value(960000))
                .andExpect(jsonPath("$.data.lines[5].note").value("6 người × 2 giờ (dự kiến 4h)"))
                .andExpect(jsonPath("$.data.basis.estimatedHours").value(4));
    }

    @Test
    @DisplayName("Mua kèm 20 thùng (vật tư đóng gói đầu tiên trong seed): có dòng MATERIAL = 20 × đơn giá")
    void withMaterials() throws Exception {
        Map<String, Object> carton = jdbc.queryForMap("""
                SELECT s.id, s.base_price FROM services s JOIN service_types t ON t.id = s.service_type_id
                WHERE t.code = 'PACKING' AND s.is_active ORDER BY s.id LIMIT 1""");
        String body = body(6, "2").replace("\"floorsFrom\": 3}",
                "\"floorsFrom\": 3, \"materials\": [{\"serviceId\": " + carton.get("id") + ", \"quantity\": 20}]}");
        BigDecimal expected = new BigDecimal(carton.get("base_price").toString()).multiply(new BigDecimal("20"));

        String json = mockMvc.perform(post(URL).with(user("lan@example.com").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        List<Object> amounts = JsonPath.read(json, "$.data.lines[?(@.category == 'MATERIAL')].lineAmount");
        List<Object> quantities = JsonPath.read(json, "$.data.lines[?(@.category == 'MATERIAL')].quantity");
        assertEquals(1, amounts.size());
        assertEquals(0, new BigDecimal(quantities.get(0).toString()).compareTo(new BigDecimal("20")));
        assertEquals(0, new BigDecimal(amounts.get(0).toString()).compareTo(expected));
    }

    @Test
    @DisplayName("9 người cho xe 5 tấn + 1,25 tấn (tối đa 8) → 400, mã 3016")
    void exceedsCapacity() throws Exception {
        mockMvc.perform(post(URL).with(user("lan@example.com").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(body(9, "2")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(3016));
    }

    @Test
    @DisplayName("Số giờ thuê sai (1,5 giờ, thiếu) → 400, mã 3018; không gọi bản đồ")
    void invalidRentalHours() throws Exception {
        mockMvc.perform(post(URL).with(user("lan@example.com").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(body(6, "1.5")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(3018));
        mockMvc.perform(post(URL).with(user("lan@example.com").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(body(6, "null")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(3018));

        verify(routeDistanceHelper, never()).resolveRouteDistances(any(), any());
    }

    @Test
    @DisplayName("Chưa đăng nhập → 401")
    void unauthenticated() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body(6, "2")))
                .andExpect(status().isUnauthorized());
    }
}
