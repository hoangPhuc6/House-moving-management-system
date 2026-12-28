package com.example.house_moving_service.modules.scheduling.entity;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.scheduling.enums.RescheduleRequestStatus;
import com.example.house_moving_service.modules.scheduling.enums.RescheduleTarget;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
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

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Khách xin đổi lịch, chờ Điều phối duyệt. MOVING thì có newStartAt; SURVEY thì có surveyId và newSurveyMethod. */
@Entity
@Table(name = "reschedule_requests")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RescheduleRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @Enumerated(EnumType.STRING)
    @Column(name = "target", nullable = false, length = 50)
    private RescheduleTarget target;

    @Column(name = "new_start_at")
    private LocalDateTime newStartAt;

    @Column(name = "survey_id")
    private Integer surveyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_survey_method", length = 50)
    private SurveyMethod newSurveyMethod;

    // Trống khi đổi sang khảo sát qua ảnh (không có lịch hẹn)
    @Column(name = "new_survey_date")
    private LocalDate newSurveyDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "new_time_slot_id")
    private SurveyTimeSlot newTimeSlot;

    @Column(name = "reason", length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private RescheduleRequestStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // users.id của người duyệt, từ chối hoặc rút
    @Column(name = "resolved_by")
    private Long resolvedBy;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @Column(name = "reject_reason", length = 500)
    private String rejectReason;
}
