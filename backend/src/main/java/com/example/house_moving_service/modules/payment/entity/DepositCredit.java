package com.example.house_moving_service.modules.payment.entity;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.payment.enums.DepositCreditStatus;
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
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Khoản cọc bảo lưu của khách, trừ vào cọc của đơn sau (dùng một lần, hạn 3 tháng). */
@Entity
@Table(name = "deposit_credits")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DepositCredit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    // Đơn bị hủy mà khoản cọc này từ đó ra
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_booking_id", nullable = false)
    private Booking sourceBooking;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private DepositCreditStatus status = DepositCreditStatus.ACTIVE;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    // Đơn khách đang chọn dùng khoản này; chỉ trừ thật khi đơn đủ cọc nên đổi sang đơn khác lúc nào cũng được
    @Column(name = "reserved_booking_id")
    private Integer reservedBookingId;

    @Column(name = "used_booking_id")
    private Integer usedBookingId;

    @Column(name = "used_at")
    private LocalDateTime usedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
