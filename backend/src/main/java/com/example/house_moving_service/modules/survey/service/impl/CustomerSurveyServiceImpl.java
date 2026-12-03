package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.modules.survey.repository.SurveyAttachmentRepository;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.survey.dto.request.CustomerRescheduleSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.response.CustomerSurveyResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import com.example.house_moving_service.modules.survey.mapper.SurveyMapper;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.service.CustomerSurveyService;
import com.example.house_moving_service.modules.survey.util.SurveyAuditAction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
@Slf4j
@RequiredArgsConstructor
public class CustomerSurveyServiceImpl implements CustomerSurveyService {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
    private static final Set<BookingStatus> CLOSED_BOOKING_STATUSES =
            EnumSet.of(BookingStatus.CANCELLED, BookingStatus.PENDING_PAYMENT_OR_CLAIM, BookingStatus.COMPLETED);

    private final BookingWorkflowService bookingWorkflowService;
    private final BookingSurveyRepository bookingSurveyRepository;
    private final SurveyMapper surveyMapper;
    private final SurveyScheduleValidator surveyScheduleValidator;
    private final BookingAuditLogger bookingAuditLogger;
    private final SurveyAttachmentRepository surveyAttachmentRepository;

    @Override
    @Transactional(readOnly = true)
    public List<CustomerSurveyResponse> getByBooking(Integer bookingId, Long currentUserId) {
        requireOwner(bookingWorkflowService.getSnapshot(bookingId), currentUserId);
        return bookingSurveyRepository.findAllByBookingIdOrderByCreatedAtDesc(bookingId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerSurveyResponse reschedule(Integer bookingId, Integer surveyId, CustomerRescheduleSurveyRequest request,
                                             Long currentUserId) {
        BookingSnapshot booking = bookingWorkflowService.getSnapshot(bookingId);
        requireOwner(booking, currentUserId);

        // Khóa dòng: Điều phối có thể đang phân người cùng lúc
        BookingSurvey survey = bookingSurveyRepository.findByIdForUpdate(surveyId)
                .filter(s -> s.getBooking().getId().equals(bookingId))
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_NOT_FOUND, surveyId));
        if (CLOSED_BOOKING_STATUSES.contains(booking.status())) {
            throw new AppException(ErrorCode.ERR_SURVEY_BOOKING_INVALID_STATUS);
        }
        // Đã phân người thì đổi lịch phải qua Điều phối; qua ảnh không có lịch hẹn
        if (!CustomerSurveyRules.canReschedule(survey)) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }

        // excludeSurveyId = surveyId: chọn lại đúng khung giờ đang có không bị tính là trùng
        SurveyTimeSlot slot = surveyScheduleValidator.validate(new ScheduleCheck(
                request.getSurveyDate(), request.getTimeSlotId(), null, booking.desiredStartAt(), surveyId));

        String before = describe(survey.getSurveyDate(), survey.getTimeSlot());
        survey.setSurveyDate(request.getSurveyDate());
        survey.setTimeSlot(slot);
        bookingSurveyRepository.saveAndFlush(survey);

        String reason = request.getReason() != null && !request.getReason().isBlank()
                ? ". Lý do: " + request.getReason().trim()
                : "";
        bookingAuditLogger.log(bookingId, currentUserId, SurveyAuditAction.SURVEY_RESCHEDULED,
                "Khách đổi lịch khảo sát #" + surveyId + ": " + before + " → " + describe(survey.getSurveyDate(), slot) + reason);

        log.info("Customer user id: {} rescheduled survey id: {} of booking id: {} to {} slot {}",
                currentUserId, surveyId, bookingId, request.getSurveyDate(), slot.getId());
        return toResponse(survey);
    }

    private CustomerSurveyResponse toResponse(BookingSurvey survey) {
        CustomerSurveyResponse response = surveyMapper.toCustomerResponse(survey);
        response.setAttachmentCount(surveyAttachmentRepository.countBySurveyId(survey.getId()));
        response.setCanReschedule(CustomerSurveyRules.canReschedule(survey));
        response.setCanUploadPhotos(CustomerSurveyRules.canUploadPhotos(survey));
        return response;
    }

    private static void requireOwner(BookingSnapshot booking, Long currentUserId) {
        if (booking.customerUserId() == null || !booking.customerUserId().equals(currentUserId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN);
        }
    }

    // Ví dụ "2026-11-03 Sáng 08:30-11:30"
    private static String describe(LocalDate date, SurveyTimeSlot slot) {
        String day = date != null ? date.toString() : "(chưa có ngày)";
        String time = slot != null
                ? slot.getLabel() + " " + slot.getStartTime().format(TIME_FORMAT) + "-" + slot.getEndTime().format(TIME_FORMAT)
                : "(chưa có khung giờ)";
        return day + " " + time;
    }
}
