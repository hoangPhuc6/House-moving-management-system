package com.example.house_moving_service.modules.booking.repository;

import com.example.house_moving_service.modules.booking.entity.BookingVehicle;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BookingVehicleRepository extends JpaRepository<BookingVehicle, Integer> {

    // Kèm loại xe để đọc tên, sức chở mà không phải truy vấn thêm
    @EntityGraph(attributePaths = {"vehicleType"})
    List<BookingVehicle> findAllByBookingIdOrderByIdAsc(Integer bookingId);
}
