package com.example.house_moving_service.modules.survey;

import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.example.house_moving_service.modules.survey.service.StaffExternalScheduleChecker;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.survey.dto.request.AssignSurveyStaffRequest;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyTimeSlotRepository;
import com.example.house_moving_service.modules.survey.service.SurveyManagementService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Hai Điều phối cùng lúc phân một người vào cùng ngày, cùng khung giờ cho hai đơn: bảng không có ràng buộc duy nhất nên
 * SurveyScheduleValidator khóa dòng staff của người đó trước khi so trùng; đúng một lượt thành công. Cần transaction thật
 * (không @Transactional) để hai thread đua nhau; dữ liệu tự tạo và tự xóa sau test. Seed: xem SurveyDbFixture.
 */
@SpringBootTest
class SurveyConcurrencyIntegrationTest {

    private static final LocalDate DAY = LocalDate.now().plusDays(5);

    @Autowired
    private SurveyManagementService managementService;
    @Autowired
    private BookingSurveyRepository bookingSurveyRepository;
    @Autowired
    private SurveyTimeSlotRepository surveyTimeSlotRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private BookingRouteRepository bookingRouteRepository;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;
    // Lịch bận bên vận chuyển (phần xếp lịch cài đặt) còn truy vấn theo schema cũ: giả lập "không bận"
    @MockitoBean
    private StaffExternalScheduleChecker staffExternalScheduleChecker;

    private final List<Integer> createdBookingIds = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (Integer id : createdBookingIds) {
            jdbc.update("DELETE FROM booking_audit_logs WHERE booking_id = ?", id);
            jdbc.update("DELETE FROM booking_surveys WHERE booking_id = ?", id);
            jdbc.update("DELETE FROM booking_routes WHERE booking_id = ?", id);
            jdbc.update("DELETE FROM bookings WHERE id = ?", id);
        }
    }

    @Test
    @DisplayName("2 thread cùng phân hung.tv vào cùng ngày, cùng khung cho 2 đơn → đúng 1 thành công, lượt kia ERR_SURVEY_STAFF_CONFLICT")
    void testRaceOnSameStaffSlot() throws Exception {
        SurveyTimeSlot slot = surveyTimeSlotRepository.findAllByIsActiveTrueOrderByStartTimeAsc().getFirst();
        List<Integer> surveyIds = transactionTemplate.execute(status -> {
            SurveyDbFixture fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository,
                    bookingSurveyRepository);
            List<Integer> ids = new ArrayList<>();
            for (String code : List.of("BK-RACE-SV-01", "BK-RACE-SV-02")) {
                Booking booking = fixture.booking(code, DAY.plusDays(15).atTime(8, 0));
                createdBookingIds.add(booking.getId());
                BookingSurvey survey = fixture.survey(booking, SurveyMethod.ON_SITE, SurveyStatus.PENDING, DAY, slot, null);
                ids.add(survey.getId());
            }
            return ids;
        });
        Long hung = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, SurveyDbFixture.HUNG);
        Long coordinator = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, SurveyDbFixture.COORDINATOR);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<Object>> results = new ArrayList<>();
        for (Integer surveyId : surveyIds) {
            results.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                try {
                    return managementService.assign(surveyId, AssignSurveyStaffRequest.builder().staffId(hung).build(), coordinator);
                } catch (RuntimeException ex) {
                    return ex;
                }
            }));
        }
        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        go.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();

        List<Object> outcomes = new ArrayList<>();
        for (Future<Object> result : results) {
            outcomes.add(result.get());
        }
        List<Object> failures = outcomes.stream().filter(RuntimeException.class::isInstance).toList();
        assertThat(failures).as("đúng 1 lượt bị từ chối: %s", outcomes).hasSize(1);
        assertThat(failures.getFirst()).isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(ErrorCode.ERR_SURVEY_STAFF_CONFLICT);

        Integer assigned = jdbc.queryForObject("""
                SELECT COUNT(*) FROM booking_surveys bs JOIN staff st ON st.id = bs.survey_staff_id
                WHERE st.user_id = ? AND bs.survey_date = ? AND bs.survey_time_slot_id = ? AND bs.status = 'ASSIGNED'
                """, Integer.class, hung, DAY, slot.getId());
        assertThat(assigned).isEqualTo(1);
    }
}
