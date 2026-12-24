package com.example.house_moving_service.modules.survey.controller.client;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.mockito.Mockito.verify;
import org.springframework.mock.web.MockMultipartFile;
import com.example.house_moving_service.modules.survey.service.SurveyAttachmentService;
import com.example.house_moving_service.modules.survey.enums.PhotoCategory;
import com.example.house_moving_service.modules.survey.enums.AttachmentSource;
import com.example.house_moving_service.modules.survey.dto.response.SurveyAttachmentResponse;
import com.example.house_moving_service.modules.survey.dto.request.AttachmentUploadInfo;
import org.springframework.http.MediaType;
import com.example.house_moving_service.modules.survey.dto.request.CustomerRescheduleSurveyRequest;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.entity.Role;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.survey.dto.response.CustomerSurveyResponse;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.service.CustomerSurveyService;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Set;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CustomerSurveyControllerTest {

    private static final String URL = "/api/v1/bookings/7/surveys";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CustomerSurveyService customerSurveyService;
    @MockitoBean
    private SurveyAttachmentService surveyAttachmentService;

    // @AuthenticationPrincipal cần đúng kiểu CustomUserDetails
    private static CustomUserDetails principal(long id, RoleCode roleCode) {
        Role role = Role.builder().id(1L).code(roleCode).name(roleCode.name()).build();
        User user = User.builder().id(id).email(roleCode.name().toLowerCase() + "@test.vn")
                .password("encoded_pass").isActive(true).roles(Set.of(role)).build();
        return new CustomUserDetails(user);
    }

    @Test
    @DisplayName("CUSTOMER xem lịch khảo sát đơn của mình → 200; id người gọi lấy từ token")
    void testCustomer_Ok() throws Exception {
        when(customerSurveyService.getByBooking(7, 21L)).thenReturn(List.of(
                CustomerSurveyResponse.builder().id(40).status(SurveyStatus.ASSIGNED).timeSlotLabel("Sáng (08:30 - 11:30)").build()));

        mockMvc.perform(get(URL).with(user(principal(21L, RoleCode.CUSTOMER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(40))
                .andExpect(jsonPath("$.data[0].timeSlotLabel").value("Sáng (08:30 - 11:30)"))
                .andExpect(jsonPath("$.data[0].note").doesNotExist());
    }

    @Test
    @DisplayName("Đơn của khách khác → 403 ERR_BOOKING_FORBIDDEN")
    void testCustomer_NotOwner() throws Exception {
        when(customerSurveyService.getByBooking(7, 22L)).thenThrow(new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN));

        mockMvc.perform(get(URL).with(user(principal(22L, RoleCode.CUSTOMER))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_BOOKING_FORBIDDEN.getCode()));
    }

    @Test
    @DisplayName("MOVER / DISPATCHER / ADMIN gọi API của khách → 403; chưa đăng nhập → 401")
    void testOtherRoles_Forbidden() throws Exception {
        for (RoleCode role : List.of(RoleCode.STAFF, RoleCode.COORDINATOR, RoleCode.ADMIN)) {
            mockMvc.perform(get(URL).with(user(principal(1L, role))))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
        verifyNoInteractions(customerSurveyService);
    }

    // ---------- Khách đổi lịch ----------

    private static final String RESCHEDULE_URL = URL + "/40/reschedule";

    @Test
    @DisplayName("PATCH reschedule - CUSTOMER đổi lịch đơn của mình → 200, truyền đúng đơn, khảo sát, người gọi")
    void testReschedule_Ok() throws Exception {
        when(customerSurveyService.reschedule(eq(7), eq(40), any(CustomerRescheduleSurveyRequest.class), eq(21L)))
                .thenReturn(CustomerSurveyResponse.builder().id(40).status(SurveyStatus.PENDING)
                        .timeSlotLabel("Chiều (13:30 - 16:30)").build());

        mockMvc.perform(patch(RESCHEDULE_URL).with(user(principal(21L, RoleCode.CUSTOMER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"surveyDate\":\"2026-11-05\",\"timeSlotId\":2,\"reason\":\"Bận buổi sáng\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(40))
                .andExpect(jsonPath("$.data.timeSlotLabel").value("Chiều (13:30 - 16:30)"));
    }

    @Test
    @DisplayName("PATCH reschedule - lý do quá dài → 400, báo đúng field, không gọi service (thiếu ngày / khung giờ kiểm ở service theo hình thức)")
    void testReschedule_ReasonTooLong() throws Exception {
        mockMvc.perform(patch(RESCHEDULE_URL).with(user(principal(21L, RoleCode.CUSTOMER)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"" + "a".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").exists());
        verifyNoInteractions(customerSurveyService);
    }

    @Test
    @DisplayName("PATCH reschedule - đã phân người → 400 ERR_SURVEY_INVALID_STATUS; đơn của người khác → 403")
    void testReschedule_Errors() throws Exception {
        String body = "{\"surveyDate\":\"2026-11-05\",\"timeSlotId\":2}";
        when(customerSurveyService.reschedule(eq(7), eq(40), any(), eq(21L)))
                .thenThrow(new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS));
        when(customerSurveyService.reschedule(eq(7), eq(40), any(), eq(22L)))
                .thenThrow(new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN));

        mockMvc.perform(patch(RESCHEDULE_URL).with(user(principal(21L, RoleCode.CUSTOMER)))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_SURVEY_INVALID_STATUS.getCode()));
        mockMvc.perform(patch(RESCHEDULE_URL).with(user(principal(22L, RoleCode.CUSTOMER)))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("PATCH reschedule - DISPATCHER / ADMIN dùng API của khách → 403")
    void testReschedule_OtherRoles_Forbidden() throws Exception {
        for (RoleCode role : List.of(RoleCode.COORDINATOR, RoleCode.ADMIN)) {
            mockMvc.perform(patch(RESCHEDULE_URL).with(user(principal(1L, role)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"surveyDate\":\"2026-11-05\",\"timeSlotId\":2}"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(customerSurveyService);
    }

    // ---------- Ảnh, video khảo sát ----------

    private static final String ATTACHMENTS_URL = URL + "/40/attachments";

    @Test
    @DisplayName("POST attachments - CUSTOMER gửi ảnh kèm loại ảnh, mô tả → 201; truyền đúng đơn, khảo sát, thông tin, người gọi")
    void testUploadAttachment_Created() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "phong.jpg", "image/jpeg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
        when(customerUpload()).thenReturn(SurveyAttachmentResponse.builder().id(100)
                .source(AttachmentSource.CUSTOMER).category(PhotoCategory.ROOMS).build());

        mockMvc.perform(multipart(ATTACHMENTS_URL).file(file)
                        .param("category", "ROOMS").param("subject", "Phòng khách")
                        .with(user(principal(21L, RoleCode.CUSTOMER))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(100))
                .andExpect(jsonPath("$.data.source").value("CUSTOMER"));
        verify(surveyAttachmentService).uploadForCustomer(eq(7), eq(40), any(),
                eq(new AttachmentUploadInfo(PhotoCategory.ROOMS, "Phòng khách", null)), eq(21L));
    }

    private SurveyAttachmentResponse customerUpload() {
        return surveyAttachmentService.uploadForCustomer(eq(7), eq(40), any(), any(), eq(21L));
    }

    @Test
    @DisplayName("POST attachments - khảo sát tận nơi → 400 ERR_SURVEY_INVALID_STATUS")
    void testUploadAttachment_NotAllowed() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "phong.jpg", "image/jpeg", new byte[]{1});
        when(customerUpload()).thenThrow(new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS));

        mockMvc.perform(multipart(ATTACHMENTS_URL).file(file).with(user(principal(21L, RoleCode.CUSTOMER))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_SURVEY_INVALID_STATUS.getCode()));
    }

    @Test
    @DisplayName("GET attachments → 200; DELETE attachments/{id} → 200 kèm thông báo")
    void testListAndDeleteAttachment() throws Exception {
        when(surveyAttachmentService.listForCustomer(7, 40, 21L))
                .thenReturn(List.of(SurveyAttachmentResponse.builder().id(100).build()));

        mockMvc.perform(get(ATTACHMENTS_URL).with(user(principal(21L, RoleCode.CUSTOMER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(100));
        mockMvc.perform(delete(ATTACHMENTS_URL + "/100").with(user(principal(21L, RoleCode.CUSTOMER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Đã xóa tệp đính kèm"));
        verify(surveyAttachmentService).deleteForCustomer(7, 40, 100, 21L);
    }

    @Test
    @DisplayName("Ảnh khảo sát - MOVER / DISPATCHER / ADMIN dùng API của khách → 403")
    void testAttachments_OtherRoles_Forbidden() throws Exception {
        for (RoleCode role : List.of(RoleCode.STAFF, RoleCode.COORDINATOR, RoleCode.ADMIN)) {
            mockMvc.perform(get(ATTACHMENTS_URL).with(user(principal(1L, role))))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(surveyAttachmentService);
    }
}
