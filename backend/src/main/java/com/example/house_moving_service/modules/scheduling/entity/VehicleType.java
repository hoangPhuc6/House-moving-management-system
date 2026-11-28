package com.example.house_moving_service.modules.scheduling.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "vehicle_types")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VehicleType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "name", nullable = false, unique = true, length = 100)
    private String name;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    // Tải trọng (tấn), mỗi loại xe một tải trọng riêng
    @Column(name = "capacity_tons", nullable = false, unique = true, precision = 5, scale = 2)
    private BigDecimal capacityTons;

    // Tiền 1 xe = max(tổng tiền theo bậc km, minFare)
    @Column(name = "min_fare", nullable = false, precision = 12, scale = 2)
    private BigDecimal minFare;

    // Giá mỗi km vượt bán kính phục vụ, tính cả hai đầu (đến điểm lấy và từ điểm giao)
    @Column(name = "out_of_area_price_per_km", nullable = false, precision = 12, scale = 2)
    private BigDecimal outOfAreaPricePerKm;

    // Số người tối đa xe chở được
    @Column(name = "max_workers", nullable = false)
    private Integer maxWorkers;

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
