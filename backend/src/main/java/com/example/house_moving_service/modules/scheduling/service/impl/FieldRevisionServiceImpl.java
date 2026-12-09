package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.service.QuoteRevisionService;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateRevisionRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.RecordItemConditionRequest;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.service.FieldRevisionService;
import com.example.house_moving_service.modules.survey.dto.request.SurveyItemRequest;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.modules.survey.service.SurveyCrewService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class FieldRevisionServiceImpl implements FieldRevisionService {

    private final MovingScheduleRepository movingScheduleRepository;
    private final SurveyCrewService surveyCrewService;
    private final QuoteRevisionService quoteRevisionService;

    @Override
    @Transactional(readOnly = true)
    public List<SurveyItemResponse> getItems(Integer scheduleId, Long userId) {
        return surveyCrewService.getItemsForMoving(requireLeaderBooking(scheduleId, userId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyItemResponse recordCondition(Integer scheduleId, Integer itemId, RecordItemConditionRequest request,
                                              Long userId) {
        Integer bookingId = requireLeaderBooking(scheduleId, userId);
        return surveyCrewService.recordCondition(bookingId, itemId, request.getStage(), request.getCondition(), userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QuotationResponse createRevision(Integer scheduleId, CreateRevisionRequest request, Long userId) {
        Integer bookingId = requireLeaderBooking(scheduleId, userId);
        // Khóa dòng chuyến trước khi xét giai đoạn: bắt đầu chuyến / chuyển field_stage chờ tới khi bản phát sinh lưu
        // xong. Thứ tự khóa chuyến → đơn (revise khóa đơn), giống bắt đầu chuyến
        FieldStage stage = movingScheduleRepository.lockFieldStageById(scheduleId)
                .map(FieldStage::valueOf)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId));
        if (!FieldStage.AT_PICKUP_BEFORE_WORK.contains(stage)) {
            log.warn("Reject revision for booking id: {}, field stage is {}", bookingId, stage);
            throw new AppException(ErrorCode.ERR_MOVING_INVALID_STATUS);
        }
        QuoteChanges changes = toChanges(request);
        if (!hasPriceChange(changes)) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "bản phát sinh phải có ít nhất một thay đổi về giá");
        }

        // Lập bản phát sinh trước (khóa đơn), rồi mới thêm đồ: cùng thứ tự khóa với các luồng khác của đơn
        List<CreateRevisionRequest.NewItem> newItems = request.getNewItems() == null ? List.of() : request.getNewItems();
        QuotationResponse revision = quoteRevisionService.revise(bookingId, changes, userId,
                noteWithItems(request.getNote(), newItems));
        newItems.forEach(item -> surveyCrewService.addExtraItem(bookingId, SurveyItemRequest.builder()
                .itemName(item.getItemName())
                .quantity(item.getQuantity())
                .isFragile(item.getIsFragile())
                .disassemblyRequired(item.getDisassemblyRequired())
                .note(item.getNote())
                .build(), item.getPickupCondition(), userId));

        log.info("Leader id: {} created revision version {} for booking id: {} (schedule id: {}, {} new items)",
                userId, revision.getVersion(), bookingId, scheduleId, newItems.size());
        return revision;
    }

    // Chuyến tồn tại và người gọi là Leader của chuyến; trả đơn của chuyến
    private Integer requireLeaderBooking(Integer scheduleId, Long userId) {
        Integer bookingId = movingScheduleRepository.findBookingIdById(scheduleId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId));
        if (userId == null || !movingScheduleRepository.isLeaderOfBooking(bookingId, userId)) {
            throw new AppException(ErrorCode.ERR_MOVING_NOT_SUPERVISOR);
        }
        return bookingId;
    }

    private static QuoteChanges toChanges(CreateRevisionRequest request) {
        return QuoteChanges.builder()
                .hours(request.getEstimatedHours())
                .hoursReason(trimToNull(request.getHoursReason()))
                .workers(request.getWorkers())
                .quantityChanges(request.getQuantityChanges() == null ? List.of() : request.getQuantityChanges().stream()
                        .map(c -> new QuoteChanges.QuantityChange(c.getLineIndex(), c.getQuantity()))
                        .toList())
                .materials(toServiceItems(request.getMaterials()))
                .extras(toServiceItems(request.getExtras()))
                .offCatalog(request.getOffCatalog() == null ? List.of() : request.getOffCatalog().stream()
                        .map(o -> PricingInput.OffCatalogItem.builder()
                                .name(o.getName())
                                .category(o.getCategory())
                                .unit(o.getUnit())
                                .quantity(o.getQuantity())
                                .unitPrice(o.getUnitPrice())
                                .note(o.getNote())
                                .build())
                        .toList())
                .build();
    }

    private static List<PricingInput.ServiceItem> toServiceItems(List<CreateRevisionRequest.ServiceLine> lines) {
        return lines == null ? List.of() : lines.stream()
                .map(s -> new PricingInput.ServiceItem(s.getServiceId(), s.getQuantity(), trimToNull(s.getNote())))
                .toList();
    }

    private static boolean hasPriceChange(QuoteChanges changes) {
        return changes.hours() != null || changes.workers() != null || !changes.quantityChanges().isEmpty()
                || !changes.materials().isEmpty() || !changes.extras().isEmpty() || !changes.offCatalog().isEmpty();
    }

    // Lý do + liệt kê đồ phát sinh, để khách thấy vì sao giá đổi
    private static String noteWithItems(String note, List<CreateRevisionRequest.NewItem> newItems) {
        String reason = trimToNull(note);
        if (newItems.isEmpty()) {
            return reason;
        }
        String items = newItems.stream()
                .map(i -> i.getItemName().trim() + " x" + i.getQuantity())
                .collect(Collectors.joining(", "));
        return (reason != null ? reason + ". " : "") + "Đồ phát sinh: " + items;
    }

    private static String trimToNull(String value) {
        return value != null && !value.isBlank() ? value.trim() : null;
    }
}
