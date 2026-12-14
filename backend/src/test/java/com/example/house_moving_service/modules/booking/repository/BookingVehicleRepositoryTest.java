package com.example.house_moving_service.modules.booking.repository;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingVehicle;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Xe khách chọn cho đơn chỉ thuê xe, khớp bảng booking_vehicles. Đơn tạo bằng SQL theo schema mới,
 * loại xe lấy từ dữ liệu mẫu (1,25 tấn và 5 tấn).
 */
@SpringBootTest
@Transactional
class BookingVehicleRepositoryTest {

    @Autowired
    private BookingVehicleRepository bookingVehicleRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private Integer insertTruckOnlyBooking() {
        Integer customerId = jdbc.queryForObject("SELECT MIN(id) FROM customers", Integer.class);
        return jdbc.queryForObject("""
                INSERT INTO bookings (booking_code, customer_id, service_mode, status, desired_start_at, rental_hours, created_at)
                VALUES ('BK-TEST-VEHICLE', ?, 'TRUCK_ONLY', 'PENDING_REVIEW', now() + interval '2 day', 4, now())
                RETURNING id""", Integer.class, customerId);
    }

    private Integer vehicleTypeId(String tons) {
        return jdbc.queryForObject("SELECT id FROM vehicle_types WHERE capacity_tons = ?", Integer.class, new BigDecimal(tons));
    }

    private BookingVehicle vehicle(Integer bookingId, Integer vehicleTypeId, int quantity) {
        return BookingVehicle.builder()
                .booking(entityManager.getReference(Booking.class, bookingId))
                .vehicleType(entityManager.getReference(VehicleType.class, vehicleTypeId))
                .quantity(quantity)
                .build();
    }

    @Test
    @DisplayName("Đơn thuê 1 xe 5 tấn + 1 xe 1,25 tấn: lưu 2 dòng, đọc lại kèm loại xe theo thứ tự lưu")
    void saveTwoVehicleTypes() {
        Integer bookingId = insertTruckOnlyBooking();
        bookingVehicleRepository.saveAndFlush(vehicle(bookingId, vehicleTypeId("5.00"), 1));
        bookingVehicleRepository.saveAndFlush(vehicle(bookingId, vehicleTypeId("1.25"), 1));
        entityManager.clear();

        List<BookingVehicle> saved = bookingVehicleRepository.findAllByBookingIdOrderByIdAsc(bookingId);
        assertThat(saved).hasSize(2);
        assertThat(saved.get(0).getVehicleType().getName()).isEqualTo("Xe tải 5 tấn");
        assertThat(saved.get(0).getVehicleType().getMaxWorkers()).isEqualTo(6);
        assertThat(saved.get(1).getVehicleType().getName()).isEqualTo("Xe tải 1.25 tấn");
        assertThat(saved).allSatisfy(v -> assertThat(v.getQuantity()).isEqualTo(1));
    }

    @Test
    @DisplayName("Không ghi số xe thì mặc định 1")
    void defaultQuantity() {
        Integer bookingId = insertTruckOnlyBooking();
        bookingVehicleRepository.saveAndFlush(BookingVehicle.builder()
                .booking(entityManager.getReference(Booking.class, bookingId))
                .vehicleType(entityManager.getReference(VehicleType.class, vehicleTypeId("2.00")))
                .build());
        entityManager.clear();

        assertThat(bookingVehicleRepository.findAllByBookingIdOrderByIdAsc(bookingId).get(0).getQuantity()).isEqualTo(1);
    }

    @Test
    @DisplayName("Cùng loại xe 2 dòng trong một đơn → lỗi (duy nhất theo đơn và loại xe), phải gộp vào số xe")
    void duplicateVehicleType() {
        Integer bookingId = insertTruckOnlyBooking();
        Integer twoTon = vehicleTypeId("2.00");
        bookingVehicleRepository.saveAndFlush(vehicle(bookingId, twoTon, 1));

        assertThatThrownBy(() -> bookingVehicleRepository.saveAndFlush(vehicle(bookingId, twoTon, 2)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
