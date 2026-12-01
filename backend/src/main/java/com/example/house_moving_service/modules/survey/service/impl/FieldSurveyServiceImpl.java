package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.quotation.dto.request.DraftItemCommand;
import com.example.house_moving_service.modules.survey.dto.request.FailSurveyRequest;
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
import com.example.house_moving_service.modules.survey.service.SurveyManagementService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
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

    private final BookingSurveyRepository bookingSurveyRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final SurveyItemRepository surveyItemRepository;
    private final SurveyManagementService surveyManagementService;
    private final SurveyMapper surveyMapper;
    private final SurveySummaryEnricher summaryEnricher;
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
        return summaryEnricher.enrich(bookingSurveyRepository.findByStaffAndDateRange(userId, fromDate, toDate, statuses).stream()
                .map(surveyMapper::toSummary)
                .toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<SurveySummaryResponse> getMyWork(Long userId) {
        return summaryEnricher.enrich(bookingSurveyRepository.findAssignedTo(userId, SurveyStatus.ASSIGNED).stream()
                .map(surveyMapper::toSummary)
                .toList());
    }

    @Override
    @Transactional(readOnly = true)
    public FieldSurveyResponse getMySurvey(Integer id, Long userId) {
        BookingSurvey survey = loadOwned(id, userId);
        return toFieldResponse(survey, bookingWorkflowService.getSnapshot(survey.getBooking().getId()));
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

    private FieldSurveyResponse toFieldResponse(BookingSurvey survey, BookingSnapshot booking) {
        Integer bookingId = booking.id();
        return surveyMapper.toFieldResponse(survey, booking, bookingWorkflowService.getRoute(bookingId),
                surveyItemRepository.findAllBySurveyIdOrderByIdAsc(survey.getId()));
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
