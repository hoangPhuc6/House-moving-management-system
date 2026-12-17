package com.example.house_moving_service.modules.scheduling.entity;

import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.scheduling.enums.IncidentStatus;
import com.example.house_moving_service.modules.scheduling.enums.VehicleIncidentKind;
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

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Sự cố xe trong một chuyến (thay cho bảng incidents cũ). Hư hỏng đồ đạc của khách không ghi ở đây mà là khiếu nại
 * (claims). Xử lý: thay xe / tài xế (replacement_*), xe hỏng nghỉ tới repair_until (sinh resource_downtime).
 */
@Entity
@Table(name = "vehicle_incidents")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VehicleIncident {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "moving_schedule_id", nullable = false)
    private MovingSchedule movingSchedule;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id", nullable = false)
    private Vehicle vehicle;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 50)
    private VehicleIncidentKind kind;

    @Column(name = "description", nullable = false, columnDefinition = "text")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private IncidentStatus status;

    // users.id người báo / người xử lý; lưu id thô
    @Column(name = "reported_by")
    private Long reportedBy;

    @Column(name = "reported_at", nullable = false)
    private LocalDateTime reportedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "replacement_vehicle_id")
    private Vehicle replacementVehicle;

    // replacement_driver_id → staff(id)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "replacement_driver_id")
    private Staff replacementDriver;

    @Column(name = "repair_until")
    private LocalDate repairUntil;

    @Column(name = "resolved_by")
    private Long resolvedBy;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @PrePersist
    public void prePersist() {
        if (this.status == null) {
            this.status = IncidentStatus.REPORTED;
        }
    }
}
