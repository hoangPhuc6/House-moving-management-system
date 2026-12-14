package com.example.house_moving_service.modules.quotation.service;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingRoute;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.HouseType;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.quotation.dto.request.CreateQuoteRequest;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.quotation.scheduler.QuotationExpiryJob;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Luồng trọn gói trên PostgreSQL thật: gửi báo giá → đơn SURVEYED_PENDING_CONFIRM → khách chấp nhận ghi final_amount;
 * job hết hạn chuyển đơn chưa cọc sang EXPIRED. Phần khảo sát (M4) được mock: lần khảo sát mới nhất đã xong.
 */
@SpringBootTest
class FullPackageQuoteIntegrationTest {

    @MockitoBean private SurveyCompletionChecker surveyCompletionChecker;
    @MockitoBean private SurveyQuoteGateway surveyQuoteGateway;

    @Autowired private QuoteService quoteService;
    @Autowired private QuotationExpiryJob quotationExpiryJob;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingRouteRepository bookingRouteRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate transactionTemplate;

    private final List<Integer> createdBookings = new ArrayList<>();
    private Long ownerId;
    private Long staffUserId;

    @BeforeEach
    void setUp() {
        when(surveyCompletionChecker.isLatestSurveyCompleted(any())).thenReturn(true);
        when(surveyQuoteGateway.isLatestSurveyor(any(), any())).thenReturn(true);
        // Không có lần khảo sát thật: báo giá không gắn survey_id
        when(surveyQuoteGateway.submitLatestSurvey(any(), any())).thenReturn(null);
        Long customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        // Khóa của khách trên đơn (bookings.customer_id), cùng giá trị phần đặt đơn dùng để kiểm chủ đơn
        ownerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
        staffUserId = jdbc.queryForObject("""
                SELECT ur.user_id FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                WHERE r.code = 'STAFF' ORDER BY ur.user_id LIMIT 1""", Long.class);
    }

    @AfterEach
    void cleanUp() {
        for (Integer id : createdBookings) {
            jdbc.update("DELETE FROM quotation_items WHERE quotation_id IN (SELECT id FROM quotations WHERE booking_id = ?)", id);
            jdbc.update("DELETE FROM quotations WHERE booking_id = ?", id);
            jdbc.update("DELETE FROM booking_audit_logs WHERE booking_id = ?", id);
            jdbc.update("DELETE FROM booking_routes WHERE booking_id = ?", id);
            jdbc.update("DELETE FROM bookings WHERE id = ?", id);
        }
    }

    private Integer newFullPackageBooking() {
        Integer id = transactionTemplate.execute(status -> {
            Booking booking = bookingRepository.save(Booking.builder()
                    .bookingCode("BK-M5FP-" + System.nanoTime() % 1_000_000)
                    .customer(entityManager.getReference(Customer.class, ownerId))
                    .serviceMode(ServiceMode.FULL_PACKAGE)
                    .status(BookingStatus.NEW_PENDING_SURVEY)
                    .desiredStartAt(LocalDateTime.of(2030, 3, 1, 8, 0))
                    .contactName("Anh Hùng")
                    .contactPhone("0901234567")
                    .build());
            bookingRouteRepository.save(BookingRoute.builder()
                    .booking(booking)
                    .pickupProvince("TP. Hồ Chí Minh").pickupWard("Phường Sài Gòn").pickupStreet("123 Lê Lợi")
                    .pickupAddress("123 Lê Lợi, Phường Sài Gòn, TP. Hồ Chí Minh")
                    .pickupHouseType(HouseType.GROUND_FLOOR)
                    .dropoffProvince("TP. Hồ Chí Minh").dropoffWard("Phường Bàn Cờ").dropoffStreet("456 CMT8")
                    .dropoffAddress("456 CMT8, Phường Bàn Cờ, TP. Hồ Chí Minh")
                    .dropoffHouseType(HouseType.APARTMENT).dropoffFloor(5)
                    .estimatedDistanceKm(new BigDecimal("14.30"))
                    .depotToPickupKm(new BigDecimal("6.20"))
                    .depotToDropoffKm(new BigDecimal("12.60"))
                    .build());
            return booking.getId();
        });
        createdBookings.add(id);
        return id;
    }

