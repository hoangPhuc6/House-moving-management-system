package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.survey.dto.request.SurveyFilterRequest;
import com.example.house_moving_service.modules.survey.dto.response.SurveySummaryResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyorOptionResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyAttachment;
import com.example.house_moving_service.modules.survey.enums.AttachmentSource;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyQueue;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyAttachmentRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Bộ lọc nhanh của Điều phối, danh sách người để chọn và "Việc của tôi" trên PostgreSQL thật. Khách: lan.nguyen; người
 * khảo sát: hung.tv (V2__seed.sql). Mã đơn bắt đầu bằng BK-QUEUE- để lọc riêng dữ liệu của test.
 */
@SpringBootTest
@Transactional
class SurveyQueueIntegrationTest {

    private static final String CODE_PREFIX = "BK-QUEUE-";

    @Autowired
    private SurveyQueryService surveyQueryService;
    @Autowired
    private FieldSurveyService fieldSurveyService;
    @Autowired
    private BookingSurveyRepository bookingSurveyRepository;
    @Autowired
    private SurveyAttachmentRepository surveyAttachmentRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private Long customerId;
    private Long hungUserId;
    private BookingSurveyRepository.SurveyorView hung;

    // photoWithFiles: qua ảnh, PENDING, có ảnh; photoNoFiles: qua ảnh, PENDING, chưa ảnh
    // onSiteAssigned: tận nơi, phân trước; photoAssigned: qua ảnh, phân sau; photoSubmitted: qua ảnh, đã nộp
    private BookingSurvey photoWithFiles;
    private BookingSurvey photoNoFiles;
    private BookingSurvey onSiteAssigned;
    private BookingSurvey photoAssigned;
    private BookingSurvey photoSubmitted;

    @BeforeEach
    void setUp() {
        Long customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
        hungUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'hung.tv@moveflow.vn'", Long.class);
        hung = bookingSurveyRepository.findSurveyorByUserId(hungUserId).orElseThrow();

        LocalDateTime now = LocalDateTime.now();
        // Đơn đặt sớm nhất ở đầu; giờ đi của onSiteAssigned còn 1 ngày (sắp tới giờ đi)
        photoWithFiles = survey(booking("01", now.plusDays(20), 5), SurveyMethod.PHOTO, SurveyStatus.PENDING, null);
        photoNoFiles = survey(booking("02", now.plusDays(20), 4), SurveyMethod.PHOTO, SurveyStatus.PENDING, null);
        onSiteAssigned = survey(booking("03", now.plusDays(1), 3), SurveyMethod.ON_SITE, SurveyStatus.ASSIGNED, now.minusHours(10));
        photoAssigned = survey(booking("04", now.plusDays(30), 6), SurveyMethod.PHOTO, SurveyStatus.ASSIGNED, now.minusHours(2));
        photoSubmitted = survey(booking("05", now.plusDays(20), 7), SurveyMethod.PHOTO, SurveyStatus.SUBMITTED, now.minusHours(30));
        file(photoWithFiles);
        file(photoWithFiles);
        file(photoAssigned);
        entityManager.flush();
        entityManager.clear();
    }

    private Booking booking(String suffix, LocalDateTime desiredStartAt, int createdDaysAgo) {
        Booking booking = bookingRepository.saveAndFlush(Booking.builder()
                .bookingCode(CODE_PREFIX + suffix)
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .desiredStartAt(desiredStartAt)
                .contactName("Chị Lan")
                .contactPhone("0912345678")
                .build());
        jdbc.update("UPDATE bookings SET created_at = now() - make_interval(days => ?) WHERE id = ?", createdDaysAgo, booking.getId());
        return booking;
    }

    private BookingSurvey survey(Booking booking, SurveyMethod method, SurveyStatus status, LocalDateTime assignedAt) {
        BookingSurvey survey = BookingSurvey.builder().booking(booking).surveyMethod(method).status(status).build();
        if (assignedAt != null) {
            survey.assignSurveyor(hung.getStaffId(), hungUserId, hung.getFullName(), hung.getStaffCode());
            survey.setAssignedAt(assignedAt);
        }
        return bookingSurveyRepository.saveAndFlush(survey);
    }

