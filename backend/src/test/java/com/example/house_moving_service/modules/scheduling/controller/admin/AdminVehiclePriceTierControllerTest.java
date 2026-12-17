package com.example.house_moving_service.modules.scheduling.controller.admin;

import com.example.house_moving_service.modules.scheduling.dto.request.ReplaceVehiclePriceTiersRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.VehiclePriceTierResponse;
import com.example.house_moving_service.modules.scheduling.service.VehiclePriceTierService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
class AdminVehiclePriceTierControllerTest {

    private static final String URL = "/api/v1/admin/vehicle-types/2/price-tiers";
    private static final String VALID_BODY = """
            {"tiers": [
              {"fromKm": 0,  "toKm": 10,   "pricePerKm": 30000},
              {"fromKm": 10, "toKm": null, "pricePerKm": 20000}
            ]}""";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VehiclePriceTierService vehiclePriceTierService;

    private static List<VehiclePriceTierResponse> sample() {
        return List.of(
                VehiclePriceTierResponse.builder().id(4).fromKm(new BigDecimal("0.00"))
                        .toKm(new BigDecimal("10.00")).pricePerKm(new BigDecimal("30000.00")).build(),
                VehiclePriceTierResponse.builder().id(5).fromKm(new BigDecimal("10.00"))
                        .pricePerKm(new BigDecimal("20000.00")).build());
    }

    @Test
    @DisplayName("GET price-tiers - ADMIN đọc cả bộ bậc → 200")
    void getAll_success() throws Exception {
        when(vehiclePriceTierService.getAll(2)).thenReturn(sample());

        mockMvc.perform(get(URL).with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].fromKm").value(0.00))
                .andExpect(jsonPath("$.data[1].toKm").doesNotExist());
    }

    @Test
    @DisplayName("PUT price-tiers - ADMIN ghi đè cả bộ → 200")
    void replaceAll_success() throws Exception {
        when(vehiclePriceTierService.replaceAll(eq(2), any(ReplaceVehiclePriceTiersRequest.class))).thenReturn(sample());

        mockMvc.perform(put(URL).with(user("admin@example.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.message").value("Cập nhật bậc giá thành công"))
                .andExpect(jsonPath("$.data.length()").value(2));
    }

    @Test
    @DisplayName("PUT price-tiers - đơn giá bằng 0 → 400, lỗi ở đúng bậc")
    void replaceAll_zeroPrice_returnsBadRequest() throws Exception {
        mockMvc.perform(put(URL).with(user("admin@example.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tiers\": [{\"fromKm\": 0, \"pricePerKm\": 0}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1001))
                .andExpect(jsonPath("$.errors['tiers[0].pricePerKm']").exists());

        verify(vehiclePriceTierService, never()).replaceAll(any(), any());
    }

    @Test
    @DisplayName("PUT price-tiers - không phải ADMIN (CUSTOMER) → 403")
    void replaceAll_forbiddenForCustomer() throws Exception {
        mockMvc.perform(put(URL).with(user("customer@example.com").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1006));

        verify(vehiclePriceTierService, never()).replaceAll(any(), any());
    }
}
