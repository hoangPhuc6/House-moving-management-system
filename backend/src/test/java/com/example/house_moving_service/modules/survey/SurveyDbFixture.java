package com.example.house_moving_service.modules.survey;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingRoute;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.HouseType;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import jakarta.persistence.EntityManager;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Dữ liệu test khảo sát trên seed mới (V2__seed.sql): khách lan.nguyen; người khảo sát hung.tv (NV-014),
 * thinh.nd (NV-015), khoi.pm (NV-016) đều STAFF có hồ sơ staff; Điều phối chau.lm; Admin trang.pt.
 * Đơn tạo kèm lộ trình (màn chi tiết khảo sát đọc lộ trình). Không tự commit: dữ liệu theo transaction của test.
 */
public final class SurveyDbFixture {

    public static final String CUSTOMER_EMAIL = "lan.nguyen@gmail.com";
    public static final String HUNG = "hung.tv@moveflow.vn";
    public static final String THINH = "thinh.nd@moveflow.vn";
    public static final String COORDINATOR = "chau.lm@moveflow.vn";

    private final JdbcTemplate jdbc;
    private final EntityManager entityManager;
    private final BookingRepository bookingRepository;
    private final BookingRouteRepository bookingRouteRepository;
    private final BookingSurveyRepository bookingSurveyRepository;

    public SurveyDbFixture(JdbcTemplate jdbc, EntityManager entityManager, BookingRepository bookingRepository,
                           BookingRouteRepository bookingRouteRepository, BookingSurveyRepository bookingSurveyRepository) {
        this.jdbc = jdbc;
        this.entityManager = entityManager;
        this.bookingRepository = bookingRepository;
        this.bookingRouteRepository = bookingRouteRepository;
        this.bookingSurveyRepository = bookingSurveyRepository;
    }

    public Long userId(String email) {
        return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
    }

    /** Đơn trọn gói của lan.nguyen, kèm lộ trình, đang chờ khảo sát. */
    public Booking booking(String code, LocalDateTime desiredStartAt) {
        return booking(code, desiredStartAt, BookingStatus.NEW_PENDING_SURVEY);
    }

    public Booking booking(String code, LocalDateTime desiredStartAt, BookingStatus status) {
        Long customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, userId(CUSTOMER_EMAIL));
        Booking booking = bookingRepository.saveAndFlush(Booking.builder()
                .bookingCode(code)
                .customer(entityManager.getReference(Customer.class, customerId))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .status(status)
                .desiredStartAt(desiredStartAt)
                .contactName("Chị Lan")
                .contactPhone("0912345678")
                .build());
        bookingRouteRepository.saveAndFlush(BookingRoute.builder()
                .booking(booking)
                .pickupProvince("TP. Hồ Chí Minh").pickupWard("Phường Sài Gòn").pickupStreet("123 Lê Lợi")
                .pickupAddress("123 Lê Lợi, Phường Sài Gòn, TP. Hồ Chí Minh")
                .pickupHouseType(HouseType.GROUND_FLOOR)
                .dropoffProvince("TP. Hồ Chí Minh").dropoffWard("Phường Bàn Cờ").dropoffStreet("456 CMT8")
                .dropoffAddress("456 CMT8, Phường Bàn Cờ, TP. Hồ Chí Minh")
                .dropoffHouseType(HouseType.APARTMENT).dropoffFloor(5)
                .depotToPickupKm(new java.math.BigDecimal("5"))
                .build());
        return booking;
    }

    /** Lần khảo sát; surveyorEmail null = chưa phân người. */
    public BookingSurvey survey(Booking booking, SurveyMethod method, SurveyStatus status, LocalDate date,
                                SurveyTimeSlot slot, String surveyorEmail) {
        BookingSurvey survey = BookingSurvey.builder()
                .booking(booking).surveyMethod(method).status(status).surveyDate(date).timeSlot(slot).build();
        if (surveyorEmail != null) {
            Long userId = userId(surveyorEmail);
            BookingSurveyRepository.SurveyorView surveyor = bookingSurveyRepository.findSurveyorByUserId(userId).orElseThrow();
            survey.assignSurveyor(surveyor.getStaffId(), userId, surveyor.getFullName(), surveyor.getStaffCode());
            survey.setAssignedAt(LocalDateTime.now());
        }
        return bookingSurveyRepository.saveAndFlush(survey);
    }
}