    private CreateQuoteRequest request() {
        Integer vehicleTypeId = jdbc.queryForObject("SELECT id FROM vehicle_types WHERE capacity_tons = 2.00", Integer.class);
        Integer packing = jdbc.queryForObject("""
                SELECT s.id FROM services s JOIN service_types t ON t.id = s.service_type_id
                WHERE t.code = 'PACKING' ORDER BY s.id LIMIT 1""", Integer.class);
        return CreateQuoteRequest.builder()
                .vehicles(List.of(new CreateQuoteRequest.VehicleLine(vehicleTypeId, 1)))
                .workers(3)
                .estimatedHours(new BigDecimal("5"))
                .floorsFrom(0).floorsTo(5)
                .materials(List.of(new CreateQuoteRequest.ServiceLine(packing, new BigDecimal("10"), null)))
                .note("Ghi chú cho khách")
                .build();
    }

    private String bookingStatus(Integer bookingId) {
        return jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, bookingId);
    }

    @Test
    @DisplayName("Gửi → SURVEYED_PENDING_CONFIRM, nhật ký QUOTE_SENT; báo giá lại → bản cũ SUPERSEDED; khách chấp nhận → final_amount")
    void sendRequoteAccept() {
        Integer bookingId = newFullPackageBooking();

        QuotationResponse v1 = quoteService.createQuote(bookingId, request(), staffUserId);
        assertThat(v1.getStatus()).isEqualTo(QuotationStatus.SENT);
        assertThat(v1.getBasis().distanceKm()).isEqualByComparingTo("14");
        assertThat(v1.getDepositRequired()).isPositive();
        assertThat(v1.getCreatedByName()).isNotBlank();
        assertThat(bookingStatus(bookingId)).isEqualTo("SURVEYED_PENDING_CONFIRM");

        QuotationResponse v2 = quoteService.createQuote(bookingId, request(), staffUserId);
        assertThat(v2.getVersion()).isEqualTo(2);
        assertThat(quoteService.getQuotation(bookingId, v1.getId()).getStatus()).isEqualTo(QuotationStatus.SUPERSEDED);

        QuotationResponse accepted = quoteService.acceptQuotation(bookingId, v2.getId(), ownerId);
        assertThat(accepted.getStatus()).isEqualTo(QuotationStatus.ACCEPTED);
        assertThat(jdbc.queryForObject("SELECT final_amount FROM bookings WHERE id = ?", BigDecimal.class, bookingId))
                .isEqualByComparingTo(v2.getFinalAmount());
        assertThat(bookingStatus(bookingId)).isEqualTo("SURVEYED_PENDING_CONFIRM");
        assertThat(jdbc.queryForList("SELECT action FROM booking_audit_logs WHERE booking_id = ? ORDER BY id",
                String.class, bookingId))
                .contains("QUOTE_SENT", "FINAL_AMOUNT_SET", "QUOTE_ACCEPTED");
    }

    @Test
    @DisplayName("Job: đơn chưa cọc có bản SENT quá hạn → báo giá EXPIRED, đơn EXPIRED; chạy lại không đổi gì")
    void expiryJob_ExpiresPendingBooking() {
        Integer bookingId = newFullPackageBooking();
        QuotationResponse v1 = quoteService.createQuote(bookingId, request(), staffUserId);
        jdbc.update("UPDATE quotations SET valid_until = now() - interval '1 hour' WHERE id = ?", v1.getId());

        quotationExpiryJob.expireOverdueQuotations();
        quotationExpiryJob.expireOverdueQuotations();

        assertThat(jdbc.queryForObject("SELECT status FROM quotations WHERE id = ?", String.class, v1.getId()))
                .isEqualTo("EXPIRED");
        assertThat(bookingStatus(bookingId)).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM booking_audit_logs WHERE booking_id = ? AND action = 'QUOTE_EXPIRED'",
                Integer.class, bookingId)).isEqualTo(1);
    }

    @Test
    @DisplayName("Job: khách từ chối, nhân viên không lập lại, quá hạn → đơn EXPIRED, báo giá giữ REJECTED")
    void expiryJob_RejectedNotRequoted_ExpiresBooking() {
        Integer bookingId = newFullPackageBooking();
        QuotationResponse v1 = quoteService.createQuote(bookingId, request(), staffUserId);
        quoteService.rejectQuotation(bookingId, v1.getId(), null, ownerId);
        jdbc.update("UPDATE quotations SET valid_until = now() - interval '1 hour' WHERE id = ?", v1.getId());

        quotationExpiryJob.expireOverdueQuotations();

        assertThat(jdbc.queryForObject("SELECT status FROM quotations WHERE id = ?", String.class, v1.getId()))
                .isEqualTo("REJECTED");
        assertThat(bookingStatus(bookingId)).isEqualTo("EXPIRED");
    }
}
