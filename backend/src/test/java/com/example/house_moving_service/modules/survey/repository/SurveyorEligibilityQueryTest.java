package com.example.house_moving_service.modules.survey.repository;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Ai phân đi khảo sát được (existsAssignableSurveyor) trên PostgreSQL thật, theo tài khoản mẫu trong V2__seed.sql:
 * hung.tv (STAFF, có hồ sơ staff), chau.lm (COORDINATOR), trang.pt (ADMIN), lan.nguyen (CUSTOMER).
 */
@SpringBootTest
@Transactional
class SurveyorEligibilityQueryTest {

    @Autowired
    private BookingSurveyRepository bookingSurveyRepository;
    @Autowired
    private JdbcTemplate jdbc;

    private Long userId(String email) {
        return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
    }

    @Test
    @DisplayName("Nhân viên STAFF có hồ sơ staff đang làm → được phân")
    void testActiveStaff_Assignable() {
        assertThat(bookingSurveyRepository.existsAssignableSurveyor(userId("hung.tv@moveflow.vn"))).isTrue();
    }

    @Test
    @DisplayName("Điều phối, Admin, khách (không có hồ sơ staff hoặc không có vai trò STAFF) → không được phân")
    void testOtherRoles_NotAssignable() {
        assertThat(bookingSurveyRepository.existsAssignableSurveyor(userId("chau.lm@moveflow.vn"))).isFalse();
        assertThat(bookingSurveyRepository.existsAssignableSurveyor(userId("trang.pt@moveflow.vn"))).isFalse();
        assertThat(bookingSurveyRepository.existsAssignableSurveyor(userId("lan.nguyen@gmail.com"))).isFalse();
        assertThat(bookingSurveyRepository.existsAssignableSurveyor(999_999L)).isFalse();
    }

    @Test
    @DisplayName("Nhân viên đã nghỉ (work_status khác ACTIVE) hoặc tài khoản bị khóa → không được phân")
    void testInactiveStaffOrAccount_NotAssignable() {
        Long thinh = userId("thinh.nd@moveflow.vn");
        Long khoi = userId("khoi.pm@moveflow.vn");
        jdbc.update("UPDATE staff SET work_status = 'INACTIVE' WHERE user_id = ?", thinh);
        jdbc.update("UPDATE users SET is_active = false WHERE id = ?", khoi);

        assertThat(bookingSurveyRepository.existsAssignableSurveyor(thinh)).isFalse();
        assertThat(bookingSurveyRepository.existsAssignableSurveyor(khoi)).isFalse();
    }
}
