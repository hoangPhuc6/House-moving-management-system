package com.example.house_moving_service.modules.quotation.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.request.ReviewBookingRequest;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingRoute;
import com.example.house_moving_service.modules.booking.entity.BookingService;
import com.example.house_moving_service.modules.booking.entity.BookingVehicle;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.HouseType;
import com.example.house_moving_service.modules.booking.enums.ReviewDecision;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.booking.repository.BookingServiceRepository;
import com.example.house_moving_service.modules.booking.repository.BookingVehicleRepository;
import com.example.house_moving_service.modules.booking.service.BookingManagementService;
import com.example.house_moving_service.modules.catalog.entity.Service;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.TruckOnlyOrder;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.service.TruckOnlyEstimateService;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Điều phối duyệt đơn thuê xe → phần báo giá lập báo giá hệ thống trong cùng transaction (PostgreSQL thật).
 * Không dùng @Transactional ở test để kiểm được rollback thật; dữ liệu tạo ra được xóa ở @AfterEach.
 */
@SpringBootTest
class TruckOnlySystemQuoteIntegrationTest {

    @Autowired private BookingManagementService bookingManagementService;
    @Autowired private QuoteService quoteService;
    @Autowired private TruckOnlyEstimateService truckOnlyEstimateService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingRouteRepository bookingRouteRepository;
    @Autowired private BookingVehicleRepository bookingVehicleRepository;
    @Autowired private BookingServiceRepository bookingServiceRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate transactionTemplate;

    private final List<Integer> createdBookings = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (Integer id : createdBookings) {
            jdbc.update("DELETE FROM quotation_items WHERE quotation_id IN (SELECT id FROM quotations WHERE booking_id = ?)", id);
            jdbc.update("DELETE FROM quotations WHERE booking_id = ?", id);
            jdbc.update("DELETE FROM booking_audit_logs WHERE booking_id = ?", id);
            jdbc.update("DELETE FROM booking_services WHERE booking_id = ?", id);
            jdbc.update("DELETE FROM booking_vehicles WHERE booking_id = ?", id);
            jdbc.update("DELETE FROM booking_routes WHERE booking_id = ?", id);
            jdbc.update("DELETE FROM bookings WHERE id = ?", id);
        }
    }

    private Long adminUserId() {
        return jdbc.queryForObject("""
                SELECT ur.user_id FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                WHERE r.code = 'ADMIN' ORDER BY ur.user_id LIMIT 1""", Long.class);
    }

    /** Đơn thuê xe chờ duyệt: 1 xe 2 tấn, 2 người bốc vác, 10 thùng vừa, thuê theo số giờ cho trước. */
    private Integer pendingTruckOnly(BigDecimal rentalHours) {
        Integer id = transactionTemplate.execute(status -> {
            Long customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
            Long customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Long.class, customerUserId);
            Booking booking = bookingRepository.save(Booking.builder()
                    .bookingCode("BK-M5IT-" + System.nanoTime() % 1_000_000)
                    .customer(entityManager.getReference(Customer.class, customerId))
                    .serviceMode(ServiceMode.TRUCK_ONLY)
                    .status(BookingStatus.PENDING_REVIEW)
                    .rentalHours(rentalHours)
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
            bookingVehicleRepository.save(BookingVehicle.builder()
                    .booking(booking)
                    .vehicleType(entityManager.getReference(VehicleType.class, vehicleTypeId()))
                    .quantity(1)
                    .build());
            bookingServiceRepository.save(BookingService.builder()
                    .booking(booking).service(entityManager.getReference(Service.class, serviceId("LABOR"))).quantity(2).build());
            bookingServiceRepository.save(BookingService.builder()
                    .booking(booking).service(entityManager.getReference(Service.class, packingServiceId())).quantity(10).build());
            return booking.getId();
        });
        createdBookings.add(id);
        return id;
    }

    @Test
    @DisplayName("Duyệt đơn thuê xe → 1 báo giá SENT do hệ thống lập (created_by null), giá = giá tính lúc đặt")
    void approve_CreatesSystemQuote_SamePriceAsBooking() {
        Integer bookingId = pendingTruckOnly(new BigDecimal("4"));

        bookingManagementService.reviewTruckOnlyBooking(bookingId,
                ReviewBookingRequest.builder().decision(ReviewDecision.APPROVE).build(), adminUserId());

        List<QuotationResponse> quotations = quoteService.getQuotations(bookingId);
        assertThat(quotations).singleElement().satisfies(q -> {
            assertThat(q.getStatus()).isEqualTo(QuotationStatus.SENT);
            assertThat(q.getVersion()).isEqualTo(1);
            assertThat(q.getCreatedById()).isNull();
            assertThat(q.getSurveyId()).isNull();
            assertThat(q.getValidUntil()).isNotNull();
            assertThat(q.getEstimatedHours()).isEqualByComparingTo("4");
        });

        // Cùng dữ liệu khách đặt → cùng giá khách đã xem lúc đặt
        PricingResult atBooking = truckOnlyEstimateService.price(TruckOnlyOrder.builder()
                .vehicles(List.of(new VehicleItem(vehicleTypeId(), 1)))
                .workers(2)
                .rentalHours(new BigDecimal("4"))
                .floorsFrom(0)
                .floorsTo(5)
                .materials(List.of(new ServiceItem(packingServiceId(), BigDecimal.TEN)))
                .build(), RouteDistances.builder()
                .distanceKm(new BigDecimal("14.30"))
                .depotToPickupKm(new BigDecimal("6.20"))
                .depotToDropoffKm(new BigDecimal("12.60"))
                .build());
        QuotationResponse quote = quotations.get(0);
        assertThat(quote.getFinalAmount()).isEqualByComparingTo(atBooking.finalAmount());
        assertThat(quote.getDepositRequired()).isEqualByComparingTo(atBooking.depositRequired());
        assertThat(quote.getItems()).hasSize(atBooking.lines().size());

        assertThat(jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, bookingId))
                .isEqualTo("SURVEYED_PENDING_CONFIRM");
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM booking_audit_logs WHERE booking_id = ? AND action = 'QUOTE_SENT' AND actor_user_id IS NULL",
                Integer.class, bookingId)).isEqualTo(1);
    }

    @Test
    @DisplayName("Lỗi tính giá (giờ thuê sai bước 0,5) → thao tác duyệt rollback: đơn vẫn PENDING_REVIEW, không có báo giá")
    void approve_PricingError_RollsBackReview() {
        Integer bookingId = pendingTruckOnly(new BigDecimal("4.3"));

        assertThatThrownBy(() -> bookingManagementService.reviewTruckOnlyBooking(bookingId,
                ReviewBookingRequest.builder().decision(ReviewDecision.APPROVE).build(), adminUserId()))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_PRICE_RENTAL_HOURS_INVALID);

        assertThat(jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, bookingId))
                .isEqualTo("PENDING_REVIEW");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM quotations WHERE booking_id = ?", Integer.class, bookingId))
                .isZero();
    }

    private Integer vehicleTypeId() {
        return jdbc.queryForObject("SELECT id FROM vehicle_types WHERE capacity_tons = 2.00", Integer.class);
    }

    private Integer serviceId(String code) {
        return jdbc.queryForObject("SELECT id FROM services WHERE code = ?", Integer.class, code);
    }

    private Integer packingServiceId() {
        return jdbc.queryForObject("""
                SELECT s.id FROM services s JOIN service_types t ON t.id = s.service_type_id
                WHERE t.code = 'PACKING' ORDER BY s.id LIMIT 1""", Integer.class);
    }
}
