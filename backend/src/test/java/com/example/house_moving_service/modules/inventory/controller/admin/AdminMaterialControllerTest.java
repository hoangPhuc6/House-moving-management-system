package com.example.house_moving_service.modules.inventory.controller.admin;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.inventory.dto.request.CreateMaterialRequest;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialResponse;
import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import com.example.house_moving_service.modules.inventory.service.MaterialService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdminMaterialControllerTest {

    private static final String URL = "/api/v1/admin/materials";

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private MaterialService materialService;

    private static CreateMaterialRequest validRequest() {
        return CreateMaterialRequest.builder().name("Thùng carton 60x40x40").unit("thùng")
                .kind(InventoryItemKind.CONSUMABLE).serviceId(12).minStock(10).build();
    }

    @Test
    @DisplayName("POST - ADMIN tạo hàng kho → 201, stock 0, có dịch vụ và giá bán")
    void create_success() throws Exception {
        when(materialService.create(any(CreateMaterialRequest.class))).thenReturn(MaterialResponse.builder()
                .id(1).name("Thùng carton 60x40x40").kind(InventoryItemKind.CONSUMABLE).serviceId(12)
                .serviceName("Thùng carton 60x40x40 (vừa)").unitPrice(new BigDecimal("25000"))
                .stock(0).minStock(10).lowStock(true).isActive(true).build());

        mockMvc.perform(post(URL)
                        .with(user("admin@example.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.kind").value("CONSUMABLE"))
                .andExpect(jsonPath("$.data.serviceId").value(12))
                .andExpect(jsonPath("$.data.stock").value(0))
                .andExpect(jsonPath("$.data.lowStock").value(true));
    }

    @Test
    @DisplayName("POST - thiếu name / unit / kind → 400")
    void create_validation() throws Exception {
        mockMvc.perform(post(URL)
                        .with(user("admin@example.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("POST - serviceId sai quy tắc → 400 mã 9012")
    void create_serviceInvalid() throws Exception {
        when(materialService.create(any(CreateMaterialRequest.class)))
                .thenThrow(new AppException(ErrorCode.ERR_INVENTORY_SERVICE_INVALID, "dụng cụ không được gắn dịch vụ"));

        mockMvc.perform(post(URL)
                        .with(user("admin@example.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(9012));
    }

    @Test
    @DisplayName("POST - dịch vụ đã gắn hàng khác → 409 mã 9013")
    void create_serviceDuplicate() throws Exception {
        when(materialService.create(any(CreateMaterialRequest.class)))
                .thenThrow(new AppException(ErrorCode.ERR_INVENTORY_SERVICE_DUPLICATE, 12));

        mockMvc.perform(post(URL)
                        .with(user("admin@example.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(9013));
    }

    @Test
    @DisplayName("POST - DISPATCHER không được quản lý danh mục hàng kho → 403")
    void create_forbiddenForDispatcher() throws Exception {
        mockMvc.perform(post(URL)
                        .with(user("dispatcher@example.com").roles("COORDINATOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isForbidden());
    }
}
