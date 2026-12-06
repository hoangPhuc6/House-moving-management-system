package com.example.house_moving_service.modules.identity.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Hồ sơ khách hàng (schema v4): có id tự tăng riêng, user_id là khóa ngoại tới users.
 * Họ tên và số điện thoại nằm ở bảng users, không lưu ở đây.
 * bookings.customer_id trỏ tới customers.id (không phải users.id).
 */
@Entity
@Table(name = "customers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Cột ghi: users.id của tài khoản khách. So quyền sở hữu đơn bằng cột này.
    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    // Chỉ đọc: đi theo user_id ở trên
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", insertable = false, updatable = false)
    private User user;

    @Column(name = "customer_code", unique = true, length = 30)
    private String customerCode;

    @Column(name = "birthday")
    private LocalDate birthday;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
