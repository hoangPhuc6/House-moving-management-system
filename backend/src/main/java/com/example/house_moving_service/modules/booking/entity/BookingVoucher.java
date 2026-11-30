package com.example.house_moving_service.modules.booking.entity;

import com.example.house_moving_service.modules.voucher.entity.Voucher;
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
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Voucher gắn theo đơn (bảng booking_vouchers).
 *
 * @deprecated Schema mới bỏ bảng booking_vouchers: voucher áp trên báo giá (quotations.voucher_id). Phần đặt
 * đơn không còn đọc / ghi; còn giữ vì luồng voucher của phần báo giá đang dùng, xóa khi phần đó chuyển xong.
 */
@Deprecated
@Entity
@Table(
        name = "booking_vouchers",
        uniqueConstraints = @UniqueConstraint(name = "idx_booking_vouchers_unique", columnNames = {"voucher_id", "booking_id"})
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingVoucher {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "voucher_id", nullable = false)
    private Voucher voucher;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal discountAmount;

    @CreationTimestamp
    @Column(name = "applied_date", nullable = false, updatable = false)
    private LocalDateTime appliedDate;
}

