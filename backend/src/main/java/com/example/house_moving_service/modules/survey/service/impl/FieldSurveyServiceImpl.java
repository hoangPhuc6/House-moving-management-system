package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.RouteAccessInfo;
import com.example.house_moving_service.modules.booking.dto.response.BookingItemSnapshot;
import com.example.house_moving_service.modules.booking.dto.response.BookingRouteResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.quotation.dto.request.DraftItemCommand;
import com.example.house_moving_service.modules.quotation.dto.request.DraftItemSeed;
import com.example.house_moving_service.modules.quotation.service.QuotationDraftService;
import com.example.house_moving_service.modules.survey.config.SurveyProperties;
import com.example.house_moving_service.modules.survey.dto.request.CompleteSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.FailSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.LocationAccessRequest;
import com.example.house_moving_service.modules.survey.dto.request.RouteAccessRequest;
import com.example.house_moving_service.modules.survey.dto.request.SurveyItemRequest;
import com.example.house_moving_service.modules.survey.dto.response.FieldSurveyResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveySummaryResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.mapper.SurveyMapper;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.modules.survey.service.FieldSurveyService;
import com.example.house_moving_service.modules.survey.util.SurveyAuditAction;
import com.example.house_moving_service.modules.survey.service.SurveyManagementService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
@Slf4j
@RequiredArgsConstructor
public class FieldSurveyServiceImpl implements FieldSurveyService {

    private static final int DEFAULT_RANGE_DAYS = 7;
    private static final int MAX_RANGE_DAYS = 31;
    private static final Set<BookingStatus> CLOSED_BOOKING_STATUSES = EnumSet.of(BookingStatus.CANCELLED, BookingStatus.PENDING_PAYMENT_OR_CLAIM, BookingStatus.COMPLETED);

