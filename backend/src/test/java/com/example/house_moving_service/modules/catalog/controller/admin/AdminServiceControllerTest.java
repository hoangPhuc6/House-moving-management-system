package com.example.house_moving_service.modules.catalog.controller.admin;

import com.example.house_moving_service.modules.catalog.dto.request.CreateServiceRequest;
import com.example.house_moving_service.modules.catalog.dto.request.UpdateServiceRequest;
import com.example.house_moving_service.modules.catalog.dto.request.UpdateServiceActiveRequest;
import com.example.house_moving_service.modules.catalog.dto.response.ServiceResponse;
import com.example.house_moving_service.modules.catalog.service.ServiceCatalogService;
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
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdminServiceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private ServiceCatalogService serviceCatalogService;

    @Test
    @DisplayName("POST /api/v1/admin/services - Success with ADMIN role returns 201")
    void createService_Success() throws Exception {
        CreateServiceRequest request = CreateServiceRequest.builder()
                .serviceTypeId(1)
                .name("Xe tải 1.5 tấn")
                .description("Phù hợp chuyển nhà trọ")
                .unit("lần").basePrice(new BigDecimal("500000.00"))
                .build();

        ServiceResponse response = ServiceResponse.builder()
                .id(1)
                .serviceTypeId(1)
                .serviceTypeName("Xe tải")
                .name("Xe tải 1.5 tấn")
                .description("Phù hợp chuyển nhà trọ")
                .unit("lần")
                .basePrice(new BigDecimal("500000.00"))
                .isActive(true)
                .build();

        when(serviceCatalogService.create(any(CreateServiceRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/admin/services")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.message").value("Tạo dịch vụ thành công"))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.basePrice").value(500000.00))
                .andExpect(jsonPath("$.data.unit").value("lần"))
                .andExpect(jsonPath("$.data.isActive").value(true));
    }

    @Test
    @DisplayName("POST /api/v1/admin/services - Validation failure (price <= 0) returns 400")
    void createService_InvalidPrice_ReturnsBadRequest() throws Exception {
        CreateServiceRequest request = CreateServiceRequest.builder()
                .serviceTypeId(1)
                .name("Dịch vụ lỗi giá")
                .unit("lần").basePrice(BigDecimal.ZERO)
                .build();

        mockMvc.perform(post("/api/v1/admin/services")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1001))
                .andExpect(jsonPath("$.errors.basePrice").exists());
    }

    @Test
    @DisplayName("POST /api/v1/admin/services - Non-admin role (CUSTOMER) returns 403 Forbidden")
    void createService_ForbiddenForCustomer() throws Exception {
        CreateServiceRequest request = CreateServiceRequest.builder()
                .serviceTypeId(1)
                .name("Dịch vụ test")
                .unit("lần").basePrice(new BigDecimal("100000.00"))
                .build();

        mockMvc.perform(post("/api/v1/admin/services")
                        .with(user("customer@example.com").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(1006));
    }

    @Test
    @DisplayName("GET /api/v1/admin/services - Filter by typeId and isActive returns 200")
    void getAllServices_WithFilters_Returns200() throws Exception {
        List<ServiceResponse> list = List.of(
                ServiceResponse.builder()
                        .id(1)
                        .serviceTypeId(1)
                        .name("Xe 1")
                        .basePrice(new BigDecimal("300000.00"))
                        .isActive(true)
                        .build()
        );

        when(serviceCatalogService.getAll(1, true)).thenReturn(list);

        mockMvc.perform(get("/api/v1/admin/services")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .param("typeId", "1")
                        .param("isActive", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(1));
    }

    @Test
    @DisplayName("GET /api/v1/admin/services/{id} - Success returns 200")
    void getServiceById_Success() throws Exception {
        ServiceResponse response = ServiceResponse.builder()
                .id(1)
                .serviceTypeId(1)
                .name("Xe 1")
                .basePrice(new BigDecimal("300000.00"))
                .isActive(true)
                .build();

        when(serviceCatalogService.getById(1)).thenReturn(response);

        mockMvc.perform(get("/api/v1/admin/services/1")
                        .with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.id").value(1));
    }

    @Test
    @DisplayName("PUT /api/v1/admin/services/{id} - Success returns 200")
    void updateService_Success() throws Exception {
        UpdateServiceRequest request = UpdateServiceRequest.builder()
                .serviceTypeId(1)
                .name("Xe cập nhật")
                .unit("lần").basePrice(new BigDecimal("600000.00"))
                .build();

        ServiceResponse response = ServiceResponse.builder()
                .id(1)
                .serviceTypeId(1)
                .name("Xe cập nhật")
                .basePrice(new BigDecimal("600000.00"))
                .isActive(true)
                .build();

        when(serviceCatalogService.update(eq(1), any(UpdateServiceRequest.class))).thenReturn(response);

        mockMvc.perform(put("/api/v1/admin/services/1")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.name").value("Xe cập nhật"));
    }

    @Test
    @DisplayName("PATCH /api/v1/admin/services/{id}/active - Success returns 200")
    void updateServiceActive_Success() throws Exception {
        UpdateServiceActiveRequest request = UpdateServiceActiveRequest.builder()
                .isActive(false)
                .build();

        ServiceResponse response = ServiceResponse.builder()
                .id(1)
                .serviceTypeId(1)
                .name("Xe 1")
                .isActive(false)
                .build();

        when(serviceCatalogService.updateActive(eq(1), any(UpdateServiceActiveRequest.class))).thenReturn(response);

        mockMvc.perform(patch("/api/v1/admin/services/1/active")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.isActive").value(false));
    }

    @Test
    @DisplayName("PATCH /api/v1/admin/services/{id}/active - Thiếu isActive thì trả 400")
    void updateServiceActive_MissingIsActive_ReturnsBadRequest() throws Exception {
        mockMvc.perform(patch("/api/v1/admin/services/1/active")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1001))
                .andExpect(jsonPath("$.errors.isActive").exists());
    }

    @Test
    @DisplayName("POST /api/v1/admin/services - Thiếu unit thì trả 400 kèm lỗi ở trường unit")
    void createService_MissingUnit_ReturnsBadRequest() throws Exception {
        CreateServiceRequest request = CreateServiceRequest.builder()
                .serviceTypeId(1)
                .name("Dịch vụ thiếu đơn vị")
                .basePrice(new BigDecimal("100000.00"))
                .build();

        mockMvc.perform(post("/api/v1/admin/services")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1001))
                .andExpect(jsonPath("$.errors.unit").exists());
    }

    @Test
    @DisplayName("DELETE /api/v1/admin/services/{id} - Soft-delete returns 200 OK")
    void softDeleteService_Success() throws Exception {
        doNothing().when(serviceCatalogService).softDelete(1);

        mockMvc.perform(delete("/api/v1/admin/services/1")
                        .with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.message").value("Xóa dịch vụ thành công (đã chuyển sang ngừng hoạt động)"));
    }
}

