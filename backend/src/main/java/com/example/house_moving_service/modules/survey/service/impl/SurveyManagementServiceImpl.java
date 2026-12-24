package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.modules.survey.dto.request.UnassignSurveyorRequest;
import java.util.List;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.quotation.service.QuotationDraftService;
import com.example.house_moving_service.modules.survey.dto.request.AssignSurveyStaffRequest;
import com.example.house_moving_service.modules.survey.dto.request.CancelSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.CreateSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.FailSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.RescheduleSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.ResurveyRequest;
import com.example.house_moving_service.modules.survey.dto.response.SurveyDetailResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.service.SurveyManagementService;
import com.example.house_moving_service.modules.survey.service.SurveyQueryService;
import com.example.house_moving_service.modules.survey.service.SurveyRadiusPolicy;
import com.example.house_moving_service.modules.survey.util.SurveyAuditAction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.Set;

@Service
@Slf4j
@RequiredArgsConstructor
public class SurveyManagementServiceImpl implements SurveyManagementService {

    private static final Set<BookingStatus> BOOKING_STATUSES_FOR_CREATE =
            EnumSet.of(BookingStatus.NEW_PENDING_SURVEY);
    // Đã khảo sát (chờ / đã gửi báo giá); khách chưa chấp nhận báo giá thì còn khảo sát lại được
    private static final Set<BookingStatus> BOOKING_STATUSES_FOR_RESURVEY =
            EnumSet.of(BookingStatus.NEW_PENDING_SURVEY, BookingStatus.SURVEYED_PENDING_CONFIRM);
    private static final Set<BookingStatus> CLOSED_BOOKING_STATUSES =
            EnumSet.of(BookingStatus.CANCELLED, BookingStatus.PENDING_PAYMENT_OR_CLAIM, BookingStatus.COMPLETED);
    // Chưa bắt đầu khảo sát: còn phân công / dời lịch / hủy được
    private static final Set<SurveyStatus> EDITABLE_STATUSES = EnumSet.of(SurveyStatus.PENDING, SurveyStatus.ASSIGNED);
    // Đã tới nơi (chưa kịp bấm bắt đầu) hoặc đang khảo sát: báo thất bại được
    private static final Set<SurveyStatus> FAILABLE_STATUSES = EnumSet.of(SurveyStatus.ASSIGNED);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final BookingSurveyRepository bookingSurveyRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final SurveyScheduleValidator surveyScheduleValidator;
    private final SurveyQueryService surveyQueryService;
    private final QuotationDraftService quotationDraftService;
    private final BookingAuditLogger bookingAuditLogger;
    private final SurveyItemRepository surveyItemRepository;
    private final SurveyRadiusPolicy surveyRadiusPolicy;
    private final Clock clock;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyDetailResponse create(CreateSurveyRequest request, Long actorId) {
        // Khóa đơn: hai người tạo lịch cùng lúc thì người sau thấy lịch của người trước (mỗi đơn tối đa 1 lịch đang mở)
        BookingSnapshot booking = bookingWorkflowService.lockForUpdate(request.getBookingId());
        if (!BOOKING_STATUSES_FOR_CREATE.contains(booking.status())) {
            throw new AppException(ErrorCode.ERR_SURVEY_BOOKING_INVALID_STATUS);
        }
        BookingSurvey saved = createInternal(booking, request, actorId);
        return surveyQueryService.getDetail(saved.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyDetailResponse resurvey(Integer id, ResurveyRequest request, Long actorId) {
        BookingSurvey oldSurvey = loadForUpdate(id);
        requireStatus(oldSurvey, EnumSet.of(SurveyStatus.SUBMITTED));
        Integer bookingId = oldSurvey.getBooking().getId();
        // Chỉ khảo sát lại từ lần mới nhất: lần cũ hơn đã có lần sau thay thế
        boolean isLatest = bookingSurveyRepository.findTopByBookingIdOrderByCreatedAtDesc(bookingId)
                .map(latest -> latest.getId().equals(id))
                .orElse(false);
        if (!isLatest) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        // Khóa đơn trước khi ghi lịch mới: không giằng khóa với luồng nhận cọc
        BookingSnapshot booking = bookingWorkflowService.lockForUpdate(bookingId);
        if (!BOOKING_STATUSES_FOR_RESURVEY.contains(booking.status())) {
            throw new AppException(ErrorCode.ERR_SURVEY_BOOKING_INVALID_STATUS);
        }
        // Khách đã chốt báo giá thì kết quả khảo sát đã được dùng, không làm lại được
        if (quotationDraftService.hasAcceptedQuotation(bookingId)) {
            throw new AppException(ErrorCode.ERR_QUOTATION_ALREADY_ACCEPTED);
        }

        String reason = request.getReason().trim();
        // Lần cũ giữ SUBMITTED: là căn cứ của báo giá đã gửi; khảo sát lại là một lần khảo sát mới

        // Báo giá nháp / đã gửi khách lập từ kết quả cũ hết hiệu lực; lần khảo sát mới sẽ mở version mới
        quotationDraftService.expireOpenQuotations(bookingId, "Khảo sát lại: " + reason);

        CreateSurveyRequest next = CreateSurveyRequest.builder()
                .bookingId(bookingId)
                .surveyMethod(request.getSurveyMethod() != null ? request.getSurveyMethod() : oldSurvey.getSurveyMethod())
                .surveyDate(request.getSurveyDate())
                .timeSlotId(request.getTimeSlotId())
                .staffId(request.getStaffId())
                .build();
        BookingSurvey newSurvey = createInternal(booking, next, actorId);
        int copied = copyItemsFromLatest(bookingId, newSurvey);
        String detail = "Khảo sát lại từ lịch #" + id + " (lịch mới #" + newSurvey.getId() + ", chép " + copied + " món đồ): " + reason;
        // Đơn đã có báo giá chưa cọc thì về chờ khảo sát (bước này ghi luôn nhật ký); đơn đang chờ khảo sát thì giữ nguyên
        if (booking.status() == BookingStatus.SURVEYED_PENDING_CONFIRM) {
            bookingWorkflowService.transitionStatus(bookingId, BookingStatus.NEW_PENDING_SURVEY, actorId,
                    SurveyAuditAction.SURVEY_RESURVEY, detail);
        } else {
            bookingAuditLogger.log(bookingId, actorId, SurveyAuditAction.SURVEY_RESURVEY, detail);
        }

        log.info("Resurvey: survey id: {} -> new survey id: {} for booking id: {} by user id: {}",
                id, newSurvey.getId(), bookingId, actorId);
        return surveyQueryService.getDetail(newSurvey.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyDetailResponse assign(Integer id, AssignSurveyStaffRequest request, Long actorId) {
        BookingSurvey survey = loadForUpdate(id);
        requireStatus(survey, EDITABLE_STATUSES);
        BookingSnapshot booking = bookingWorkflowService.getSnapshot(survey.getBooking().getId());
        requireBookingOpen(booking);

        Long newStaffId = request.getStaffId();
        Long oldStaffId = survey.getSurveyorUserId();
        if (newStaffId.equals(oldStaffId)) {
            return surveyQueryService.getDetail(id);
        }

        // Chưa có ngày / khung giờ thì không có gì để so trùng lịch: chỉ kiểm tra người hợp lệ
        boolean hasSchedule = survey.getSurveyDate() != null && survey.getTimeSlot() != null;
        surveyScheduleValidator.validate(hasSchedule
                ? new ScheduleCheck(survey.getSurveyDate(), survey.getTimeSlot().getId(), newStaffId, booking.desiredStartAt(), id)
                : new ScheduleCheck(null, null, newStaffId, null, id));

        markAssigned(survey, newStaffId, actorId, request.getNote());
        survey.setStatus(resolveScheduledStatus(survey));
        bookingSurveyRepository.saveAndFlush(survey);
        bookingAuditLogger.log(survey.getBooking().getId(), actorId, SurveyAuditAction.SURVEYOR_ASSIGNED,
                "Phân công: " + describeStaff(oldStaffId) + " → " + describeStaff(newStaffId)
                        + (survey.getAssignNote() != null ? ". Ghi chú: " + survey.getAssignNote() : ""));

        log.info("Assigned survey id: {} from staff {} to {} by user id: {}", id, oldStaffId, newStaffId, actorId);
        return surveyQueryService.getDetail(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyDetailResponse unassign(Integer id, UnassignSurveyorRequest request, Long actorId) {
        BookingSurvey survey = loadForUpdate(id);
        requireStatus(survey, EnumSet.of(SurveyStatus.ASSIGNED));
        requireBookingOpen(bookingWorkflowService.getSnapshot(survey.getBooking().getId()));

        Long oldStaffId = survey.getSurveyorUserId();
        survey.assignSurveyor(null, null, null, null);
        survey.setAssignedBy(null);
        survey.setAssignedAt(null);
        survey.setAssignNote(null);
        survey.setStatus(resolveScheduledStatus(survey));
        bookingSurveyRepository.saveAndFlush(survey);

        String reason = request != null && request.getReason() != null && !request.getReason().isBlank()
                ? ". Lý do: " + request.getReason().trim() : "";
        bookingAuditLogger.log(survey.getBooking().getId(), actorId, SurveyAuditAction.SURVEYOR_UNASSIGNED,
                "Gỡ " + describeStaff(oldStaffId) + ", chờ phân người khác" + reason);
        log.info("Unassigned staff {} from survey id: {} by user id: {}", oldStaffId, id, actorId);
        return surveyQueryService.getDetail(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyDetailResponse reschedule(Integer id, RescheduleSurveyRequest request, Long actorId) {
        BookingSurvey survey = loadForUpdate(id);
        requireStatus(survey, EDITABLE_STATUSES);
        BookingSnapshot booking = bookingWorkflowService.getSnapshot(survey.getBooking().getId());
        requireBookingOpen(booking);

        SurveyMethod method = request.getSurveyMethod() != null ? request.getSurveyMethod() : survey.getSurveyMethod();
        // Đổi sang tận nơi: điểm đi phải trong bán kính khảo sát tận nơi
        if (method == SurveyMethod.ON_SITE && survey.getSurveyMethod() != SurveyMethod.ON_SITE) {
            requireOnSiteInRadius(booking.id());
        }
        // Có lịch hẹn thì phải đủ ngày + khung giờ; qua ảnh thì không có lịch
        LocalDate date = null;
        Integer slotId = null;
        if (method.hasAppointment()) {
            if (request.getSurveyDate() == null || request.getTimeSlotId() == null) {
                throw new AppException(ErrorCode.ERR_SURVEY_INVALID_DATE,
                        "khảo sát qua video hoặc tận nơi cần chọn ngày và khung giờ");
            }
            date = request.getSurveyDate();
            slotId = request.getTimeSlotId();
        }

        Long oldStaffId = survey.getSurveyorUserId();
        Long staffId = request.getStaffId() != null ? request.getStaffId() : oldStaffId;
        // excludeSurveyId = id: dời sang khung giờ mà chính lịch này đang giữ không bị tính là trùng
        SurveyTimeSlot slot = surveyScheduleValidator.validate(new ScheduleCheck(
                date, slotId, staffId, booking.desiredStartAt(), id));

        String before = describeSchedule(survey);
        survey.setSurveyMethod(method);
        survey.setSurveyDate(date);
        survey.setTimeSlot(slot);
        if (request.getStaffId() != null && !request.getStaffId().equals(oldStaffId)) {
            markAssigned(survey, request.getStaffId(), actorId, request.getAssignNote());
        }
        survey.setStatus(resolveScheduledStatus(survey));
        bookingSurveyRepository.saveAndFlush(survey);
        bookingAuditLogger.log(survey.getBooking().getId(), actorId, SurveyAuditAction.SURVEY_RESCHEDULED,
                before + " → " + describeSchedule(survey) + ". Lý do: " + request.getReason().trim());

        log.info("Rescheduled survey id: {} ({}) to {} slot {} by user id: {}", id, method, date,
                slot != null ? slot.getId() : null, actorId);
        return surveyQueryService.getDetail(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyDetailResponse cancel(Integer id, CancelSurveyRequest request, Long actorId) {
        BookingSurvey survey = loadForUpdate(id);
        requireStatus(survey, EDITABLE_STATUSES);

        survey.setStatus(SurveyStatus.CANCELLED);
        bookingSurveyRepository.saveAndFlush(survey);
        bookingAuditLogger.log(survey.getBooking().getId(), actorId, SurveyAuditAction.SURVEY_CANCELLED,
                request.getReason().trim());

        log.info("Cancelled survey id: {} by user id: {}", id, actorId);
        return surveyQueryService.getDetail(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyDetailResponse fail(Integer id, FailSurveyRequest request, Long actorId) {
        BookingSurvey survey = loadForUpdate(id);
        requireStatus(survey, FAILABLE_STATUSES);
        Integer bookingId = survey.getBooking().getId();
        BookingSnapshot booking = bookingWorkflowService.lockForUpdate(bookingId);
        requireBookingOpen(booking);

        String reason = request.getReason().trim();
        // Thất bại: lần này bỏ; tự tạo lần mới cùng hình thức, chưa có ngày, khung giờ, người (Điều phối hẹn lại, phân lại)
        survey.setStatus(SurveyStatus.CANCELLED);
        bookingSurveyRepository.saveAndFlush(survey);
        BookingSurvey next = bookingSurveyRepository.saveAndFlush(BookingSurvey.builder()
                .booking(bookingWorkflowService.getReference(bookingId))
                .surveyMethod(survey.getSurveyMethod())
                .status(SurveyStatus.PENDING)
                .build());
        int copied = copyItemsFromLatest(bookingId, next);
        bookingAuditLogger.log(bookingId, actorId, SurveyAuditAction.SURVEY_FAILED,
                "Lịch #" + id + " (lịch mới #" + next.getId() + ", chép " + copied + " món đồ): " + reason);

        // Đồ đạc ghi dở không dùng để báo giá được: hết hạn các báo giá đang mở của đơn
        quotationDraftService.expireOpenQuotations(bookingId, "Khảo sát thất bại: " + reason);
        // Đơn giữ nguyên trạng thái: lần khảo sát mới ở booking_surveys.status

        log.info("Survey id: {} failed, new survey id: {} for booking id: {} by user id: {}", id, next.getId(), bookingId, actorId);
        return surveyQueryService.getDetail(next.getId());
    }

    /**
     * Phần lõi dùng chung cho create và resurvey: chưa có lịch active → validator → dựng entity → lưu.
     * Không kiểm tra trạng thái booking: create kiểm tra trước khi gọi; resurvey vừa tự chuyển booking về PENDING_SURVEY
     * (snapshot trong tay đã cũ nên không kiểm tra lại ở đây).
     */
    private BookingSurvey createInternal(BookingSnapshot booking, CreateSurveyRequest request, Long actorId) {
        if (bookingSurveyRepository.findFirstByBookingIdAndStatusIn(booking.id(), SurveyStatus.ACTIVE).isPresent()) {
            throw new AppException(ErrorCode.ERR_SURVEY_ACTIVE_EXISTS);
        }
        if (request.getSurveyMethod() == SurveyMethod.ON_SITE) {
            requireOnSiteInRadius(booking.id());
        }

        SurveyTimeSlot slot = surveyScheduleValidator.validate(new ScheduleCheck(
                request.getSurveyDate(), request.getTimeSlotId(), request.getStaffId(), booking.desiredStartAt(), null));

        BookingSurvey survey = BookingSurvey.builder()
                .booking(bookingWorkflowService.getReference(booking.id()))
                .surveyMethod(request.getSurveyMethod())
                .surveyDate(request.getSurveyDate())
                .timeSlot(slot)
                .build();
        if (request.getStaffId() != null) {
            markAssigned(survey, request.getStaffId(), actorId, null);
        }
        survey.setStatus(resolveScheduledStatus(survey));

        BookingSurvey saved = bookingSurveyRepository.saveAndFlush(survey);
        if (request.getNote() != null && !request.getNote().isBlank()) {
            bookingAuditLogger.log(booking.id(), actorId, SurveyAuditAction.SURVEY_CREATED,
                    "Lịch #" + saved.getId() + ": " + request.getNote().trim());
        }
        log.info("Created survey id: {} for booking id: {} with status {} by user id: {}",
                saved.getId(), booking.id(), saved.getStatus(), actorId);
        return saved;
    }

    /** Khảo sát tận nơi: điểm đi phải trong bán kính miễn phí; ngoài bán kính chỉ qua ảnh hoặc video. */
    private void requireOnSiteInRadius(Integer bookingId) {
        BigDecimal depotToPickupKm = bookingWorkflowService.getRoute(bookingId).getDepotToPickupKm();
        if (!surveyRadiusPolicy.isOnSiteAllowed(depotToPickupKm)) {
            throw new AppException(ErrorCode.ERR_BOOKING_SURVEY_METHOD_NOT_ALLOWED,
                    depotToPickupKm, surveyRadiusPolicy.freeSurveyRadiusKm());
        }
    }

    /**
     * Lần khảo sát mới chép danh sách đồ (tên, số lượng, dễ vỡ, tháo lắp, ghi chú) từ lần gần nhất có đồ của đơn để
     * người khảo sát sửa tiếp; không chép ảnh, không chép tình trạng lúc bốc / giao. Trả số món đã chép.
     */
    private int copyItemsFromLatest(Integer bookingId, BookingSurvey target) {
        for (BookingSurvey source : bookingSurveyRepository.findAllByBookingIdOrderByCreatedAtDesc(bookingId)) {
            if (source.getId().equals(target.getId())) {
                continue;
            }
            List<SurveyItem> items = surveyItemRepository.findAllBySurveyIdOrderByIdAsc(source.getId());
            if (items.isEmpty()) {
                continue;
            }
            surveyItemRepository.saveAll(items.stream()
                    .map(item -> SurveyItem.builder()
                            .survey(target)
                            .itemName(item.getItemName())
                            .quantity(item.getQuantity())
                            .isFragile(item.getIsFragile())
                            .disassemblyRequired(item.getDisassemblyRequired())
                            .note(item.getNote())
                            .build())
                    .toList());
            return items.size();
        }
        return 0;
    }

    // Lấy lịch và khóa dòng đến hết transaction: 2 người cùng sửa một lịch thì người sau chờ người trước xong
    private BookingSurvey loadForUpdate(Integer id) {
        return bookingSurveyRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_NOT_FOUND, id));
    }

    private void requireStatus(BookingSurvey survey, Set<SurveyStatus> allowed) {
        if (!allowed.contains(survey.getStatus())) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
    }

    // Đơn đã hủy / đã hoàn tất thì không sửa lịch khảo sát của đơn đó nữa
    private void requireBookingOpen(BookingSnapshot booking) {
        if (CLOSED_BOOKING_STATUSES.contains(booking.status())) {
            throw new AppException(ErrorCode.ERR_SURVEY_BOOKING_INVALID_STATUS);
        }
    }

    // Ghi người khảo sát (staffId là users.id, bảng lưu staff.id) cùng người phân, giờ phân, ghi chú phân (assign_note)
    private void markAssigned(BookingSurvey survey, Long staffId, Long actorId, String assignNote) {
        BookingSurveyRepository.SurveyorView surveyor = bookingSurveyRepository.findSurveyorByUserId(staffId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_STAFF_INVALID, staffId));
        survey.assignSurveyor(surveyor.getStaffId(), staffId, surveyor.getFullName(), surveyor.getStaffCode());
        survey.setAssignedBy(actorId);
        survey.setAssignedAt(LocalDateTime.now(clock));
        survey.setAssignNote(assignNote != null && !assignNote.isBlank() ? assignNote.trim() : null);
    }

    // Mô tả lịch để ghi nhật ký đơn, ví dụ "2026-11-03 08:00-10:00, user#5, ONSITE"
    private String describeSchedule(BookingSurvey survey) {
        String date = survey.getSurveyDate() != null ? survey.getSurveyDate().toString() : "(chưa có ngày)";
        String slot = survey.getTimeSlot() != null
                ? survey.getTimeSlot().getStartTime().format(TIME_FORMAT) + "-" + survey.getTimeSlot().getEndTime().format(TIME_FORMAT)
                : "(chưa có khung giờ)";
        Long staffId = survey.getSurveyorUserId();
        return date + " " + slot + ", " + describeStaff(staffId) + ", " + survey.getSurveyMethod();
    }

    private String describeStaff(Long staffId) {
        return staffId != null ? "user#" + staffId : "(chưa có)";
    }

    // Đã có người khảo sát là ASSIGNED, chưa có là PENDING (qua ảnh cũng vậy, không cần lịch)
    private SurveyStatus resolveScheduledStatus(BookingSurvey survey) {
        return survey.hasSurveyor() ? SurveyStatus.ASSIGNED : SurveyStatus.PENDING;
    }
}
