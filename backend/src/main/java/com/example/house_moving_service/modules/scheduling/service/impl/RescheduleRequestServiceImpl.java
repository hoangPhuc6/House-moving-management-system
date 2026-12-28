package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.event.BookingCancelledEvent;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.scheduling.dto.request.CustomerRescheduleMovingRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.ManagementRescheduleBookingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.RescheduleRequestResponse;
import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;
import com.example.house_moving_service.modules.scheduling.entity.RescheduleRequest;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.enums.RescheduleRequestStatus;
import com.example.house_moving_service.modules.scheduling.enums.RescheduleTarget;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.repository.RescheduleRequestRepository;
import com.example.house_moving_service.modules.scheduling.service.CustomerRescheduleService;
import com.example.house_moving_service.modules.scheduling.service.RescheduleRequestService;
import com.example.house_moving_service.modules.scheduling.util.MovingAuditAction;
import com.example.house_moving_service.modules.survey.dto.request.CustomerRescheduleSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.RescheduleSurveyRequest;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.service.CustomerSurveyService;
import com.example.house_moving_service.modules.survey.service.SurveyManagementService;
import com.example.house_moving_service.modules.survey.service.SurveyTimeSlotService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class RescheduleRequestServiceImpl implements RescheduleRequestService {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final RescheduleRequestRepository requestRepository;
    private final MovingScheduleRepository movingScheduleRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final BookingAuditLogger bookingAuditLogger;
    private final CustomerRescheduleService customerRescheduleService;
    private final CustomerSurveyService customerSurveyService;
    private final SurveyManagementService surveyManagementService;
    private final SurveyTimeSlotService surveyTimeSlotService;
    private final Clock clock;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RescheduleRequestResponse requestMoving(Integer bookingId, CustomerRescheduleMovingRequest request, Long customerUserId) {
        BookingSnapshot booking = lockOwnBooking(bookingId, customerUserId);
        MovingSchedule trip = movingScheduleRepository.findByBookingId(bookingId).orElse(null);
        boolean started = trip != null && trip.currentFieldStage() != FieldStage.NOT_STARTED;
        if (!CustomerRescheduleServiceImpl.ALLOWED.contains(booking.status()) || started) {
            throw new AppException(ErrorCode.ERR_BOOKING_INVALID_STATUS);
        }
        LocalDateTime start = request.getStartAt().withSecond(0).withNano(0);
        if (!start.isAfter(LocalDateTime.now(clock))) {
            throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME, "giờ mới phải ở tương lai");
        }
        if (start.isEqual(trip != null ? trip.getScheduledStartAt() : booking.desiredStartAt())) {
            throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME, "giờ mới trùng với giờ hiện tại");
        }
        return submit(bookingId, customerUserId, request.getReason(), RescheduleRequest.builder()
                .target(RescheduleTarget.MOVING)
                .newStartAt(start));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RescheduleRequestResponse requestSurvey(Integer bookingId, Integer surveyId, CustomerRescheduleSurveyRequest request,
                                                   Long customerUserId) {
        lockOwnBooking(bookingId, customerUserId);
        SurveyMethod method = customerSurveyService.checkReschedule(bookingId, surveyId, request, customerUserId);
        boolean appointment = method.hasAppointment();
        return submit(bookingId, customerUserId, request.getReason(), RescheduleRequest.builder()
                .target(RescheduleTarget.SURVEY)
                .surveyId(surveyId)
                .newSurveyMethod(method)
                .newSurveyDate(appointment ? request.getSurveyDate() : null)
                .newTimeSlot(appointment ? surveyTimeSlotService.getActiveSlot(request.getTimeSlotId()) : null));
    }

    @Override
    @Transactional(readOnly = true)
    public List<RescheduleRequestResponse> getByBooking(Integer bookingId, Long customerUserId) {
        requireOwner(bookingWorkflowService.getSnapshot(bookingId), customerUserId);
        return requestRepository.findAllByBookingIdOrderByIdDesc(bookingId).stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RescheduleRequestResponse withdraw(Integer bookingId, Integer requestId, Long customerUserId) {
        requireOwner(bookingWorkflowService.getSnapshot(bookingId), customerUserId);
        RescheduleRequest request = load(requestId);
        if (!request.getBooking().getId().equals(bookingId)) {
            throw new AppException(ErrorCode.ERR_RESCHEDULE_REQUEST_NOT_FOUND, requestId);
        }
        bookingAuditLogger.log(bookingId, customerUserId, MovingAuditAction.RESCHEDULE_WITHDRAWN, "Khách rút yêu cầu " + describe(request));
        return resolve(requestId, RescheduleRequestStatus.CANCELLED, customerUserId, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RescheduleRequestResponse> getPending() {
        return requestRepository.findAllByStatusOrderByIdAsc(RescheduleRequestStatus.PENDING).stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RescheduleRequestResponse approve(Integer requestId, Long staffId, Long coordinatorUserId) {
        RescheduleRequest request = load(requestId);
        requirePending(request);
        String reason = "Duyệt yêu cầu của khách" + (request.getReason() != null ? ": " + request.getReason() : "");
        if (request.getTarget() == RescheduleTarget.MOVING) {
            Integer bookingId = request.getBooking().getId();
            List<String> shortages = customerRescheduleService.findShortagesAt(bookingId, request.getNewStartAt());
            if (!shortages.isEmpty()) {
                throw new AppException(ErrorCode.ERR_BOOKING_CAPACITY_SHORTAGE, String.join("; ", shortages));
            }
            customerRescheduleService.rescheduleByManagement(bookingId,
                    new ManagementRescheduleBookingRequest(request.getNewStartAt(), reason), coordinatorUserId);
        } else {
            surveyManagementService.reschedule(request.getSurveyId(), RescheduleSurveyRequest.builder()
                    .surveyMethod(request.getNewSurveyMethod())
                    .surveyDate(request.getNewSurveyDate())
                    .timeSlotId(request.getNewTimeSlot() != null ? request.getNewTimeSlot().getId() : null)
                    .staffId(staffId)
                    .reason(reason)
                    .build(), coordinatorUserId);
        }
        return resolve(requestId, RescheduleRequestStatus.APPROVED, coordinatorUserId, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RescheduleRequestResponse reject(Integer requestId, String reason, Long coordinatorUserId) {
        RescheduleRequest request = load(requestId);
        bookingAuditLogger.log(request.getBooking().getId(), coordinatorUserId, MovingAuditAction.RESCHEDULE_REJECTED,
                "Từ chối yêu cầu " + describe(request) + ". Lý do: " + reason.trim());
        return resolve(requestId, RescheduleRequestStatus.REJECTED, coordinatorUserId, reason.trim());
    }

    /** Đơn bị hủy thì không còn gì để duyệt. */
    @EventListener
    @Transactional(rollbackFor = Exception.class)
    public void onBookingCancelled(BookingCancelledEvent event) {
        requestRepository.cancelPendingOfBooking(event.bookingId(), LocalDateTime.now(clock));
    }

    private RescheduleRequestResponse submit(Integer bookingId, Long customerUserId, String reason,
                                             RescheduleRequest.RescheduleRequestBuilder builder) {
        RescheduleRequest request = builder
                .booking(bookingWorkflowService.getReference(bookingId))
                .reason(reason != null && !reason.isBlank() ? reason.trim() : null)
                .status(RescheduleRequestStatus.PENDING)
                .createdAt(LocalDateTime.now(clock))
                .build();
        // Đơn đang được khóa nên hai lần gửi liền nhau không cùng lọt qua đây
        if (requestRepository.existsByBookingIdAndTargetAndStatus(bookingId, request.getTarget(), RescheduleRequestStatus.PENDING)) {
            throw new AppException(ErrorCode.ERR_RESCHEDULE_REQUEST_PENDING);
        }
        RescheduleRequest saved = requestRepository.saveAndFlush(request);
        bookingAuditLogger.log(bookingId, customerUserId, MovingAuditAction.RESCHEDULE_REQUESTED,
                "Khách xin " + describe(saved) + (saved.getReason() != null ? ". Lý do: " + saved.getReason() : ""));
        log.info("Customer user id: {} requested {} reschedule id: {} for booking id: {}", customerUserId, saved.getTarget(),
                saved.getId(), bookingId);
        return toResponse(saved);
    }

    private RescheduleRequestResponse resolve(Integer requestId, RescheduleRequestStatus status, Long userId, String rejectReason) {
        if (requestRepository.resolve(requestId, status, userId, LocalDateTime.now(clock), rejectReason) == 0) {
            throw new AppException(ErrorCode.ERR_RESCHEDULE_REQUEST_CLOSED);
        }
        log.info("Reschedule request id: {} -> {} by user id: {}", requestId, status, userId);
        return toResponse(load(requestId));
    }

    private RescheduleRequest load(Integer requestId) {
        return requestRepository.findWithDetailById(requestId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_RESCHEDULE_REQUEST_NOT_FOUND, requestId));
    }

    private static void requirePending(RescheduleRequest request) {
        if (request.getStatus() != RescheduleRequestStatus.PENDING) {
            throw new AppException(ErrorCode.ERR_RESCHEDULE_REQUEST_CLOSED);
        }
    }

    private BookingSnapshot lockOwnBooking(Integer bookingId, Long customerUserId) {
        requireOwner(bookingWorkflowService.getSnapshot(bookingId), customerUserId);
        return bookingWorkflowService.lockForUpdate(bookingId);
    }

    private static void requireOwner(BookingSnapshot booking, Long customerUserId) {
        if (booking.customerUserId() == null || !booking.customerUserId().equals(customerUserId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN);
        }
    }

    /** Ví dụ "dời giờ chuyển sang 13:30 03/03/2028", "đổi khảo sát sang gọi video 20/02/2028 Sáng (08:30 - 11:30)". */
    private static String describe(RescheduleRequest r) {
        if (r.getTarget() == RescheduleTarget.MOVING) {
            return "dời giờ chuyển sang " + r.getNewStartAt().format(DATE_TIME);
        }
        String method = switch (r.getNewSurveyMethod()) {
            case PHOTO -> "qua ảnh";
            case VIDEO_CALL -> "gọi video";
            case ON_SITE -> "tận nơi";
        };
        return "đổi khảo sát sang " + method
                + (r.getNewSurveyDate() != null ? " " + r.getNewSurveyDate().format(DAY) + " " + slotLabel(r.getNewTimeSlot()) : "");
    }

    private static String slotLabel(SurveyTimeSlot slot) {
        return slot == null ? null : slot.getLabel() + " (" + slot.getStartTime().format(TIME) + " - " + slot.getEndTime().format(TIME) + ")";
    }

    private RescheduleRequestResponse toResponse(RescheduleRequest r) {
        Booking booking = r.getBooking();
        SurveyTimeSlot slot = r.getNewTimeSlot();
        return RescheduleRequestResponse.builder()
                .id(r.getId())
                .bookingId(booking.getId())
                .bookingCode(booking.getBookingCode())
                .contactName(booking.getContactName())
                .contactPhone(booking.getContactPhone())
                .target(r.getTarget())
                .newStartAt(r.getNewStartAt())
                .surveyId(r.getSurveyId())
                .newSurveyMethod(r.getNewSurveyMethod())
                .newSurveyDate(r.getNewSurveyDate())
                .newTimeSlotId(slot != null ? slot.getId() : null)
                .newTimeSlotLabel(slotLabel(slot))
                .reason(r.getReason())
                .status(r.getStatus())
                .createdAt(r.getCreatedAt())
                .resolvedAt(r.getResolvedAt())
                .rejectReason(r.getRejectReason())
                .build();
    }
}