    private void file(BookingSurvey survey) {
        surveyAttachmentRepository.saveAndFlush(SurveyAttachment.builder().survey(survey)
                .fileUrl("surveys/x/" + survey.getId() + "/" + System.nanoTime() + ".jpg").source(AttachmentSource.CUSTOMER).build());
    }

    private List<SurveySummaryResponse> queue(SurveyQueue queue) {
        PageResponse<SurveySummaryResponse> page = surveyQueryService.search(
                SurveyFilterRequest.builder().queue(queue).bookingCode(CODE_PREFIX).build(), PageRequest.of(0, 20));
        return page.getItems();
    }

    @Test
    @DisplayName("PHOTO_READY: chỉ khảo sát qua ảnh, chưa phân người, đã có ảnh; có số ảnh")
    void testPhotoReady() {
        List<SurveySummaryResponse> rows = queue(SurveyQueue.PHOTO_READY);

        assertThat(rows).extracting(SurveySummaryResponse::getId).containsExactly(photoWithFiles.getId());
        assertThat(rows.get(0).getAttachmentCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("ASSIGNED_NOT_SUBMITTED: mọi hình thức đã phân chưa nộp, phân lâu nhất trước; cờ sắp tới giờ đi")
    void testAssignedNotSubmitted() {
        List<SurveySummaryResponse> rows = queue(SurveyQueue.ASSIGNED_NOT_SUBMITTED);

        assertThat(rows).extracting(SurveySummaryResponse::getId).containsExactly(onSiteAssigned.getId(), photoAssigned.getId());
        assertThat(rows.get(0).getStaff().getUserId()).isEqualTo(hungUserId);
        assertThat(rows.get(0).getAssignedAt()).isNotNull();
        assertThat(rows.get(0).isDepartureSoon()).isTrue();
        assertThat(rows.get(1).isDepartureSoon()).isFalse();
        assertThat(rows.get(1).getAttachmentCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("WAITING_PHOTOS: khảo sát qua ảnh chưa nộp, chờ lâu nhất (đặt đơn sớm nhất) trước; không có lần đã nộp")
    void testWaitingPhotos() {
        List<SurveySummaryResponse> rows = queue(SurveyQueue.WAITING_PHOTOS);

        assertThat(rows).extracting(SurveySummaryResponse::getId)
                .containsExactly(photoAssigned.getId(), photoWithFiles.getId(), photoNoFiles.getId());
        assertThat(rows).extracting(SurveySummaryResponse::getAttachmentCount).containsExactly(1L, 2L, 0L);
        assertThat(rows).allSatisfy(row -> assertThat(row.getBookingCreatedAt()).isNotNull());
        assertThat(rows).extracting(SurveySummaryResponse::getId).doesNotContain(photoSubmitted.getId());
    }

    @Test
    @DisplayName("Danh sách người để chọn: hung.tv giữ 1 khảo sát qua ảnh đang được phân")
    void testListSurveyors() {
        SurveyorOptionResponse option = surveyQueryService.listSurveyors().stream()
                .filter(o -> o.getUserId().equals(hungUserId)).findFirst().orElseThrow();

        assertThat(option.getStaffCode()).isEqualTo("NV-014");
        assertThat(option.getPhotoSurveysHeld()).isEqualTo(1);
    }

    @Test
    @DisplayName("Việc của tôi: mọi lần đang được phân cho người khảo sát (kể cả qua ảnh không có ngày), phân lâu nhất trước")
    void testMyWork() {
        List<SurveySummaryResponse> rows = fieldSurveyService.getMyWork(hungUserId).stream()
                .filter(row -> row.getBookingCode().startsWith(CODE_PREFIX))
                .toList();

        assertThat(rows).extracting(SurveySummaryResponse::getId).containsExactly(onSiteAssigned.getId(), photoAssigned.getId());
        assertThat(rows.get(1).getSurveyDate()).isNull();
        assertThat(rows.get(0).getDesiredStartAt()).isNotNull();
    }
}
