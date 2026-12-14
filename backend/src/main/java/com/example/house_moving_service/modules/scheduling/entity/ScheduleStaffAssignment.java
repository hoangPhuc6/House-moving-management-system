package com.example.house_moving_service.modules.scheduling.entity;

import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.scheduling.enums.AssignmentStatus;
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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * Nhân viên được xếp vào chuyến (schema v4). DRIVER lái xe {@link #vehicle}; LOADER bốc xếp (vehicle = null).
 * Mỗi chuyến đúng 1 Leader (is_leader) trong các dòng chưa CANCELLED, mặc định tài xế xe lớn nhất.
 * Unique theo (chuyến, nhân viên): đổi người thì dùng lại dòng cũ.
 */
@Entity
@Table(name = "schedule_staff_assignments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScheduleStaffAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "moving_schedule_id", nullable = false)
    private MovingSchedule movingSchedule;

    // staff_id → staff(id) (khác users.id)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "staff_id", nullable = false)
    private Staff staff;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 50)
    private StaffAssignmentRole role;

    // Xe người này lái, chỉ có khi role = DRIVER
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id")
    private Vehicle vehicle;

    @Builder.Default
    @Column(name = "is_leader", nullable = false)
    private boolean leader = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private AssignmentStatus status;

    @Column(name = "note", columnDefinition = "text")
    private String note;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        if (this.status == null) {
            this.status = AssignmentStatus.ASSIGNED;
        }
    }

    public boolean isActive() {
        return status != AssignmentStatus.CANCELLED;
    }
}
