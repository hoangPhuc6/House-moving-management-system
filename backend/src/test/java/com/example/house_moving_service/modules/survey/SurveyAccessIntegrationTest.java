package com.example.house_moving_service.modules.survey;

import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.identity.entity.Role;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Set;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Chống truy cập chéo qua API, chạy hết tầng (controller → service → PostgreSQL thật): khách khác không xem được khảo sát
 * của đơn không phải của mình, người khảo sát khác không mở được lịch không được phân cho mình. Seed: xem SurveyDbFixture.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SurveyAccessIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private BookingSurveyRepository bookingSurveyRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private BookingRouteRepository bookingRouteRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private SurveyDbFixture fixture;
    private Booking booking;
    private BookingSurvey survey;

    @BeforeEach
    void setUp() {
        fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository, bookingSurveyRepository);
        booking = fixture.booking("BK-ACCESS-SV-01", LocalDateTime.of(2030, 3, 20, 8, 0));
        survey = fixture.survey(booking, SurveyMethod.PHOTO, SurveyStatus.ASSIGNED, null, null, SurveyDbFixture.HUNG);
    }

    // @AuthenticationPrincipal cần đúng kiểu CustomUserDetails
    private static CustomUserDetails principal(long id, RoleCode roleCode) {
        Role role = Role.builder().id(1L).code(roleCode).name(roleCode.name()).build();
        User user = User.builder().id(id).email("access" + id + "@test.vn")
                .password("encoded_pass").isActive(true).roles(Set.of(role)).build();
        return new CustomUserDetails(user);
    }

    private Long otherCustomer() {
        Long userId = jdbc.queryForObject("""
                INSERT INTO users (email, password, full_name, phone_number, is_active, created_at)
                VALUES ('access.other@gmail.com', '$2a$10$dummyHashPassword123', 'Khách Khác', '0906666666', true, now())
                RETURNING id""", Long.class);
        jdbc.update("INSERT INTO customers (user_id, customer_code, created_at) VALUES (?, 'KH-ACCESS-OTHER', now())", userId);
        return userId;
    }

    @Test
    @DisplayName("Chủ đơn xem khảo sát, ảnh của đơn mình → 200; khách khác → 403 ERR_BOOKING_FORBIDDEN")
    void testCustomerAccess() throws Exception {
        long owner = fixture.userId(SurveyDbFixture.CUSTOMER_EMAIL);
        String url = "/api/v1/bookings/" + booking.getId() + "/surveys";

        mockMvc.perform(get(url).with(user(principal(owner, RoleCode.CUSTOMER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(survey.getId()));
        long other = otherCustomer();
        mockMvc.perform(get(url).with(user(principal(other, RoleCode.CUSTOMER))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_BOOKING_FORBIDDEN.getCode()));
        mockMvc.perform(get(url + "/" + survey.getId() + "/attachments").with(user(principal(other, RoleCode.CUSTOMER))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Người khảo sát được phân mở lịch → 200; người khảo sát khác → 403 ERR_SURVEY_FORBIDDEN")
    void testSurveyorAccess() throws Exception {
        long hung = fixture.userId(SurveyDbFixture.HUNG);
        long thinh = fixture.userId(SurveyDbFixture.THINH);
        String url = "/api/v1/field/surveys/" + survey.getId();

        mockMvc.perform(get(url).with(user(principal(hung, RoleCode.STAFF))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(survey.getId()));
        mockMvc.perform(get(url).with(user(principal(thinh, RoleCode.STAFF))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_SURVEY_FORBIDDEN.getCode()));
        mockMvc.perform(get(url + "/attachments").with(user(principal(thinh, RoleCode.STAFF))))
                .andExpect(status().isForbidden());
    }
}
