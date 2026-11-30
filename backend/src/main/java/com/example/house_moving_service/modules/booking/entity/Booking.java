package com.example.house_moving_service.modules.booking.entity;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.CancelMode;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.identity.entity.Customer;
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
import jakarta.persistence.OneToOne;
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
import java.util.List;

@Entity
@Table(name = "bookings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "booking_code", unique = true, length = 30)
    private String bookingCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Enumerated(EnumType.STRING)
    @Column(name = "service_mode", nullable = false, length = 50)
    private ServiceMode serviceMode;

    @Column(name = "note", columnDefinition = "text")
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private BookingStatus status;

    // Ngày + giờ khách muốn xe bắt đầu đi; giờ chạy thật nằm ở moving_schedules
    @Column(name = "desired_start_at", nullable = false)
    private LocalDateTime desiredStartAt;

    @Column(name = "contact_name", length = 255)
    private String contactName;

    @Column(name = "contact_phone", length = 20)
    private String contactPhone;

    // Đơn chỉ thuê xe: số giờ khách thuê. Đơn trọn gói để trống
    @Column(name = "rental_hours", precision = 4, scale = 1)
    private BigDecimal rentalHours;

    // Tự ghi = final_amount của báo giá ACCEPTED cuối cùng; null = chưa chốt. Tiền đền khiếu nại không trừ vào đây
    @Column(name = "final_amount", precision = 12, scale = 2)
    private BigDecimal finalAmount;

    // Cách xử lý cọc khi hủy; trống khi hủy lúc chưa cọc
    @Enumerated(EnumType.STRING)
    @Column(name = "cancel_mode", length = 50)
    private CancelMode cancelMode;

    @Column(name = "cancel_reason", columnDefinition = "text")
    private String cancelReason;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @OneToOne(mappedBy = "booking", fetch = FetchType.LAZY)
    private BookingRoute route;

    @OneToMany(mappedBy = "booking", fetch = FetchType.LAZY)
    private List<BookingItem> items;

    @OneToMany(mappedBy = "booking", fetch = FetchType.LAZY)
    private List<BookingService> services;

    // Đơn chỉ thuê xe: các xe khách tự chọn
    @OneToMany(mappedBy = "booking", fetch = FetchType.LAZY)
    private List<BookingVehicle> vehicles;

    @OneToMany(mappedBy = "booking", fetch = FetchType.LAZY)
    private List<BookingVoucher> vouchers;

    // Nhật ký hoạt động của đơn (booking_audit_logs)
    @OneToMany(mappedBy = "booking", fetch = FetchType.LAZY)
    private List<BookingAuditLog> auditLogs;

    @jakarta.persistence.PrePersist
    public void prePersist() {
        if (this.serviceMode == null) {
            this.serviceMode = ServiceMode.FULL_PACKAGE;
        }
        // Trọn gói bắt đầu chờ khảo sát; chỉ thuê xe bắt đầu chờ Điều phối duyệt
        if (this.status == null) {
            this.status = this.serviceMode == ServiceMode.TRUCK_ONLY
                    ? BookingStatus.PENDING_REVIEW
                    : BookingStatus.NEW_PENDING_SURVEY;
        }
    }
}
