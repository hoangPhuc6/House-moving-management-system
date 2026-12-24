package com.example.house_moving_service.modules.payroll.entity;

import com.example.house_moving_service.modules.scheduling.enums.StaffAssignmentRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
import java.time.LocalDateTime;

/** Công một chuyến trong bảng lương. manual = Admin đã sửa giờ hoặc phụ cấp bằng tay, tính lại không ghi đè. */
@Entity
@Table(name = "payroll_trips")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PayrollTrip {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payroll_id", nullable = false, updatable = false)
    private Payroll payroll;

    @Column(name = "moving_schedule_id", nullable = false, updatable = false)
    private Integer movingScheduleId;

    @Column(name = "booking_code", nullable = false, length = 50)
    private String bookingCode;

    @Column(name = "handed_over_at", nullable = false)
    private LocalDateTime handedOverAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 50)
    private StaffAssignmentRole role;

    // Bị thay sau khi chuyến đã bắt đầu: giờ để trống tới khi Admin nhập
    @Column(name = "replaced_mid_trip", nullable = false)
    private boolean replacedMidTrip;

    // Giờ tính công; null = chưa có giờ, Admin phải nhập
    @Column(name = "hours", precision = 5, scale = 1)
    private BigDecimal hours;

    // Giờ × đơn giá giờ
    @Builder.Default
    @Column(name = "trip_pay", nullable = false, precision = 12, scale = 2)
    private BigDecimal tripPay = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "driver_allowance", nullable = false, precision = 12, scale = 2)
    private BigDecimal driverAllowance = BigDecimal.ZERO;

    @Column(name = "is_manual", nullable = false)
    private boolean manual;

    @Column(name = "note", length = 500)
    private String note;

    /** Còn chờ Admin nhập giờ. */
    public boolean needsReview() {
        return hours == null;
    }
}
