package com.example.house_moving_service.modules.scheduling.controller;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.entity.Role;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.scheduling.dto.response.RescheduleRequestResponse;
import com.example.house_moving_service.modules.scheduling.enums.RescheduleRequestStatus;
import com.example.house_moving_service.modules.scheduling.service.RescheduleRequestService;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RescheduleRequestControllerTest {

    private static final String CUSTOMER_URL = "/api/v1/bookings/7/reschedule-requests";
    private static final String MANAGEMENT_URL = "/api/v1/management/reschedule-requests";

    @Autowired
    private MockMvc mockMvc;
    @MockitoBean
    private RescheduleRequestService service;

    private static CustomUserDetails principal(long id, RoleCode roleCode) {
        Role role = Role.builder().id(1L).code(roleCode).name(roleCode.name()).build();
        return new CustomUserDetails(User.builder().id(id).email(roleCode.name().toLowerCase() + "@test.vn")
                .password("encoded_pass").isActive(true).roles(Set.of(role)).build());
    }

    @Test
    @DisplayName("Khách gửi yêu cầu → 201; đang có yêu cầu chờ → 409; Điều phối gọi API của khách → 403")
    void customerRequests() throws Exception {
        String body = "{\"startAt\":\"2028-03-03T13:30:00\"}";
        when(service.requestMoving(eq(7), any(), eq(21L)))
                .thenReturn(RescheduleRequestResponse.builder().id(5).status(RescheduleRequestStatus.PENDING).build())
                .thenThrow(new AppException(ErrorCode.ERR_RESCHEDULE_REQUEST_PENDING));

        mockMvc.perform(post(CUSTOMER_URL + "/moving").with(user(principal(21L, RoleCode.CUSTOMER)))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("PENDING"));
        mockMvc.perform(post(CUSTOMER_URL + "/moving").with(user(principal(21L, RoleCode.CUSTOMER)))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(8026));
        mockMvc.perform(post(CUSTOMER_URL + "/moving").with(user(principal(1L, RoleCode.COORDINATOR)))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Điều phối duyệt không cần body hoặc kèm staffId; từ chối phải có lý do; khách không duyệt được")
    void coordinatorResolves() throws Exception {
        var coordinator = user(principal(2L, RoleCode.COORDINATOR));
        mockMvc.perform(patch(MANAGEMENT_URL + "/5/approve").with(coordinator)).andExpect(status().isOk());
        verify(service).approve(5, null, 2L);
        mockMvc.perform(patch(MANAGEMENT_URL + "/5/approve").with(coordinator)
                .contentType(MediaType.APPLICATION_JSON).content("{\"staffId\":9}")).andExpect(status().isOk());
        verify(service).approve(5, 9L, 2L);
        mockMvc.perform(patch(MANAGEMENT_URL + "/5/reject").with(coordinator)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\" \"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.reason").exists());
    }

    @Test
    @DisplayName("Khách gọi API quản lý → 403; đường dẫn tự đổi lịch cũ không còn")
    void customerCannotResolveOrChangeDirectly() throws Exception {
        var customer = user(principal(21L, RoleCode.CUSTOMER));
        mockMvc.perform(get(MANAGEMENT_URL).with(customer)).andExpect(status().isForbidden());
        mockMvc.perform(patch(MANAGEMENT_URL + "/5/approve").with(customer)).andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/bookings/7/reschedule").with(customer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"startAt\":\"2028-03-03T13:30:00\"}"))
                .andExpect(status().is4xxClientError());
        verifyNoInteractions(service);
    }
}
