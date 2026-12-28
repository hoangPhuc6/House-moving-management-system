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
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.survey.dto.request.CustomerRescheduleSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.response.CustomerSurveyResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.mapper.SurveyMapper;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.service.CustomerSurveyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CustomerSurveyServiceImpl implements CustomerSurveyService {

    private static final Set<BookingStatus> CLOSED_BOOKING_STATUSES =
            EnumSet.of(BookingStatus.CANCELLED, BookingStatus.PENDING_PAYMENT_OR_CLAIM, BookingStatus.COMPLETED);

    private final BookingWorkflowService bookingWorkflowService;
    private final BookingSurveyRepository bookingSurveyRepository;
    private final SurveyMapper surveyMapper;
    private final SurveyScheduleValidator surveyScheduleValidator;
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
    @Transactional(readOnly = true)
    public SurveyMethod checkReschedule(Integer bookingId, Integer surveyId, CustomerRescheduleSurveyRequest request,
                                        Long currentUserId) {
        BookingSnapshot booking = bookingWorkflowService.getSnapshot(bookingId);
        requireOwner(booking, currentUserId);
        BookingSurvey survey = bookingSurveyRepository.findById(surveyId)
                .filter(s -> s.getBooking().getId().equals(bookingId))
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_NOT_FOUND, surveyId));
        if (CLOSED_BOOKING_STATUSES.contains(booking.status())) {
            throw new AppException(ErrorCode.ERR_SURVEY_BOOKING_INVALID_STATUS);
        }
        SurveyMethod oldMethod = survey.getSurveyMethod();
        SurveyMethod method = request.getSurveyMethod() != null ? request.getSurveyMethod() : oldMethod;
        // Giữ nguyên khảo sát qua ảnh thì không có lịch hẹn để đổi
        boolean allowed = method != oldMethod
                ? CustomerSurveyRules.canChangeMethod(survey) : CustomerSurveyRules.canReschedule(survey);
        if (!allowed) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        if (method == SurveyMethod.ON_SITE && oldMethod != SurveyMethod.ON_SITE) {
            requireOnSiteInRadius(bookingId);
        }
        if (method.hasAppointment()) {
            if (request.getSurveyDate() == null || request.getTimeSlotId() == null) {
                throw new AppException(ErrorCode.ERR_SURVEY_INVALID_DATE, "cần chọn ngày và khung giờ khảo sát");
            }
            // Chưa kiểm người khảo sát: Điều phối chọn người khi duyệt
            surveyScheduleValidator.validate(new ScheduleCheck(
                    request.getSurveyDate(), request.getTimeSlotId(), null, booking.desiredStartAt(), surveyId));
        }
        return method;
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
}
