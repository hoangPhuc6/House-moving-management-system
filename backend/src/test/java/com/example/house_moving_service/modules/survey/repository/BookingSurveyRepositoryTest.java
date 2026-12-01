package com.example.house_moving_service.modules.survey.repository;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.survey.SurveyDbFixture;
import com.example.house_moving_service.modules.survey.dto.request.SurveyFilterRequest;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.specification.BookingSurveySpecification;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Truy vấn của BookingSurveyRepository trên PostgreSQL thật, seed mới (xem SurveyDbFixture): so trùng lịch, lịch theo
 * người, lần mới nhất, bộ lọc danh sách. Bảng mới không có ràng buộc duy nhất / kiểm tra trên booking_surveys nên không
 * còn test vi phạm ràng buộc; chặn trùng lịch nằm ở SurveyScheduleValidator.
 */
@SpringBootTest
@Transactional
class BookingSurveyRepositoryTest {

    private static final LocalDate DAY = LocalDate.of(2030, 3, 5);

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

    private SurveyDbFixture fixture;
    private Booking booking1;
    private Booking booking2;
    private Long hung;
    private Long thinh;
    private SurveyTimeSlot morning;
    private SurveyTimeSlot afternoon;

    @BeforeEach
    void setUp() {
        fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository, bookingSurveyRepository);
        booking1 = fixture.booking("BK-REPO-SV-01", LocalDateTime.of(2030, 3, 20, 8, 0));
        booking2 = fixture.booking("BK-REPO-SV-02", LocalDateTime.of(2030, 3, 21, 8, 0));
        hung = fixture.userId(SurveyDbFixture.HUNG);
        thinh = fixture.userId(SurveyDbFixture.THINH);
        List<SurveyTimeSlot> slots = surveyTimeSlotRepository.findAllByIsActiveTrueOrderByStartTimeAsc();
        morning = slots.get(0);
        afternoon = slots.get(1);
    }

    private BookingSurvey onSite(Booking booking, SurveyStatus status, LocalDate date, SurveyTimeSlot slot, String surveyor) {
        return fixture.survey(booking, SurveyMethod.ON_SITE, status, date, slot, surveyor);
    }

    @Test
    @DisplayName("existsSurveySlotConflict: cùng người, ngày, khung đang ASSIGNED → trùng; đổi lịch bỏ qua chính nó")
    void testSlotConflict_DetectedAndExcludeSelf() {
        BookingSurvey taken = onSite(booking1, SurveyStatus.ASSIGNED, DAY, morning, SurveyDbFixture.HUNG);

        assertThat(bookingSurveyRepository.existsSurveySlotConflict(hung, DAY, morning.getId(), SurveyStatus.OCCUPYING_SLOT, null))
                .isTrue();
        assertThat(bookingSurveyRepository.existsSurveySlotConflict(hung, DAY, morning.getId(), SurveyStatus.OCCUPYING_SLOT, taken.getId()))
                .isFalse();
    }

    @Test
    @DisplayName("existsSurveySlotConflict: khác ngày / khác khung / khác người / lịch đã hủy, đã nộp đều không trùng")
    void testSlotConflict_NoConflictCases() {
        onSite(booking1, SurveyStatus.ASSIGNED, DAY, morning, SurveyDbFixture.HUNG);
        onSite(booking2, SurveyStatus.CANCELLED, DAY, afternoon, SurveyDbFixture.HUNG);

        assertThat(bookingSurveyRepository.existsSurveySlotConflict(hung, DAY.plusDays(1), morning.getId(), SurveyStatus.OCCUPYING_SLOT, null)).isFalse();
        assertThat(bookingSurveyRepository.existsSurveySlotConflict(thinh, DAY, morning.getId(), SurveyStatus.OCCUPYING_SLOT, null)).isFalse();
        assertThat(bookingSurveyRepository.existsSurveySlotConflict(hung, DAY, afternoon.getId(), SurveyStatus.OCCUPYING_SLOT, null)).isFalse();
    }

    @Test
    @DisplayName("lockSurveyorRow: khóa được dòng staff của người có hồ sơ staff; người không có hồ sơ → rỗng")
    void testLockSurveyorRow() {
        assertThat(bookingSurveyRepository.lockSurveyorRow(hung)).isPresent();
        assertThat(bookingSurveyRepository.lockSurveyorRow(fixture.userId(SurveyDbFixture.COORDINATOR))).isEmpty();
    }

    @Test
    @DisplayName("findByStaffAndDateRange: chỉ lịch của người đó trong khoảng ngày, đúng trạng thái, sắp theo ngày rồi giờ")
    void testFindByStaffAndDateRange() {
        BookingSurvey laterDay = onSite(booking1, SurveyStatus.ASSIGNED, DAY.plusDays(1), morning, SurveyDbFixture.HUNG);
        BookingSurvey afternoonFirstDay = onSite(booking2, SurveyStatus.ASSIGNED, DAY, afternoon, SurveyDbFixture.HUNG);
        Booking booking3 = fixture.booking("BK-REPO-SV-03", LocalDateTime.of(2030, 3, 22, 8, 0));
        BookingSurvey morningFirstDay = onSite(booking3, SurveyStatus.SUBMITTED, DAY, morning, SurveyDbFixture.HUNG);
        Booking booking4 = fixture.booking("BK-REPO-SV-04", LocalDateTime.of(2030, 3, 22, 8, 0));
        onSite(booking4, SurveyStatus.ASSIGNED, DAY, morning, SurveyDbFixture.THINH);
        Booking booking5 = fixture.booking("BK-REPO-SV-05", LocalDateTime.of(2030, 3, 22, 8, 0));
        onSite(booking5, SurveyStatus.ASSIGNED, DAY.plusDays(10), morning, SurveyDbFixture.HUNG);
        entityManager.clear();

        assertThat(bookingSurveyRepository.findByStaffAndDateRange(hung, DAY, DAY.plusDays(1), EnumSet.allOf(SurveyStatus.class)))
                .extracting(BookingSurvey::getId)
                .containsExactly(morningFirstDay.getId(), afternoonFirstDay.getId(), laterDay.getId());
        assertThat(bookingSurveyRepository.findByStaffAndDateRange(hung, DAY, DAY.plusDays(1), EnumSet.of(SurveyStatus.ASSIGNED)))
                .extracting(BookingSurvey::getId)
                .containsExactly(afternoonFirstDay.getId(), laterDay.getId());
    }

    @Test
    @DisplayName("findFirstByBookingIdAndStatusIn / findTopByBookingIdOrderByCreatedAtDesc / findByIdForUpdate")
    void testLatestAndActiveAndLock() {
        BookingSurvey old = onSite(booking1, SurveyStatus.CANCELLED, DAY, morning, SurveyDbFixture.HUNG);
        jdbc.update("UPDATE booking_surveys SET created_at = created_at - interval '1 day' WHERE id = ?", old.getId());
        BookingSurvey current = fixture.survey(booking1, SurveyMethod.PHOTO, SurveyStatus.PENDING, null, null, null);
        entityManager.clear();

        assertThat(bookingSurveyRepository.findFirstByBookingIdAndStatusIn(booking1.getId(), SurveyStatus.ACTIVE))
                .map(BookingSurvey::getId).contains(current.getId());
        assertThat(bookingSurveyRepository.findTopByBookingIdOrderByCreatedAtDesc(booking1.getId()))
                .map(BookingSurvey::getId).contains(current.getId());
        assertThat(bookingSurveyRepository.findByIdForUpdate(old.getId()))
                .map(BookingSurvey::getStatus).contains(SurveyStatus.CANCELLED);
        assertThat(bookingSurveyRepository.findFirstByBookingIdAndStatusIn(booking2.getId(), SurveyStatus.ACTIVE)).isEmpty();
    }

    @Test
    @DisplayName("BookingSurveySpecification: lọc theo người + mã đơn + khoảng ngày, phân trang (query lấy dữ liệu và query đếm)")
    void testSpecificationFilterAndPaging() {
        onSite(booking1, SurveyStatus.ASSIGNED, DAY, morning, SurveyDbFixture.HUNG);
        onSite(booking2, SurveyStatus.ASSIGNED, DAY, afternoon, SurveyDbFixture.HUNG);
        Booking booking3 = fixture.booking("BK-REPO-SV-03", LocalDateTime.of(2030, 3, 22, 8, 0));
        onSite(booking3, SurveyStatus.ASSIGNED, DAY, morning, SurveyDbFixture.THINH);
        entityManager.clear();

        SurveyFilterRequest filter = SurveyFilterRequest.builder()
                .staffId(hung).bookingCode("bk-repo-sv").dateFrom(DAY).dateTo(DAY).build();
        Page<BookingSurvey> firstPage = bookingSurveyRepository.findAll(BookingSurveySpecification.filterSurveys(filter),
                PageRequest.of(0, 1, Sort.by("id")));

        assertThat(firstPage.getTotalElements()).isEqualTo(2);
        assertThat(firstPage.getContent()).singleElement()
                .satisfies(s -> assertThat(s.getBooking().getBookingCode()).isEqualTo("BK-REPO-SV-01"));
    }
}
