package com.example.house_moving_service.modules.payment.entity;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.payment.enums.PaymentMethod;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.enums.RefundReason;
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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "payments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 50)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_type", nullable = false, length = 50)
    private PaymentType paymentType;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private PaymentStatus status = PaymentStatus.PENDING;

    // Id giao dịch SePay (webhook) hoặc mã Admin nhập; dùng để chống ghi trùng khi SePay gửi lại webhook
    @Column(name = "transaction_code", length = 255)
    private String transactionCode;

    // Người xác nhận: id người dùng (Admin xác nhận tay, duyệt hoàn tiền, thu tiền mặt).
    // null = SePay tự xác nhận qua webhook, hoặc phiếu chưa xác nhận (xem status).
    // Không nối entity User để không phụ thuộc vào module tài khoản
    @Column(name = "confirmed_by")
    private Integer confirmedBy;

    // Lúc tiền vào tài khoản (transactionDate của SePay) hoặc lúc Admin xác nhận
    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt;

    @Column(name = "note", columnDefinition = "text")
    private String note;

    // ----- Chỉ phiếu REFUND -----

    @Enumerated(EnumType.STRING)
    @Column(name = "refund_reason", length = 50)
    private RefundReason refundReason;

    // Khiếu nại được bồi thường (refund_reason = CLAIM); không nối entity Claim vì claim phụ thuộc payment
    @Column(name = "claim_id")
    private Integer claimId;

    // Tài khoản khách nhận tiền; null = khách chưa nhập
    @Column(name = "payee_bank", length = 100)
    private String payeeBank;

    @Column(name = "payee_account_number", length = 30)
    private String payeeAccountNumber;

    @Column(name = "payee_account_name")
    private String payeeAccountName;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (this.status == null) {
            this.status = PaymentStatus.PENDING;
        }
    }
}
