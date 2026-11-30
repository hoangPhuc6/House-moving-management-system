package com.example.house_moving_service.modules.booking.repository;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingService;
import com.example.house_moving_service.modules.catalog.entity.Service;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Dịch vụ khách yêu cầu lúc đặt, khớp bảng booking_services (không có giá). Đơn tạo bằng SQL theo schema mới,
 * dịch vụ lấy từ dữ liệu mẫu.
 */
@SpringBootTest
@Transactional
class BookingServiceRepositoryTest {

    @Autowired
    private BookingServiceRepository bookingServiceRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private Integer insertBooking() {
        Integer customerId = jdbc.queryForObject("SELECT MIN(id) FROM customers", Integer.class);
        return jdbc.queryForObject("""
                INSERT INTO bookings (booking_code, customer_id, service_mode, status, desired_start_at, created_at)
                VALUES ('BK-TEST-SERVICE', ?, 'FULL_PACKAGE', 'NEW_PENDING_SURVEY', now() + interval '3 day', now())
                RETURNING id""", Integer.class, customerId);
    }

    private Integer serviceId(String name) {
        return jdbc.queryForObject("SELECT id FROM services WHERE name = ?", Integer.class, name);
    }

    private BookingService requested(Integer bookingId, Integer serviceId, Integer quantity, String note) {
        return BookingService.builder()
                .booking(entityManager.getReference(Booking.class, bookingId))
                .service(entityManager.getReference(Service.class, serviceId))
                .quantity(quantity)
                .note(note)
                .build();
    }

    @Test
    @DisplayName("Lưu 2 dịch vụ khách yêu cầu (carton, tháo lắp) kèm số lượng, ghi chú; bảng không có cột giá")
    void saveRequestedServices() {
        Integer bookingId = insertBooking();
        bookingServiceRepository.saveAndFlush(requested(bookingId, serviceId("Thùng carton 60x40x40 (vừa)"), 10, null));
        bookingServiceRepository.saveAndFlush(requested(bookingId, serviceId("Tháo lắp tủ / giường"), 2, "Tủ 3 cánh + giường 1m8"));
        entityManager.clear();

        List<BookingService> saved = bookingServiceRepository.findAllByBookingId(bookingId);
        assertThat(saved).hasSize(2);
        assertThat(saved).extracting(BookingService::getQuantity).containsExactlyInAnyOrder(10, 2);
        assertThat(saved).extracting(BookingService::getNote).contains("Tủ 3 cánh + giường 1m8");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns "
                + "WHERE table_name = 'booking_services' AND column_name = 'price_applied'", Integer.class)).isZero();
    }

    @Test
    @DisplayName("Không ghi số lượng thì mặc định 1")
    void defaultQuantity() {
        Integer bookingId = insertBooking();
        bookingServiceRepository.saveAndFlush(requested(bookingId, serviceId("Tháo lắp máy lạnh"), null, null));
        entityManager.clear();

        assertThat(bookingServiceRepository.findAllByBookingId(bookingId).get(0).getQuantity()).isEqualTo(1);
    }

    @Test
    @DisplayName("Cùng một dịch vụ 2 dòng trong một đơn → lỗi (duy nhất theo đơn và dịch vụ), phải gộp số lượng")
    void duplicateService() {
        Integer bookingId = insertBooking();
        Integer carton = serviceId("Thùng carton 60x40x40 (vừa)");
        bookingServiceRepository.saveAndFlush(requested(bookingId, carton, 10, null));

        assertThatThrownBy(() -> bookingServiceRepository.saveAndFlush(requested(bookingId, carton, 5, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
