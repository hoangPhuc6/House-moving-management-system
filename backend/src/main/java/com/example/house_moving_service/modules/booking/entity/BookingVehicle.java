package com.example.house_moving_service.modules.booking.entity;

import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Xe khách tự chọn cho đơn chỉ thuê xe (booking_vehicles). Khách ghép được nhiều loại xe, mỗi loại xe một dòng
 * (duy nhất theo đơn và loại xe). Tổng max_workers các xe giới hạn số người; Điều phối lấy bảng này làm điểm
 * xuất phát cho các dòng xe của báo giá.
 */
@Entity
@Table(name = "booking_vehicles",
        uniqueConstraints = @UniqueConstraint(columnNames = {"booking_id", "vehicle_type_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingVehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_type_id", nullable = false)
    private VehicleType vehicleType;

    // Số xe của loại này, mặc định 1
    @Column(name = "quantity", nullable = false)
    @Builder.Default
    private Integer quantity = 1;
}
