package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.survey.SurveyDbFixture;
import com.example.house_moving_service.modules.survey.dto.request.SurveyFilterRequest;
import com.example.house_moving_service.modules.survey.dto.response.SurveySummaryResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyTimeSlotRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Danh sách khảo sát của Điều phối trên PostgreSQL thật: thứ tự mặc định (theo ngày rồi giờ bắt đầu khung giờ, lần chưa
 * có ngày xếp cuối) chạy được cùng fetch join của bộ lọc và query đếm; phân trang. Seed: xem SurveyDbFixture.
 * Mã đơn bắt đầu bằng BK-QRY-SV- để lọc riêng dữ liệu của test.
 */
@SpringBootTest
@Transactional
class SurveyQueryServiceIntegrationTest {

    private static final LocalDate DAY = LocalDate.of(2030, 3, 5);

    @Autowired
    private SurveyQueryService surveyQueryService;
    @Autowired
    private BookingSurveyRepository bookingSurveyRepository;
    @Autowired
    private SurveyTimeSlotRepository surveyTimeSlotRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private BookingRouteRepository bookingRouteRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private BookingSurvey nextDayMorning;
    private BookingSurvey dayAfternoon;
    private BookingSurvey dayMorning;
    private BookingSurvey noDate;

    @BeforeEach
    void setUp() {
        SurveyDbFixture fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository,
                bookingSurveyRepository);
        List<SurveyTimeSlot> slots = surveyTimeSlotRepository.findAllByIsActiveTrueOrderByStartTimeAsc();
        SurveyTimeSlot morning = slots.get(0);
        SurveyTimeSlot afternoon = slots.get(1);
        LocalDateTime departure = LocalDateTime.of(2030, 3, 20, 8, 0);
        // Tạo lệch thứ tự để chắc chắn kết quả do sắp xếp, không do thứ tự thêm
        nextDayMorning = fixture.survey(booking(fixture, "01", departure), SurveyMethod.ON_SITE, SurveyStatus.ASSIGNED,
                DAY.plusDays(1), morning, SurveyDbFixture.HUNG);
        noDate = fixture.survey(booking(fixture, "02", departure), SurveyMethod.PHOTO, SurveyStatus.PENDING, null, null, null);
        dayAfternoon = fixture.survey(booking(fixture, "03", departure), SurveyMethod.ON_SITE, SurveyStatus.ASSIGNED,
                DAY, afternoon, SurveyDbFixture.HUNG);
        dayMorning = fixture.survey(booking(fixture, "04", departure), SurveyMethod.VIDEO_CALL, SurveyStatus.ASSIGNED,
                DAY, morning, SurveyDbFixture.THINH);
        entityManager.clear();
    }

    private static Booking booking(SurveyDbFixture fixture, String suffix, LocalDateTime departure) {
        return fixture.booking("BK-QRY-SV-" + suffix, departure);
    }

    private PageResponse<SurveySummaryResponse> search(int page, int size) {
        return surveyQueryService.search(SurveyFilterRequest.builder().bookingCode("BK-QRY-SV-").build(), PageRequest.of(page, size));
    }

    @Test
    @DisplayName("search không truyền sort: theo ngày rồi giờ bắt đầu, lần chưa có ngày cuối cùng; có địa chỉ lấy hàng, người khảo sát")
    void testSearch_DefaultSort() {
        PageResponse<SurveySummaryResponse> page = search(0, 10);

        assertThat(page.getTotalElements()).isEqualTo(4);
        assertThat(page.getItems()).extracting(SurveySummaryResponse::getId)
                .containsExactly(dayMorning.getId(), dayAfternoon.getId(), nextDayMorning.getId(), noDate.getId());
        assertThat(page.getItems().get(0).getPickupAddress()).startsWith("123 Lê Lợi");
        assertThat(page.getItems().get(0).getStaff().getFullName()).isEqualTo("Nguyễn Đức Thịnh");
        assertThat(page.getItems().get(3).getStaff()).isNull();
    }

    @Test
    @DisplayName("search phân trang: trang 2 cỡ 3 còn 1 phần tử (lần chưa có ngày), tổng vẫn 4")
    void testSearch_Paging() {
        PageResponse<SurveySummaryResponse> page = search(1, 3);

        assertThat(page.getTotalElements()).isEqualTo(4);
        assertThat(page.getItems()).extracting(SurveySummaryResponse::getId).containsExactly(noDate.getId());
    }
}
