package com.example.house_moving_service.modules.booking.entity;

import com.example.house_moving_service.modules.booking.enums.ActorRole;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.identity.entity.User;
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
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Nhật ký hoạt động của đơn (booking_audit_logs): ghi mọi thao tác trên đơn, không chỉ lúc đổi trạng thái.
 * Bảng chỉ thêm dòng, không sửa dòng cũ (không có setter). Dùng cho dòng thời gian của đơn, chuông thông báo và giờ
 * của từng bước hiện trường.
 */
@Entity
@Table(name = "booking_audit_logs")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false, updatable = false)
    private Booking booking;

    // Người thao tác; null khi actor_role = SYSTEM
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id", updatable = false)
    private User actorUser;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_role", nullable = false, updatable = false, length = 50)
    private ActorRole actorRole;

    // Mã thao tác cố định (xem BookingAuditAction); code chỉ so theo mã này
    @Column(name = "action", nullable = false, updatable = false, length = 100)
    private String action;

    // Mô tả dễ đọc, chỉ để hiển thị
    @Column(name = "detail", columnDefinition = "text", updatable = false)
    private String detail;

    // Chỉ có khi thao tác đổi trạng thái đơn
    @Enumerated(EnumType.STRING)
    @Column(name = "old_status", updatable = false, length = 50)
    private BookingStatus oldStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", updatable = false, length = 50)
    private BookingStatus newStatus;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
