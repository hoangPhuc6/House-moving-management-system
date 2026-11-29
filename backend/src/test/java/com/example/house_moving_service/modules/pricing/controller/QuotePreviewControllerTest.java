package com.example.house_moving_service.modules.pricing.controller;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.service.QuotePreviewService;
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
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class QuotePreviewControllerTest {

    private static final String URL = "/api/v1/pricing/preview";
    private static final String BODY = """
            {"distanceKm": 14, "depotToPickupKm": 6, "depotToDropoffKm": 24,
             "vehicles": [{"vehicleTypeId": 2, "quantity": 1}],
             "workers": 3, "estimatedHours": 5, "floorsFrom": 2,
             "materials": [{"serviceId": 7, "quantity": 10}]}""";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private QuotePreviewService quotePreviewService;

    private static PricingResult result() {
        return PricingResult.builder()
                .lines(List.of(PricingResult.Line.builder().itemName("Xe tải 2 tấn").unit("xe").quantity(BigDecimal.ONE)
                        .unitPrice(new BigDecimal("380000")).lineAmount(new BigDecimal("380000")).build()))
                .amount(new BigDecimal("2188000")).discountAmount(BigDecimal.ZERO)
                .finalAmount(new BigDecimal("2188000")).depositRequired(new BigDecimal("437600"))
                .build();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"STAFF", "COORDINATOR", "ADMIN"})
    @DisplayName("Nhân viên, điều phối viên và Admin xem trước được → 200, nhận đúng số liệu đã gửi")
    void allowedRoles(String role) throws Exception {
        when(quotePreviewService.preview(any(PricingInput.class))).thenReturn(result());

        mockMvc.perform(post(URL).with(user("u@example.com").roles(role))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.finalAmount").value(2188000))
                .andExpect(jsonPath("$.data.depositRequired").value(437600))
                .andExpect(jsonPath("$.data.lines[0].itemName").value("Xe tải 2 tấn"));

        verify(quotePreviewService).preview(argThat(input -> input.workers() == 3
                && input.floorsFrom() == 2
                && input.distanceKm().compareTo(new BigDecimal("14")) == 0
                && input.vehicles().get(0).vehicleTypeId() == 2
                && input.materials().get(0).quantity().compareTo(BigDecimal.TEN) == 0
                && input.extras().isEmpty()));
    }

    @Test
    @DisplayName("Khách hàng không xem trước được → 403")
    void customerForbidden() throws Exception {
        mockMvc.perform(post(URL).with(user("u@example.com").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1006));

        verify(quotePreviewService, never()).preview(any());
    }

    @Test
    @DisplayName("Chưa đăng nhập → 401")
    void unauthenticated() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Dữ liệu sai theo quy tắc tính giá (vd vượt sức chở) → 400 kèm mã lỗi của engine")
    void invalidInput() throws Exception {
        when(quotePreviewService.preview(any(PricingInput.class)))
                .thenThrow(new AppException(ErrorCode.ERR_PRICE_WORKERS_EXCEED_CAPACITY, 5, 4));

        mockMvc.perform(post(URL).with(user("u@example.com").roles("STAFF"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(3016));
    }

    @Test
    @DisplayName("JSON hỏng hoặc sai kiểu dữ liệu → 400, không gọi tính giá")
    void malformedJson() throws Exception {
        mockMvc.perform(post(URL).with(user("u@example.com").roles("STAFF"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"workers\": \"ba người\"}"))
                .andExpect(status().isBadRequest());

        verify(quotePreviewService, never()).preview(any());
    }
}
