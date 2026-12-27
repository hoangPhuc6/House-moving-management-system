package com.example.house_moving_service.modules.identity.entity;

import com.example.house_moving_service.modules.identity.enums.StaffWorkStatus;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.identity.enums.StaffSkill;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Hồ sơ nhân viên (schema v4): id tự tăng riêng, user_id là khóa ngoại tới users (có thể null với nhân viên
 * chưa có tài khoản). Khảo sát, xếp lịch, lịch nghỉ đều trỏ tới staff.id.
 * API của các module vẫn nhận users.id; đổi sang staff.id qua StaffLookupService.
 */
@Entity
@Table(name = "staff")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Staff {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Cột ghi: users.id của tài khoản nhân viên
    @Column(name = "user_id", unique = true)
    private Long userId;

    // Chỉ đọc: đi theo user_id ở trên
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", insertable = false, updatable = false)
    private User user;

    @Column(name = "staff_code", unique = true, length = 30)
    private String staffCode;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(name = "phone_number", length = 20)
    private String phoneNumber;

    @Column(name = "hire_date")
    private LocalDate hireDate;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "work_status", nullable = false, length = 50)
    private StaffWorkStatus workStatus = StaffWorkStatus.ACTIVE;

    @Column(name = "license_class", length = 50)
    private String licenseClass;

    @Column(name = "license_expires_at")
    private LocalDate licenseExpiresAt;

    // Kỹ năng (bảng staff_skills)
    @Builder.Default
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "staff_skills", joinColumns = @JoinColumn(name = "staff_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "skill", nullable = false, length = 50)
    private java.util.Set<StaffSkill> skills = new java.util.HashSet<>();

    @Column(name = "note", columnDefinition = "TEXT")
    private String note;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** Loại công việc để tính và hiển thị lương: COORDINATOR hưởng lương tháng cố định, còn lại là STAFF (vận chuyển). */
    public RoleCode jobRole() {
        return user != null && user.getRoles().stream().map(Role::getCode).anyMatch(RoleCode.COORDINATOR::equals)
                ? RoleCode.COORDINATOR : RoleCode.STAFF;
    }
}