    private final BookingSurveyRepository bookingSurveyRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final QuotationDraftService quotationDraftService;
    private final SurveyItemRepository surveyItemRepository;
    private final SurveyManagementService surveyManagementService;
    private final SurveyMapper surveyMapper;
    private final SurveyProperties surveyProperties;
    private final BookingAuditLogger bookingAuditLogger;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<SurveySummaryResponse> getMySurveys(Long userId, LocalDate from, LocalDate to, SurveyStatus status) {
        LocalDate fromDate = from != null ? from : LocalDate.now(clock);
        LocalDate toDate = to != null ? to : fromDate.plusDays(DEFAULT_RANGE_DAYS);
        if (toDate.isBefore(fromDate)) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "ngày kết thúc phải từ ngày bắt đầu trở đi");
        }
        if (ChronoUnit.DAYS.between(fromDate, toDate) > MAX_RANGE_DAYS) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "chỉ xem tối đa " + MAX_RANGE_DAYS + " ngày mỗi lần");
        }

        Set<SurveyStatus> statuses = status != null ? EnumSet.of(status) : EnumSet.allOf(SurveyStatus.class);
        return bookingSurveyRepository.findByStaffAndDateRange(userId, fromDate, toDate, statuses).stream()
                .map(surveyMapper::toSummary)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public FieldSurveyResponse getMySurvey(Integer id, Long userId) {
        BookingSurvey survey = loadOwned(id, userId);
        return toFieldResponse(survey, bookingWorkflowService.getSnapshot(survey.getBooking().getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FieldSurveyResponse start(Integer id, Long userId) {
        BookingSurvey survey = loadOwnedForUpdate(id, userId);
        if (survey.getStatus() != SurveyStatus.ASSIGNED) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        Integer bookingId = survey.getBooking().getId();
        BookingSnapshot booking = bookingWorkflowService.getSnapshot(bookingId);
        if (CLOSED_BOOKING_STATUSES.contains(booking.status())) {
            throw new AppException(ErrorCode.ERR_SURVEY_BOOKING_INVALID_STATUS);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        ensureCanStartAt(survey, now);

        survey.setStatus(SurveyStatus.ASSIGNED);
        bookingSurveyRepository.saveAndFlush(survey);

        // Trạng thái mới không có bước "đang khảo sát": đơn vẫn NEW_PENDING_SURVEY nên changeStatus bỏ qua
        // TODO(M4): bỏ lời gọi này; bước khảo sát lấy từ booking_surveys.status
        bookingWorkflowService.changeStatus(bookingId, EnumSet.of(BookingStatus.NEW_PENDING_SURVEY),
                BookingStatus.NEW_PENDING_SURVEY, userId, "Bắt đầu khảo sát (lịch #" + id + ")");
        // TODO(M5): đồ khảo sát nay ghi ở survey_items, không ghi vào bản nháp báo giá; báo giá lấy danh sách đồ
        // qua hàm của phần khảo sát. Bản nháp mở ở đây chỉ còn để không vỡ luồng báo giá cũ
        List<DraftItemSeed> seeds = bookingWorkflowService.getItems(bookingId).stream()
                .map(FieldSurveyServiceImpl::toSeed)
                .toList();
        quotationDraftService.openDraftForSurvey(bookingId, id, userId, seeds);

        log.info("Survey id: {} started by mover id: {} at {}", id, userId, now);
        return toFieldResponse(survey, bookingWorkflowService.getSnapshot(bookingId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyItemResponse addItem(Integer id, SurveyItemRequest request, Long userId) {
        BookingSurvey survey = loadInProgress(id, userId);
        SurveyItem item = SurveyItem.builder().survey(survey).build();
        apply(item, request);
        SurveyItem saved = surveyItemRepository.saveAndFlush(item);
        log.info("Mover id: {} added item id: {} to survey id: {}", userId, saved.getId(), id);
        return surveyMapper.toItemResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyItemResponse updateItem(Integer id, Integer itemId, SurveyItemRequest request, Long userId) {
        loadInProgress(id, userId);
        SurveyItem item = findItem(id, itemId);
        apply(item, request);
        return surveyMapper.toItemResponse(surveyItemRepository.saveAndFlush(item));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteItem(Integer id, Integer itemId, Long userId) {
        loadInProgress(id, userId);
        surveyItemRepository.delete(findItem(id, itemId));
        log.info("Mover id: {} deleted item id: {} of survey id: {}", userId, itemId, id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FieldSurveyResponse updateRouteAccess(Integer id, RouteAccessRequest request, Long userId) {
        BookingSurvey survey = loadInProgress(id, userId);
        Integer bookingId = survey.getBooking().getId();
        BookingRouteResponse route = bookingWorkflowService.getRoute(bookingId);

        RouteAccessInfo oldPickup = route.getPickupAccess();
        RouteAccessInfo oldDropoff = route.getDropoffAccess();
        RouteAccessInfo newPickup = toAccessInfo(request.getPickup());
        RouteAccessInfo newDropoff = toAccessInfo(request.getDropoff());
        boolean pickupChanged = !newPickup.equals(oldPickup);
        boolean dropoffChanged = !newDropoff.equals(oldDropoff);

        if (pickupChanged || dropoffChanged) {
            // null = giữ nguyên đầu đó
            bookingWorkflowService.updateRouteAccess(bookingId,
                    pickupChanged ? newPickup : null, dropoffChanged ? newDropoff : null);
            bookingAuditLogger.log(bookingId, userId, SurveyAuditAction.SURVEY_ROUTE_UPDATED,
                    "Lấy hàng: " + describeChange(pickupChanged, oldPickup, newPickup)
                            + "; Giao hàng: " + describeChange(dropoffChanged, oldDropoff, newDropoff));
            log.info("Mover id: {} updated route access of booking id: {} (survey id: {})", userId, bookingId, id);
        }
        return toFieldResponse(survey, bookingWorkflowService.getSnapshot(bookingId));
    }

    private static RouteAccessInfo toAccessInfo(LocationAccessRequest access) {
        String extraNote = access.getExtraNote() != null && !access.getExtraNote().isBlank()
                ? access.getExtraNote().trim()
                : null;
        return new RouteAccessInfo(access.getFloorNumber(), access.getHasElevator(), access.getWalkingDistanceMeters(), extraNote);
    }

    private static String describeChange(boolean changed, RouteAccessInfo oldValue, RouteAccessInfo newValue) {
        return changed ? describeAccess(oldValue) + " → " + describeAccess(newValue) : "(không đổi)";
    }

    // Ghi đủ cả extraNote: ghi chú cũ khách gõ tự do (không đúng định dạng) nằm hết trong extraNote và sẽ bị ghi đè
    private static String describeAccess(RouteAccessInfo access) {
        if (access == null || RouteAccessInfo.EMPTY.equals(access)) {
            return "(chưa có)";
        }
        String text = "Tầng " + access.floorNumber() + ", " + (access.hasElevator() ? "có" : "không") + " thang máy, hẻm "
                + access.walkingDistanceMeters() + "m";
        return access.extraNote() != null ? text + " (" + access.extraNote() + ")" : text;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FieldSurveyResponse complete(Integer id, CompleteSurveyRequest request, Long userId) {
        BookingSurvey survey = loadInProgress(id, userId);
        if (surveyItemRepository.countBySurveyId(id) == 0) {
            throw new AppException(ErrorCode.ERR_SURVEY_RESULT_INCOMPLETE, "chưa có đồ đạc");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        survey.setStatus(SurveyStatus.SUBMITTED);
        bookingSurveyRepository.saveAndFlush(survey);
        String resultNote = request != null ? request.getResultNote() : null;
        bookingAuditLogger.log(survey.getBooking().getId(), userId, SurveyAuditAction.SURVEY_SUBMITTED,
                resultNote != null && !resultNote.isBlank()
                        ? "Lịch #" + id + ": " + resultNote.trim()
                        : "Lịch #" + id);

        // Booking giữ SURVEYING; module quotation chuyển QUOTED khi gửi báo giá cho khách
        log.info("Survey id: {} completed by mover id: {} at {}", id, userId, now);
        return toFieldResponse(survey, bookingWorkflowService.getSnapshot(survey.getBooking().getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FieldSurveyResponse fail(Integer id, FailSurveyRequest request, Long userId) {
        BookingSurvey survey = loadOwnedForUpdate(id, userId);
        surveyManagementService.fail(id, request, userId);
        return toFieldResponse(survey, bookingWorkflowService.getSnapshot(survey.getBooking().getId()));
    }

    // Món đồ phải thuộc đúng lần khảo sát này (chống truyền id món đồ của lần khảo sát khác)
    private SurveyItem findItem(Integer surveyId, Integer itemId) {
        return surveyItemRepository.findByIdAndSurveyId(itemId, surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_ITEM_NOT_FOUND, itemId));
    }

    private static void apply(SurveyItem item, SurveyItemRequest request) {
        item.setItemName(request.getItemName().trim());
        item.setQuantity(request.getQuantity());
        item.setIsFragile(Boolean.TRUE.equals(request.getIsFragile()));
        item.setDisassemblyRequired(Boolean.TRUE.equals(request.getDisassemblyRequired()));
        item.setNote(request.getNote() != null && !request.getNote().isBlank() ? request.getNote().trim() : null);
    }

    // Lịch của mình, đã khóa, đang ASSIGNED: điều kiện chung của mọi thao tác ghi kết quả khảo sát
    // (đã SUBMITTED / CANCELLED thì khóa danh sách đồ)
    private BookingSurvey loadInProgress(Integer id, Long userId) {
        BookingSurvey survey = loadOwnedForUpdate(id, userId);
        if (survey.getStatus() != SurveyStatus.ASSIGNED) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        return survey;
    }

    // Chỉ trong ngày khảo sát, sớm nhất earlyStartMinutes phút trước giờ bắt đầu khung; bắt đầu muộn thì không chặn
    private void ensureCanStartAt(BookingSurvey survey, LocalDateTime now) {
        if (!survey.getSurveyDate().equals(now.toLocalDate())) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_DATE, "chỉ bắt đầu được trong ngày khảo sát");
        }
        LocalDateTime earliest = survey.getSurveyDate().atTime(survey.getTimeSlot().getStartTime())
                .minusMinutes(surveyProperties.getEarlyStartMinutes());
        if (now.isBefore(earliest)) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_DATE, "quá sớm so với giờ hẹn");
        }
    }

    private FieldSurveyResponse toFieldResponse(BookingSurvey survey, BookingSnapshot booking) {
        Integer bookingId = booking.id();
        return surveyMapper.toFieldResponse(survey, booking, bookingWorkflowService.getRoute(bookingId),
                surveyItemRepository.findAllBySurveyIdOrderByIdAsc(survey.getId()));
    }

    private static DraftItemSeed toSeed(BookingItemSnapshot item) {
        return new DraftItemSeed(item.id(), item.itemName(), item.quantity(), item.estimatedVolumeM3(),
                item.isFragile(), item.packingRequired(), item.disassemblyRequired(), item.note());
    }

    private BookingSurvey loadOwned(Integer id, Long userId) {
        BookingSurvey survey = bookingSurveyRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_NOT_FOUND, id));
        requireOwner(survey, userId);
        return survey;
    }

    private BookingSurvey loadOwnedForUpdate(Integer id, Long userId) {
        BookingSurvey survey = bookingSurveyRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_NOT_FOUND, id));
        requireOwner(survey, userId);
        return survey;
    }

    private void requireOwner(BookingSurvey survey, Long userId) {
        if (survey.getSurveyorUserId() == null || !survey.getSurveyorUserId().equals(userId)) {
            throw new AppException(ErrorCode.ERR_SURVEY_FORBIDDEN);
        }
    }

}
