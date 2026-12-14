package com.example.house_moving_service.modules.scheduling.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Một bậc giá theo km của một loại xe, dùng để tính tiền xe.
 * Phần bảng giá (thuộc nhóm tính giá) quản lý bảng này, phần quản lý xe không cần đọc hay sửa.
 *
 * <p>Tiền 1 xe = max(tổng (số km rơi vào từng bậc × pricePerKm), minFare của loại xe).
 * Các bậc của một loại xe nối liền nhau: bậc đầu từ 0, bậc sau bắt đầu ở toKm của bậc trước,
 * chỉ bậc cuối có toKm = null (nghĩa là "trở lên").
 */
@Entity
@Table(name = "vehicle_price_tiers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VehiclePriceTier {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_type_id", nullable = false)
    private VehicleType vehicleType;

    @Column(name = "from_km", nullable = false, precision = 10, scale = 2)
    private BigDecimal fromKm;

    // null = bậc cuối, tính từ fromKm trở lên
    @Column(name = "to_km", precision = 10, scale = 2)
    private BigDecimal toKm;

    @Column(name = "price_per_km", nullable = false, precision = 12, scale = 2)
    private BigDecimal pricePerKm;
}
