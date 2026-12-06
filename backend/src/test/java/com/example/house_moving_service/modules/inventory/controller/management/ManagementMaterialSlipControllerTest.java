package com.example.house_moving_service.modules.inventory.controller.management;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.entity.Role;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipFilterRequest;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipResponse;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipSummaryResponse;
import com.example.house_moving_service.modules.inventory.service.MaterialSlipService;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Phân quyền phiếu vật tư: xem cho ADMIN và COORDINATOR, các thao tác ghi chỉ ADMIN. */
@SpringBootTest
@AutoConfigureMockMvc
class ManagementMaterialSlipControllerTest {

    private static final String LINES_BODY = "{\"lines\":[{\"inventoryItemId\":1,\"quantity\":2}]}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MaterialSlipService materialSlipService;

    private static CustomUserDetails principal(long id, RoleCode roleCode) {
        Role role = Role.builder().id(1L).code(roleCode).name(roleCode.name()).build();
        User user = User.builder().id(id).email(roleCode.name().toLowerCase() + "@housemoving.vn")
                .password("encoded_pass").isActive(true).roles(Set.of(role)).build();
        return new CustomUserDetails(user);
    }

    @Test
    @DisplayName("ADMIN lập phiếu → 201")
    void create_admin() throws Exception {
        when(materialSlipService.create(eq(5), isNull(), eq(1L)))
                .thenReturn(MaterialSlipResponse.builder().id(9).build());

        mockMvc.perform(post("/api/v1/management/bookings/5/material-slip")
                        .with(user(principal(1L, RoleCode.ADMIN))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(9));
    }

    @Test
    @DisplayName("COORDINATOR lập phiếu, sửa dòng, xuất thêm, kiểm nhận → 403, service không được gọi")
    void writeActions_coordinatorForbidden() throws Exception {
        CustomUserDetails coordinator = principal(2L, RoleCode.COORDINATOR);

        mockMvc.perform(post("/api/v1/management/bookings/5/material-slip").with(user(coordinator)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_FORBIDDEN.getCode()));
        mockMvc.perform(put("/api/v1/management/material-slips/9/lines").with(user(coordinator))
                        .contentType(MediaType.APPLICATION_JSON).content(LINES_BODY))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/management/material-slips/9/additional-issues").with(user(coordinator))
                        .contentType(MediaType.APPLICATION_JSON).content(LINES_BODY))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/management/material-slips/9/confirm-return").with(user(coordinator)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(materialSlipService);
    }

    @Test
    @DisplayName("COORDINATOR xem danh sách và chi tiết phiếu → 200")
    void readActions_coordinatorAllowed() throws Exception {
        CustomUserDetails coordinator = principal(2L, RoleCode.COORDINATOR);
        when(materialSlipService.search(any(MaterialSlipFilterRequest.class), any(Pageable.class)))
                .thenReturn(PageResponse.from(new PageImpl<MaterialSlipSummaryResponse>(List.of())));
        when(materialSlipService.getById(9)).thenReturn(MaterialSlipResponse.builder().id(9).build());

        mockMvc.perform(get("/api/v1/management/material-slips").with(user(coordinator)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/management/material-slips/9").with(user(coordinator)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(9));
        verify(materialSlipService).getById(9);
    }

    @Test
    @DisplayName("STAFF (nhân viên hiện trường) gọi API quản lý → 403")
    void staffForbidden() throws Exception {
        mockMvc.perform(get("/api/v1/management/material-slips").with(user(principal(3L, RoleCode.STAFF))))
                .andExpect(status().isForbidden());
    }
}
