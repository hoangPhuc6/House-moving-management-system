package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import com.example.house_moving_service.modules.survey.service.SurveyRadiusPolicy;
import java.math.BigDecimal;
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
    private final SurveyRadiusPolicy surveyRadiusPolicy;
    private final SurveyItemRepository surveyItemRepository;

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
        SurveyMethod oldMethod = survey.getSurveyMethod();
        SurveyMethod method = request.getSurveyMethod() != null ? request.getSurveyMethod() : oldMethod;
        // Đã phân người thì phải qua Điều phối; giữ nguyên khảo sát qua ảnh thì không có lịch hẹn để đổi
        boolean allowed = method != oldMethod
                ? CustomerSurveyRules.canChangeMethod(survey) : CustomerSurveyRules.canReschedule(survey);
        if (!allowed) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        if (method == SurveyMethod.ON_SITE && oldMethod != SurveyMethod.ON_SITE) {
            requireOnSiteInRadius(bookingId);
        }
        if (method.hasAppointment() && (request.getSurveyDate() == null || request.getTimeSlotId() == null)) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_DATE, "cần chọn ngày và khung giờ khảo sát");
        }
        LocalDate date = method.hasAppointment() ? request.getSurveyDate() : null;
        Integer slotId = method.hasAppointment() ? request.getTimeSlotId() : null;

        // excludeSurveyId = surveyId: chọn lại đúng khung giờ đang có không bị tính là trùng
        SurveyTimeSlot slot = surveyScheduleValidator.validate(new ScheduleCheck(
                date, slotId, null, booking.desiredStartAt(), surveyId));

        // Chỉ nhắc hình thức khi khách đổi hình thức
        boolean methodChanged = method != oldMethod;
        String before = methodChanged ? describe(oldMethod, survey.getSurveyDate(), survey.getTimeSlot())
                : describeAppointment(survey.getSurveyDate(), survey.getTimeSlot());
        survey.setSurveyMethod(method);
        survey.setSurveyDate(date);
        survey.setTimeSlot(slot);
        bookingSurveyRepository.saveAndFlush(survey);

        String reason = request.getReason() != null && !request.getReason().isBlank()
                ? ". Lý do: " + request.getReason().trim()
                : "";
        bookingAuditLogger.log(bookingId, currentUserId, SurveyAuditAction.SURVEY_RESCHEDULED,
                "Khách đổi lịch khảo sát #" + surveyId + ": " + before + " → " + (methodChanged ? describe(method, date, slot) : describeAppointment(date, slot)) + reason);

        log.info("Customer user id: {} rescheduled survey id: {} of booking id: {} to {} slot {}",
                currentUserId, surveyId, bookingId, date, slot != null ? slot.getId() : null);
        return toResponse(survey);
    }

    private CustomerSurveyResponse toResponse(BookingSurvey survey) {
        CustomerSurveyResponse response = surveyMapper.toCustomerResponse(survey);
        response.setAttachmentCount(surveyAttachmentRepository.countBySurveyId(survey.getId()));
        if (survey.getStatus() == SurveyStatus.SUBMITTED) {
            response.setItems(surveyItemRepository.findAllBySurveyIdOrderByIdAsc(survey.getId()).stream()
                    .map(surveyMapper::toItemResponse)
                    .toList());
        }
        response.setCanReschedule(CustomerSurveyRules.canReschedule(survey));
        response.setCanChangeMethod(CustomerSurveyRules.canChangeMethod(survey));
        response.setCanUploadPhotos(CustomerSurveyRules.canUploadPhotos(survey));
        return response;
    }

    private static void requireOwner(BookingSnapshot booking, Long currentUserId) {
        if (booking.customerUserId() == null || !booking.customerUserId().equals(currentUserId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN);
        }
    }

    private void requireOnSiteInRadius(Integer bookingId) {
        BigDecimal km = bookingWorkflowService.getRoute(bookingId).getDepotToPickupKm();
        if (!surveyRadiusPolicy.isOnSiteAllowed(km)) {
            throw new AppException(ErrorCode.ERR_BOOKING_SURVEY_METHOD_NOT_ALLOWED, km, surveyRadiusPolicy.freeSurveyRadiusKm());
        }
    }

    // Ví dụ "tận nơi 2026-11-03 Sáng 08:30-11:30"
    private static String describe(SurveyMethod method, LocalDate date, SurveyTimeSlot slot) {
        String name = switch (method) {
            case PHOTO -> "qua ảnh";
            case VIDEO_CALL -> "gọi video";
            case ON_SITE -> "tận nơi";
        };
        return method.hasAppointment() ? name + " " + describeAppointment(date, slot) : name;
    }

    private static String describeAppointment(LocalDate date, SurveyTimeSlot slot) {
        String day = date != null ? date.toString() : "(chưa có ngày)";
        String time = slot != null
                ? slot.getLabel() + " " + slot.getStartTime().format(TIME_FORMAT) + "-" + slot.getEndTime().format(TIME_FORMAT)
                : "(chưa có khung giờ)";
        return day + " " + time;
    }
}
