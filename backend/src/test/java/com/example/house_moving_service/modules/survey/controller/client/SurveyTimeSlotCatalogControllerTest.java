package com.example.house_moving_service.modules.survey.controller.client;

import com.example.house_moving_service.modules.identity.entity.Role;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.survey.dto.response.SurveyTimeSlotResponse;
import com.example.house_moving_service.modules.survey.service.SurveyTimeSlotService;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SurveyTimeSlotCatalogControllerTest {

    private static final String URL = "/api/v1/survey-time-slots";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SurveyTimeSlotService surveyTimeSlotService;

    private static CustomUserDetails principal(long id, RoleCode roleCode) {
        Role role = Role.builder().id(1L).code(roleCode).name(roleCode.name()).build();
        User user = User.builder().id(id).email(roleCode.name().toLowerCase() + "@test.vn")
                .password("encoded_pass").isActive(true).roles(Set.of(role)).build();
        return new CustomUserDetails(user);
    }

    @Test
    @DisplayName("CUSTOMER đọc được khung giờ khảo sát đang bật → 200")
    void testCustomer_Ok() throws Exception {
        when(surveyTimeSlotService.getAll(true)).thenReturn(List.of(
                SurveyTimeSlotResponse.builder().id(1).label("Sáng")
                        .startTime(LocalTime.of(8, 30)).endTime(LocalTime.of(11, 30)).isActive(true).build()));

        mockMvc.perform(get(URL).with(user(principal(21L, RoleCode.CUSTOMER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(1))
                .andExpect(jsonPath("$.data[0].label").value("Sáng"));
    }

    @Test
    @DisplayName("Chưa đăng nhập → 401, không đọc dữ liệu")
    void testAnonymous_Unauthorized() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(surveyTimeSlotService);
    }
}
