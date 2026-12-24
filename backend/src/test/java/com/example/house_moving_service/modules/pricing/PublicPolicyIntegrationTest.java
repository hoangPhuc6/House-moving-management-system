package com.example.house_moving_service.modules.pricing;

import com.example.house_moving_service.modules.pricing.dto.response.PublicPriceTableResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import com.example.house_moving_service.modules.pricing.controller.PublicPolicyController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class PublicPolicyIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private PublicPolicyController controller;

    @Test
    @DisplayName("Khách chưa đăng nhập đọc được quy định, không lộ địa chỉ bãi xe")
    void anonymousReadsPolicies() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(get("/api/v1/public/policies")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rescheduleLockHours").value(12))
                .andExpect(jsonPath("$.data.waitFeePerHour").value(150000))
                .andExpect(jsonPath("$.data.depotAddress").doesNotExist());
    }

    @Test
    @DisplayName("Bảng giá công khai: xe đang bật, xếp theo giá, kèm bậc km")
    void priceTable() {
        PublicPriceTableResponse table = controller.priceTable().getBody().getData();
        assertThat(table.vehicles()).extracting(PublicPriceTableResponse.Vehicle::name)
                .containsSubsequence("Xe tải 1.25 tấn", "Xe tải 2 tấn", "Xe tải 5 tấn");
        assertThat(table.vehicles()).allSatisfy(v -> assertThat(v.tiers()).isNotEmpty());
        assertThat(table.laborPrice()).isPositive();
    }
}
