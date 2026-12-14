package com.example.house_moving_service.modules.booking.repository;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingRoute;
import com.example.house_moving_service.modules.booking.enums.HouseType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lộ trình khớp bảng booking_routes của schema mới. Đơn tạo bằng SQL theo schema mới
 * (entity Booking còn chuyển sau), lộ trình lưu và đọc qua repository.
 */
@SpringBootTest
@Transactional
class BookingRouteRepositoryTest {

    @Autowired
    private BookingRouteRepository bookingRouteRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private Integer insertBooking() {
        Integer customerId = jdbc.queryForObject("SELECT MIN(id) FROM customers", Integer.class);
        return jdbc.queryForObject("""
                INSERT INTO bookings (booking_code, customer_id, service_mode, status, desired_start_at, created_at)
                VALUES ('BK-TEST-ROUTE', ?, 'FULL_PACKAGE', 'NEW_PENDING_SURVEY', now() + interval '3 day', now())
                RETURNING id""", Integer.class, customerId);
    }

    @Test
    @DisplayName("Lưu lộ trình đủ cột mới (tỉnh / phường / đường, loại nhà, tầng, km từ bãi, ngoài vùng) và đọc lại đúng")
    void saveAndRead() {
        Integer bookingId = insertBooking();
        BookingRoute route = BookingRoute.builder()
                .booking(entityManager.getReference(Booking.class, bookingId))
                .pickupProvince("TP. Hồ Chí Minh").pickupWard("Phường Xuân Hòa").pickupStreet("45 Trần Quốc Thảo")
                .pickupAddress("45 Trần Quốc Thảo, Phường Xuân Hòa, TP. Hồ Chí Minh")
                .pickupLat(new BigDecimal("10.7835000")).pickupLng(new BigDecimal("106.6880000"))
                .pickupHouseType(HouseType.GROUND_FLOOR).pickupFloor(2).pickupNote("Xe tải đỗ được trước cửa")
                .dropoffProvince("TP. Hồ Chí Minh").dropoffWard("Phường Thủ Đức").dropoffStreet("18 Đường số 7")
                .dropoffAddress("18 Đường số 7, Phường Thủ Đức, TP. Hồ Chí Minh")
                .dropoffHouseType(HouseType.APARTMENT).dropoffFloor(12)
                .estimatedDistanceKm(new BigDecimal("14.30"))
                .depotToPickupKm(new BigDecimal("6.10")).depotToDropoffKm(new BigDecimal("24.00"))
                .outOfServiceArea(true)
                .build();
        bookingRouteRepository.saveAndFlush(route);
        entityManager.clear();

        BookingRoute saved = bookingRouteRepository.findByBookingId(bookingId).orElseThrow();
        assertThat(saved.getPickupProvince()).isEqualTo("TP. Hồ Chí Minh");
        assertThat(saved.getPickupWard()).isEqualTo("Phường Xuân Hòa");
        assertThat(saved.getPickupStreet()).isEqualTo("45 Trần Quốc Thảo");
        assertThat(saved.getPickupHouseType()).isEqualTo(HouseType.GROUND_FLOOR);
        assertThat(saved.getPickupFloor()).isEqualTo(2);
        assertThat(saved.getDropoffHouseType()).isEqualTo(HouseType.APARTMENT);
        assertThat(saved.getDropoffFloor()).isEqualTo(12);
        assertThat(saved.getDropoffLat()).isNull();
        assertThat(saved.getEstimatedDistanceKm()).isEqualByComparingTo("14.3");
        assertThat(saved.getDepotToPickupKm()).isEqualByComparingTo("6.1");
        assertThat(saved.getDepotToDropoffKm()).isEqualByComparingTo("24");
        assertThat(saved.isOutOfServiceArea()).isTrue();

        // Loại nhà lưu dạng chuỗi tên enum như schema
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT pickup_house_type, dropoff_house_type FROM booking_routes WHERE booking_id = ?", bookingId);
        assertThat(row.get("pickup_house_type")).isEqualTo("GROUND_FLOOR");
        assertThat(row.get("dropoff_house_type")).isEqualTo("APARTMENT");
    }

    @Test
    @DisplayName("Không khai tầng thì tầng = 0; mặc định không ngoài vùng")
    void defaults() {
        Integer bookingId = insertBooking();
        bookingRouteRepository.saveAndFlush(BookingRoute.builder()
                .booking(entityManager.getReference(Booking.class, bookingId))
                .pickupProvince("TP. Hồ Chí Minh").pickupWard("Phường Bến Thành").pickupStreet("1 Lê Lợi")
                .pickupAddress("1 Lê Lợi, Phường Bến Thành, TP. Hồ Chí Minh").pickupHouseType(HouseType.DEEP_ALLEY)
                .dropoffProvince("TP. Hồ Chí Minh").dropoffWard("Phường Tân Định").dropoffStreet("2 Hai Bà Trưng")
                .dropoffAddress("2 Hai Bà Trưng, Phường Tân Định, TP. Hồ Chí Minh").dropoffHouseType(HouseType.GROUND_FLOOR)
                .build());
        entityManager.clear();

        BookingRoute saved = bookingRouteRepository.findByBookingId(bookingId).orElseThrow();
        assertThat(saved.getPickupFloor()).isZero();
        assertThat(saved.getDropoffFloor()).isZero();
        assertThat(saved.isOutOfServiceArea()).isFalse();
        assertThat(saved.getPickupHouseType()).isEqualTo(HouseType.DEEP_ALLEY);
    }
}
