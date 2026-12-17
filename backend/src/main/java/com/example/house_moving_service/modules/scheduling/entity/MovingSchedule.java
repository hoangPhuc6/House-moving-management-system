package com.example.house_moving_service.modules.scheduling.entity;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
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
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Chuyến vận chuyển của đơn (schema v4): mỗi đơn đúng 1 chuyến (booking_id UNIQUE), dời lịch = sửa dòng này.
 * Không có cột trạng thái: trạng thái chuyến = bookings.status + field_stage.
 * <p>
 * Các cột field_stage, actual_*, wait_*, handover_confirmed_at do phần hiện trường (field stage, đồng hồ chờ, quyết
 * toán) ghi bằng native SQL nên map chỉ đọc (insertable / updatable = false): lưu entity không ghi đè các cột đó.
 * {@link DynamicUpdate} để mỗi lần lưu chỉ UPDATE cột thực sự đổi.
 * <p>
 * note là nhật ký chỉ nối thêm: mỗi dòng "[yyyy-MM-dd HH:mm][TAG][user#id] nội dung" (xem MovingLogParser).
 */
@Entity
@Table(name = "moving_schedules")
@DynamicUpdate
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MovingSchedule {

    public static final DateTimeFormatter NOTE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false, unique = true)
    private Booking booking;

    @Column(name = "scheduled_start_at", nullable = false)
    private LocalDateTime scheduledStartAt;

    @Column(name = "scheduled_end_at", nullable = false)
    private LocalDateTime scheduledEndAt;

    @Column(name = "actual_start_at", insertable = false, updatable = false)
    private LocalDateTime actualStartAt;

    @Column(name = "actual_end_at", insertable = false, updatable = false)
    private LocalDateTime actualEndAt;

    // DB mặc định NOT_STARTED khi tạo chuyến; chuyển bước do FieldStageService / MovingTripAccess / quyết toán ghi
    @Enumerated(EnumType.STRING)
    @Column(name = "field_stage", insertable = false, updatable = false)
    private FieldStage fieldStage;

    @Column(name = "wait_started_at", insertable = false, updatable = false)
    private LocalDateTime waitStartedAt;

    @Column(name = "waiting_minutes", insertable = false, updatable = false)
    private Integer waitingMinutes;

    @Column(name = "wait_fee", insertable = false, updatable = false)
    private BigDecimal waitFee;

    @Column(name = "handover_confirmed_at", insertable = false, updatable = false)
    private LocalDateTime handoverConfirmedAt;

    @Column(name = "note", columnDefinition = "text")
    private String note;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** Bước hiện trường; chuyến vừa tạo (chưa đọc lại từ DB) coi là NOT_STARTED. */
    public FieldStage currentFieldStage() {
        return fieldStage != null ? fieldStage : FieldStage.NOT_STARTED;
    }

    /** Nối một dòng vào nhật ký, không ghi đè nội dung cũ. */
    public void appendNote(String tag, Long actorUserId, String content, LocalDateTime at) {
        String actor = actorUserId != null ? "user#" + actorUserId : "system";
        String line = "[" + at.format(NOTE_TIME_FORMAT) + "][" + tag + "][" + actor + "] "
                + (content != null ? content.trim() : "");
        this.note = this.note == null || this.note.isBlank() ? line : this.note + "\n" + line;
    }
}
