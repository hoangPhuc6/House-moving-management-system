package com.example.house_moving_service.modules.payroll.entity;

import com.example.house_moving_service.modules.identity.entity.Staff;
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
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Mức lương của một nhân viên, áp dụng từ effective_month (luôn là ngày 1) tới khi có dòng mới hơn. Tháng tính lương
 * dùng dòng mới nhất không sau tháng đó.
 */
@Entity
@Table(name = "staff_salary_configs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StaffSalaryConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "staff_id", nullable = false, updatable = false)
    private Staff staff;

    @Column(name = "effective_month", nullable = false, updatable = false)
    private LocalDate effectiveMonth;

    @Column(name = "base_salary", nullable = false, precision = 12, scale = 2)
    private BigDecimal baseSalary;

    // Phần công đã gồm trong lương cơ bản
    @Column(name = "included_trip_pay", nullable = false, precision = 12, scale = 2)
    private BigDecimal includedTripPay;

    // Tiền công mỗi giờ làm, chung cho tài xế và bốc xếp
    @Column(name = "hourly_rate", nullable = false, precision = 12, scale = 2)
    private BigDecimal hourlyRate;

    // Cộng thêm mỗi chuyến lái xe, không tính vào mức đã gồm
    @Column(name = "driver_trip_allowance", nullable = false, precision = 12, scale = 2)
    private BigDecimal driverTripAllowance;

    // users.id của Admin nhập; null = mức khởi tạo từ migration
    @Column(name = "created_by")
    private Long createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
