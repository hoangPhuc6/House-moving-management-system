package com.example.house_moving_service.modules.payroll.entity;

import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.payroll.enums.PayrollStatus;
import com.example.house_moving_service.modules.payroll.helper.PayrollCalculator;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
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
import java.util.ArrayList;
import java.util.List;

/**
 * Bảng lương một nhân viên trong một tháng. Mọi con số được lưu lại, không tính lại khi xem: đổi mức lương sau này không
 * làm đổi tháng cũ. Chỉ DRAFT mới tính lại được ({@link PayrollCalculator}).
 */
@Entity
@Table(name = "payrolls")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Payroll {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "staff_id", nullable = false, updatable = false)
    private Staff staff;

    // Ngày đầu tháng
    @Column(name = "period_month", nullable = false, updatable = false)
    private LocalDate periodMonth;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private PayrollStatus status = PayrollStatus.DRAFT;

    // Các mức chụp lại từ StaffSalaryConfig, chưa chia ngày công
    @Column(name = "base_salary", nullable = false, precision = 12, scale = 2)
    private BigDecimal baseSalary;

    @Column(name = "included_trip_pay", nullable = false, precision = 12, scale = 2)
    private BigDecimal includedTripPay;

    @Column(name = "hourly_rate", nullable = false, precision = 12, scale = 2)
    private BigDecimal hourlyRate;

    // Số ngày trong tháng trừ Chủ nhật
    @Column(name = "standard_days", nullable = false)
    private int standardDays;

    // Ngày công trước ngày vào làm
    @Column(name = "pre_hire_days", nullable = false)
    private int preHireDays;

    // Ngày nghỉ không lương, Admin nhập
    @Builder.Default
    @Column(name = "unpaid_days", nullable = false, precision = 4, scale = 1)
    private BigDecimal unpaidDays = BigDecimal.ZERO;

    // Lương cơ bản sau khi giảm theo ngày công
    @Builder.Default
    @Column(name = "base_pay", nullable = false, precision = 12, scale = 2)
    private BigDecimal basePay = BigDecimal.ZERO;

    // Mức công chuyến đã gồm, sau khi giảm theo ngày công
    @Builder.Default
    @Column(name = "included_pay", nullable = false, precision = 12, scale = 2)
    private BigDecimal includedPay = BigDecimal.ZERO;

    // Tổng công = giờ làm × đơn giá giờ
    @Builder.Default
    @Column(name = "trip_pay_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal tripPayTotal = BigDecimal.ZERO;

    // max(0, tripPayTotal − includedPay)
    @Builder.Default
    @Column(name = "trip_extra_pay", nullable = false, precision = 12, scale = 2)
    private BigDecimal tripExtraPay = BigDecimal.ZERO;

    // Phụ cấp lái xe
    @Builder.Default
    @Column(name = "driver_pay", nullable = false, precision = 12, scale = 2)
    private BigDecimal driverPay = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "bonus_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal bonusTotal = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "deduction_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal deductionTotal = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "net_pay", nullable = false, precision = 12, scale = 2)
    private BigDecimal netPay = BigDecimal.ZERO;

    @Builder.Default
    @OneToMany(mappedBy = "payroll", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("handedOverAt ASC, id ASC")
    private List<PayrollTrip> trips = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "payroll", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<PayrollAdjustment> adjustments = new ArrayList<>();

    // users.id, không nối entity User vì chỉ để đối chiếu
    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @Column(name = "paid_by")
    private Long paidBy;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** Tổng thu nhập trước khấu trừ. */
    public BigDecimal grossPay() {
        return basePay.add(tripExtraPay).add(driverPay).add(bonusTotal);
    }
}
