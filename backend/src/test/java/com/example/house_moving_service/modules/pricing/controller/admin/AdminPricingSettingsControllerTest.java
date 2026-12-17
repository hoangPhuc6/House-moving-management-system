package com.example.house_moving_service.modules.pricing.controller.admin;

import com.example.house_moving_service.modules.pricing.dto.request.UpdatePricingSettingsRequest;
import com.example.house_moving_service.modules.pricing.dto.response.PricingSettingsResponse;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdminPricingSettingsControllerTest {

    private static final String URL = "/api/v1/admin/pricing-settings";

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private PricingSettingsService pricingSettingsService;

    private static UpdatePricingSettingsRequest.UpdatePricingSettingsRequestBuilder valid() {
        return UpdatePricingSettingsRequest.builder()
                .depotAddress("120 Cộng Hòa, Phường Tân Bình, TP. Hồ Chí Minh")
                .depotLat(new BigDecimal("10.8016000"))
                .depotLng(new BigDecimal("106.6527000"))
                .serviceRadiusKm(new BigDecimal("20"))
                .depositPercent(new BigDecimal("20"))
                .laborIncludedHours(new BigDecimal("4"))
                .overtimeBlockMinutes(30)
                .waitFreeMinutes(30)
                .rescheduleLockHours(12)
                .customerFaultForfeitPercent(new BigDecimal("50"))
                .quoteValidHours(24)
                .claimWindowHours(48)
                .freeSurveyRadiusKm(new BigDecimal("10"));
    }

    private static PricingSettingsResponse response() {
        return PricingSettingsResponse.builder()
                .depotAddress("120 Cộng Hòa").depositPercent(new BigDecimal("20.00"))
                .quoteValidHours(24).updatedBy(1).build();
    }

    @Test
    @DisplayName("GET pricing-settings - ADMIN → 200")
    void get_admin() throws Exception {
        when(pricingSettingsService.get()).thenReturn(response());

        mockMvc.perform(get(URL).with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.depositPercent").value(20.00))
                .andExpect(jsonPath("$.data.quoteValidHours").value(24));
    }

    @Test
    @DisplayName("PUT pricing-settings - ADMIN gửi đúng → 200")
    void put_admin() throws Exception {
        when(pricingSettingsService.update(any(UpdatePricingSettingsRequest.class), any())).thenReturn(response());

        mockMvc.perform(put(URL).with(user("admin@example.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valid().build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.message").value("Cập nhật cấu hình giá thành công"));
    }

    @ParameterizedTest(name = "role {0}")
    @ValueSource(strings = {"COORDINATOR", "STAFF", "CUSTOMER"})
    @DisplayName("Không phải ADMIN → 403 cho cả GET và PUT")
    void nonAdmin_forbidden(String role) throws Exception {
        mockMvc.perform(get(URL).with(user("u@example.com").roles(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1006));

        mockMvc.perform(put(URL).with(user("u@example.com").roles(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valid().build())))
                .andExpect(status().isForbidden());

        verify(pricingSettingsService, never()).update(any(), any());
    }

    @Test
    @DisplayName("PUT pricing-settings - phần trăm cọc 101, số phút 0, vĩ độ 91 → 400 kèm lỗi từng trường")
    void put_invalidValues() throws Exception {
        UpdatePricingSettingsRequest bad = valid()
                .depositPercent(new BigDecimal("101"))
                .waitFreeMinutes(0)
                .depotLat(new BigDecimal("91"))
                .build();

        mockMvc.perform(put(URL).with(user("admin@example.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bad)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1001))
                .andExpect(jsonPath("$.errors.depositPercent").exists())
                .andExpect(jsonPath("$.errors.waitFreeMinutes").exists())
                .andExpect(jsonPath("$.errors.depotLat").exists());

        verify(pricingSettingsService, never()).update(any(), any());
    }
}
