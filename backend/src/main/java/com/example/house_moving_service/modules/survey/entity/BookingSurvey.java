package com.example.house_moving_service.modules.survey.entity;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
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
import org.hibernate.annotations.Formula;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Một lần khảo sát của booking; khảo sát lại là một bản ghi mới. */
@Entity
@Table(name = "booking_surveys")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingSurvey {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @Enumerated(EnumType.STRING)
    @Column(name = "survey_method", nullable = false, length = 20)
    private SurveyMethod surveyMethod;

    @Column(name = "survey_date")
    private LocalDate surveyDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "survey_time_slot_id")
    private SurveyTimeSlot timeSlot;

    // staff.id của người khảo sát (survey_staff_id → staff(id)); không dùng entity Staff của phần tài khoản.
    // Gán cùng các trường surveyor* bên dưới qua assignSurveyor
    @Column(name = "survey_staff_id")
    private Integer surveyStaffId;

    // Chỉ đọc, tính từ bảng staff theo survey_staff_id: tài khoản (users.id), họ tên, mã nhân viên của người khảo sát.
    // API, đăng nhập và kiểm "lịch của tôi" đều theo users.id
    @Formula("(SELECT st.user_id FROM staff st WHERE st.id = survey_staff_id)")
    private Long surveyorUserId;

    @Formula("(SELECT st.full_name FROM staff st WHERE st.id = survey_staff_id)")
    private String surveyorName;

    @Formula("(SELECT st.staff_code FROM staff st WHERE st.id = survey_staff_id)")
    private String surveyorCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private SurveyStatus status;

    // users.id của người phân (Điều phối / Admin); null khi chưa phân hoặc hệ thống tự gắn
    @Column(name = "assigned_by")
    private Long assignedBy;

    @Column(name = "assigned_at")
    private LocalDateTime assignedAt;

    @Column(name = "assign_note", columnDefinition = "text")
    private String assignNote;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        if (this.status == null) {
            this.status = SurveyStatus.PENDING;
        }
    }

    /** Gán người khảo sát: staff.id ghi xuống bảng, kèm users.id, họ tên, mã để dùng ngay trong transaction này. */
    public void assignSurveyor(Integer staffId, Long userId, String fullName, String staffCode) {
        this.surveyStaffId = staffId;
        this.surveyorUserId = userId;
        this.surveyorName = fullName;
        this.surveyorCode = staffCode;
    }

    /** Có người khảo sát chưa. */
    public boolean hasSurveyor() {
        return surveyStaffId != null;
    }
}
