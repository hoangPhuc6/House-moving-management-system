package com.example.house_moving_service.modules.scheduling.controller.client;

import com.example.house_moving_service.modules.scheduling.dto.response.VehiclePriceTierResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleTypeCatalogResponse;
import com.example.house_moving_service.modules.scheduling.service.VehicleTypeCatalogService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class VehicleTypeCatalogControllerTest {

    private static final String URL = "/api/v1/vehicle-types";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VehicleTypeCatalogService vehicleTypeCatalogService;

    @Test
    @DisplayName("GET /api/v1/vehicle-types - chưa đăng nhập → 401")
    void unauthenticated() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(1002));
    }

    @Test
    @DisplayName("GET /api/v1/vehicle-types - khách nhận loại xe kèm minFare, maxWorkers, bậc giá; không lộ isActive, số xe")
    void customer_success() throws Exception {
        when(vehicleTypeCatalogService.getActiveCatalog()).thenReturn(List.of(VehicleTypeCatalogResponse.builder()
                .id(2).name("Xe tải 2 tấn").capacityTons(new BigDecimal("2.00"))
                .minFare(new BigDecimal("150000.00")).outOfAreaPricePerKm(new BigDecimal("7000.00")).maxWorkers(4)
                .priceTiers(List.of(
                        VehiclePriceTierResponse.builder().id(4).fromKm(new BigDecimal("0.00"))
                                .toKm(new BigDecimal("10.00")).pricePerKm(new BigDecimal("30000.00")).build(),
                        VehiclePriceTierResponse.builder().id(5).fromKm(new BigDecimal("10.00"))
                                .pricePerKm(new BigDecimal("20000.00")).build()))
                .build()));

        mockMvc.perform(get(URL).with(user("customer@example.com").roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].name").value("Xe tải 2 tấn"))
                .andExpect(jsonPath("$.data[0].minFare").value(150000.00))
                .andExpect(jsonPath("$.data[0].maxWorkers").value(4))
                .andExpect(jsonPath("$.data[0].priceTiers.length()").value(2))
                .andExpect(jsonPath("$.data[0].priceTiers[0].pricePerKm").value(30000.00))
                .andExpect(jsonPath("$.data[0].priceTiers[1].toKm").doesNotExist())
                .andExpect(jsonPath("$.data[0].isActive").doesNotExist())
                .andExpect(jsonPath("$.data[0].vehicleCount").doesNotExist());
    }
}
