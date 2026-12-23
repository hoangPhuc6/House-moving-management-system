package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.inventory.dto.request.ConfirmMaterialSlipReturnRequest;
import com.example.house_moving_service.modules.inventory.dto.request.CreateMaterialSlipRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipFilterRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipLineRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipLinesRequest;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipResponse;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipSuggestionResponse;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipSummaryResponse;
import com.example.house_moving_service.modules.inventory.dto.response.PendingSlipBookingResponse;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlip;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlipLine;
import com.example.house_moving_service.modules.inventory.enums.InventoryTxnType;
import com.example.house_moving_service.modules.inventory.enums.MaterialSlipStatus;
import com.example.house_moving_service.modules.inventory.event.MaterialSlipReturnedEvent;
import com.example.house_moving_service.modules.inventory.mapper.MaterialSlipMapper;
import com.example.house_moving_service.modules.inventory.repository.InventoryItemRepository;
import com.example.house_moving_service.modules.inventory.repository.MaterialSlipRepository;
import com.example.house_moving_service.modules.inventory.repository.specification.MaterialSlipSpecification;
import com.example.house_moving_service.modules.inventory.service.MaterialSlipService;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import com.example.house_moving_service.modules.quotation.dto.response.EffectiveQuotation;
import com.example.house_moving_service.modules.quotation.service.QuotationLookupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Phiếu vật tư phía quản lý kho. Thứ tự khóa: đơn (lập phiếu) → phiếu (FOR UPDATE) → hàng kho theo id tăng dần.
 * Khóa và kiểm hết mọi món trước rồi mới ghi sổ, để một món lỗi thì cả request không ghi gì.
 * Ghi chú phiếu chỉ nối thêm, mỗi bước một dòng có nhãn (MaterialSlipChecks.appendNote), không bước nào ghi đè bước trước.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MaterialSlipServiceImpl implements MaterialSlipService {

    // Đã cọc (chờ xếp lịch) hoặc đã gán đội: chưa cọc thì chưa xuất kho, đã chạy chuyến thì quá muộn
    static final Set<BookingStatus> ELIGIBLE_BOOKING_STATUSES =
            EnumSet.of(BookingStatus.QUOTED_PENDING_SCHEDULE, BookingStatus.ASSIGNED);
    // Xuất thêm: Leader đang giữ hàng
    private static final Set<MaterialSlipStatus> ADDITIONAL_ISSUE_STATUSES =
            EnumSet.of(MaterialSlipStatus.RECEIVED, MaterialSlipStatus.RETURN_PENDING);
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    private static final Sort PENDING_BOOKING_SORT = Sort.by(Sort.Order.asc("desiredStartAt"), Sort.Order.asc("id"));

    private final MaterialSlipRepository slipRepository;
    private final InventoryItemRepository itemRepository;
    private final InventoryLedger inventoryLedger;
    private final BookingWorkflowService bookingWorkflowService;
    private final QuotationLookupService quotationLookupService;
    private final UserLookupService userLookupService;
    private final MaterialSlipMapper slipMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    /** Kết quả khớp vật tư trên báo giá với hàng kho: itemId → số lượng (id tăng dần), và dòng không khớp. */
    private record QuotationMatch(Map<Integer, Integer> quantities, Map<Integer, InventoryItem> items,
                                  List<MaterialSlipSuggestionResponse.Unmatched> unmatched) {
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MaterialSlipResponse create(Integer bookingId, CreateMaterialSlipRequest request, Long actorUserId) {
        // Khóa đơn để hai lần lập phiếu cùng lúc không cùng qua bước kiểm "chưa có phiếu", và chặn hủy đơn chen giữa
        BookingSnapshot snapshot = bookingWorkflowService.lockForUpdate(bookingId);
        Booking booking = bookingWorkflowService.getReference(bookingId);
        if (booking.getServiceMode() != ServiceMode.FULL_PACKAGE) {
            throw new AppException(ErrorCode.ERR_SLIP_BOOKING_NOT_ELIGIBLE,
                    "chỉ đơn trọn gói (FULL_PACKAGE) mới có phiếu vật tư");
        }
        if (!ELIGIBLE_BOOKING_STATUSES.contains(snapshot.status())) {
            throw new AppException(ErrorCode.ERR_SLIP_BOOKING_NOT_ELIGIBLE,
                    "đơn đang ở trạng thái " + snapshot.status());
        }
        EffectiveQuotation quotation = requireEffectiveQuotation(bookingId);
        if (slipRepository.existsByBookingId(bookingId)) {
            throw new AppException(ErrorCode.ERR_SLIP_ALREADY_EXISTS, bookingId);
        }

        CreateMaterialSlipRequest req = request != null ? request : new CreateMaterialSlipRequest();
        // itemId → issued, id tăng dần (thứ tự khóa)
        Map<Integer, Integer> quantities = req.getLines() != null && !req.getLines().isEmpty()
                ? fromRequest(req.getLines())
                : fromQuotation(quotation);
        if (quantities.isEmpty()) {
            throw new AppException(ErrorCode.ERR_SLIP_BOOKING_NOT_ELIGIBLE,
                    "báo giá không có vật tư để xuất; gửi danh sách dòng để lập phiếu");
        }

        // Khóa và kiểm hết mọi món trước (id tăng dần) rồi mới ghi
        Map<Integer, InventoryItem> items = lockForIssue(quantities);

        LocalDateTime now = LocalDateTime.now(clock);
        MaterialSlip slip = MaterialSlip.builder()
                .booking(booking)
                .status(MaterialSlipStatus.PREPARED)
                .createdBy(userLookupService.getUserReference(actorUserId))
                .createdAt(now)
                .build();
        MaterialSlipChecks.appendNote(slip, MaterialSlipChecks.TAG_CREATED, actorUserId, req.getNote(), now);
        quantities.forEach((itemId, qty) -> slip.getLines().add(MaterialSlipLine.builder()
                .slip(slip)
                .item(items.get(itemId))
                .issued(qty)
                .build()));
        MaterialSlip saved = slipRepository.save(slip);

        quantities.forEach((itemId, qty) -> postOut(saved, itemId, qty, actorUserId));

        log.info("Material slip id: {} created for booking id: {} with {} line(s) by user {}",
                saved.getId(), bookingId, quantities.size(), actorUserId);
        return slipMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public MaterialSlipSuggestionResponse suggest(Integer bookingId) {
        EffectiveQuotation quotation = requireEffectiveQuotation(bookingId);
        QuotationMatch match = matchQuotation(quotation);
        List<MaterialSlipSuggestionResponse.Line> lines = new ArrayList<>();
        match.quantities().forEach((itemId, qty) -> {
            InventoryItem item = match.items().get(itemId);
            lines.add(MaterialSlipSuggestionResponse.Line.builder()
                    .inventoryItemId(itemId)
                    .itemName(item.getName())
                    .unit(item.getUnit())
                    .kind(item.getKind())
                    .quantity(qty)
                    .currentStock(item.getStock())
                    .active(Boolean.TRUE.equals(item.getIsActive()))
                    .build());
        });
        return MaterialSlipSuggestionResponse.builder()
                .bookingId(bookingId)
                .quotationId(quotation.id())
                .lines(lines)
                .unmatched(match.unmatched())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PendingSlipBookingResponse> findPendingBookings(Pageable pageable) {
        Pageable sorted = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), PENDING_BOOKING_SORT);
        return PageResponse.from(slipRepository
                .findBookingsWithoutSlip(ServiceMode.FULL_PACKAGE, ELIGIBLE_BOOKING_STATUSES, sorted)
                .map(b -> PendingSlipBookingResponse.builder()
                        .bookingId(b.getId())
                        .bookingCode(b.getBookingCode())
                        .status(b.getStatus())
                        .desiredStartAt(b.getDesiredStartAt())
                        .contactName(b.getContactName())
                        .build()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MaterialSlipResponse replaceLines(Integer slipId, MaterialSlipLinesRequest request, Long actorUserId) {
        MaterialSlip slip = lockSlip(slipId);
        MaterialSlipChecks.requireStatus(slip, MaterialSlipStatus.PREPARED);
        Map<Integer, Integer> target = fromRequest(request.getLines());

        Map<Integer, MaterialSlipLine> current = linesByItem(slip);
        Set<Integer> itemIds = new TreeSet<>(current.keySet());
        itemIds.addAll(target.keySet());

        // Chênh lệch từng món: > 0 xuất thêm (OUT), < 0 trả về kho (RETURN)
        Map<Integer, Integer> diffs = new TreeMap<>();
        for (Integer itemId : itemIds) {
            int oldQty = current.containsKey(itemId) ? current.get(itemId).getIssued() : 0;
            int diff = target.getOrDefault(itemId, 0) - oldQty;
            if (diff != 0) {
                diffs.put(itemId, diff);
            }
        }

        // Khóa hết món có đổi (id tăng dần); chỉ món tăng mới cần đang hoạt động và đủ tồn
        Map<Integer, InventoryItem> items = new HashMap<>();
        diffs.forEach((itemId, diff) -> {
            InventoryItem item = inventoryLedger.lockItem(itemId);
            if (diff > 0) {
                InventoryRequestChecks.requireActive(item);
                inventoryLedger.requireAvailable(item, diff);
            }
            items.put(itemId, item);
        });

        for (Map.Entry<Integer, Integer> entry : diffs.entrySet()) {
            Integer itemId = entry.getKey();
            int newQty = target.getOrDefault(itemId, 0);
            MaterialSlipLine line = current.get(itemId);
            if (newQty == 0) {
                slip.getLines().remove(line);
            } else if (line != null) {
                line.setIssued(newQty);
            } else {
                slip.getLines().add(MaterialSlipLine.builder().slip(slip).item(items.get(itemId)).issued(newQty)
                        .build());
            }
        }
        LocalDateTime now = LocalDateTime.now(clock);
        MaterialSlipChecks.appendNote(slip, MaterialSlipChecks.TAG_LINES_UPDATED, actorUserId, request.getNote(), now);
        MaterialSlip saved = slipRepository.saveAndFlush(slip);

        diffs.forEach((itemId, diff) -> {
            if (diff > 0) {
                postOut(saved, itemId, diff, actorUserId);
            } else {
                postReturn(saved, itemId, -diff, actorUserId);
            }
        });

        log.info("Material slip id: {} lines replaced, {} item(s) changed by user {}",
                slip.getId(), diffs.size(), actorUserId);
        return slipMapper.toResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MaterialSlipResponse issueAdditional(Integer slipId, MaterialSlipLinesRequest request, Long actorUserId) {
        MaterialSlip slip = lockSlip(slipId);
        if (!ADDITIONAL_ISSUE_STATUSES.contains(slip.getStatus())) {
            throw new AppException(ErrorCode.ERR_SLIP_INVALID_STATUS,
                    "phiếu đang " + slip.getStatus() + ", chỉ xuất thêm khi RECEIVED hoặc RETURN_PENDING");
        }
        Map<Integer, Integer> quantities = fromRequest(request.getLines());
        Map<Integer, InventoryItem> items = lockForIssue(quantities);

        // Mỗi món một dòng: món đã có thì tăng issued của dòng cũ
        Map<Integer, MaterialSlipLine> current = linesByItem(slip);
        quantities.forEach((itemId, qty) -> {
            MaterialSlipLine line = current.get(itemId);
            if (line != null) {
                line.setIssued(line.getIssued() + qty);
                // Số Leader đã khai tính trên số xuất cũ, không còn đúng: Admin phải đếm lại dòng này
                line.setReturned(null);
            } else {
                slip.getLines().add(MaterialSlipLine.builder().slip(slip).item(items.get(itemId)).issued(qty).build());
            }
        });
        LocalDateTime now = LocalDateTime.now(clock);
        MaterialSlipChecks.appendNote(slip, MaterialSlipChecks.TAG_ADDITIONAL_ISSUE, actorUserId, request.getNote(),
                now);
        MaterialSlip saved = slipRepository.saveAndFlush(slip);

        quantities.forEach((itemId, qty) -> postOut(saved, itemId, qty, actorUserId));

        log.info("Material slip id: {} additional issue of {} item(s) by user {}",
                slip.getId(), quantities.size(), actorUserId);
        return slipMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MaterialSlipSummaryResponse> search(MaterialSlipFilterRequest filter, Pageable pageable) {
        Pageable sorted = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), DEFAULT_SORT);
        return PageResponse.from(slipRepository.findAll(MaterialSlipSpecification.filter(filter), sorted)
                .map(slipMapper::toSummary));
    }

    @Override
    @Transactional(readOnly = true)
    public MaterialSlipResponse getById(Integer slipId) {
        return slipMapper.toResponse(slipRepository.findWithBookingById(slipId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SLIP_NOT_FOUND, slipId)));
    }

    @Override
    @Transactional(readOnly = true)
    public MaterialSlipResponse getByBooking(Integer bookingId) {
        return slipMapper.toResponse(slipRepository.findWithBookingByBookingId(bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SLIP_NOT_FOUND, "đơn " + bookingId)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MaterialSlipResponse confirmReturn(Integer slipId, ConfirmMaterialSlipReturnRequest request,
                                              Long actorUserId) {
        // Khóa phiếu trước, khóa xong mới kiểm trạng thái
        MaterialSlip slip = lockSlip(slipId);
        // Đơn hủy sau khi Leader đã nhận hàng: chuyến không còn Leader để khai trả, Admin đếm và kiểm nhận thẳng
        boolean cancelledWhileHeld = slip.getStatus() == MaterialSlipStatus.RECEIVED
                && slip.getBooking().getStatus() == BookingStatus.CANCELLED;
        if (!cancelledWhileHeld) {
            MaterialSlipChecks.requireStatus(slip, MaterialSlipStatus.RETURN_PENDING);
        }

        ConfirmMaterialSlipReturnRequest req = request != null ? request : new ConfirmMaterialSlipReturnRequest();
        // Số Leader đã khai, để biết dòng nào Admin đếm khác
        Map<Integer, Integer> declared = new HashMap<>();
        slip.getLines().forEach(line -> declared.put(line.getId(), line.getReturned()));
        if (req.getLines() != null && !req.getLines().isEmpty()) {
            MaterialSlipChecks.applyReturned(slip, req.getLines());
        }
        MaterialSlipChecks.requireAllDeclared(slip);

        // Dụng cụ thiếu theo đúng số Leader khai đã có biên bản của Leader (bắt buộc lúc khai trả). Số Admin đếm
        // khác số khai thì biên bản phải nằm trong chính request này; không lấy ghi chú cũ của phiếu
        boolean newToolLoss = slip.getLines().stream().anyMatch(line -> MaterialSlipChecks.isToolLost(line)
                && !Objects.equals(declared.get(line.getId()), line.getReturned()));
        String reportNote = InventoryRequestChecks.trimToNull(req.getNote());
        MaterialSlipChecks.requireLossReport(newToolLoss, reportNote);

        // Hàng kho theo id tăng dần; Ledger khóa từng món khi ghi
        List<MaterialSlipLine> returning = slip.getLines().stream()
                .filter(line -> line.getReturned() > 0)
                .sorted(Comparator.comparing((MaterialSlipLine line) -> line.getItem().getId()))
                .toList();
        for (MaterialSlipLine line : returning) {
            postReturn(slip, line.getItem().getId(), line.getReturned(), actorUserId);
        }

        LocalDateTime now = LocalDateTime.now(clock);
        MaterialSlipChecks.appendNote(slip, MaterialSlipChecks.TAG_CONFIRM_RETURN, actorUserId, reportNote, now);
        slip.setStatus(MaterialSlipStatus.RETURNED);
        slip.setReturnedBy(userLookupService.getUserReference(actorUserId));
        slip.setReturnedAt(now);
        MaterialSlip saved = slipRepository.save(slip);

        Integer bookingId = slip.getBooking().getId();
        eventPublisher.publishEvent(new MaterialSlipReturnedEvent(bookingId, slip.getId(), actorUserId));
        log.info("Material slip id: {} of booking id: {} RETURN_PENDING -> RETURNED, {} line(s) restocked by user {}",
                slip.getId(), bookingId, returning.size(), actorUserId);
        return slipMapper.toResponse(saved);
    }

    private MaterialSlip lockSlip(Integer slipId) {
        return slipRepository.findByIdForUpdate(slipId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SLIP_NOT_FOUND, slipId));
    }

    private EffectiveQuotation requireEffectiveQuotation(Integer bookingId) {
        return quotationLookupService.findEffective(bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SLIP_BOOKING_NOT_ELIGIBLE,
                        "đơn chưa có báo giá được chấp nhận (ACCEPTED)"));
    }

    private static Map<Integer, MaterialSlipLine> linesByItem(MaterialSlip slip) {
        Map<Integer, MaterialSlipLine> byItem = new HashMap<>();
        slip.getLines().forEach(line -> byItem.put(line.getItem().getId(), line));
        return byItem;
    }

    // Khóa (id tăng dần) và kiểm mọi món sắp xuất: đang hoạt động, đủ tồn
    private Map<Integer, InventoryItem> lockForIssue(Map<Integer, Integer> quantities) {
        Map<Integer, InventoryItem> items = new LinkedHashMap<>();
        quantities.forEach((itemId, qty) -> {
            InventoryItem item = inventoryLedger.lockItem(itemId);
            InventoryRequestChecks.requireActive(item);
            inventoryLedger.requireAvailable(item, qty);
            items.put(itemId, item);
        });
        return items;
    }

    // booking của giao dịch lấy từ phiếu
    private void postOut(MaterialSlip slip, Integer itemId, int qty, Long actorUserId) {
        inventoryLedger.post(InventoryLedger.Entry.builder()
                .itemId(itemId)
                .type(InventoryTxnType.OUT)
                .delta(-qty)
                .bookingId(slip.getBooking().getId())
                .slipId(slip.getId())
                .actorUserId(actorUserId)
                .build());
    }

    private void postReturn(MaterialSlip slip, Integer itemId, int qty, Long actorUserId) {
        inventoryLedger.post(InventoryLedger.Entry.builder()
                .itemId(itemId)
                .type(InventoryTxnType.RETURN)
                .delta(qty)
                .bookingId(slip.getBooking().getId())
                .slipId(slip.getId())
                .actorUserId(actorUserId)
                .build());
    }

    // Dòng Admin gửi: không trùng món, số lượng > 0; itemId tăng dần
    private static Map<Integer, Integer> fromRequest(List<MaterialSlipLineRequest> lines) {
        InventoryRequestChecks.requireDistinct(
                lines.stream().map(MaterialSlipLineRequest::getInventoryItemId).toList(), "inventoryItemId");
        Map<Integer, Integer> quantities = new TreeMap<>();
        for (MaterialSlipLineRequest line : lines) {
            InventoryRequestChecks.requirePositiveQuantity(line.getQuantity());
            quantities.put(line.getInventoryItemId(), line.getQuantity());
        }
        return quantities;
    }

    /**
     * Lập phiếu từ báo giá. Vật tư ngoài danh mục (không có serviceId) không xuất kho được, bỏ qua. Dịch vụ chưa gắn
     * hàng kho thì báo lỗi để Admin gắn hàng hoặc gửi dòng thủ công, không lặng lẽ xuất thiếu.
     */
    private Map<Integer, Integer> fromQuotation(EffectiveQuotation quotation) {
        QuotationMatch match = matchQuotation(quotation);
        for (MaterialSlipSuggestionResponse.Unmatched unmatched : match.unmatched()) {
            if (unmatched.serviceId() != null) {
                throw new AppException(ErrorCode.ERR_SLIP_BOOKING_NOT_ELIGIBLE,
                        "vật tư '" + unmatched.itemName() + "' trên báo giá chưa gắn hàng kho");
            }
            log.warn("Quotation id: {} material line '{}' is off-catalog, not issued from stock",
                    quotation.id(), unmatched.itemName());
        }
        return match.quantities();
    }

    /**
     * Dòng vật tư (MATERIAL) trên báo giá → hàng kho cùng service_id, cộng dồn theo dịch vụ, làm tròn lên số nguyên.
     * Dòng không có serviceId hoặc dịch vụ chưa gắn hàng kho thì vào unmatched.
     */
    private QuotationMatch matchQuotation(EffectiveQuotation quotation) {
        Map<Integer, BigDecimal> byService = new LinkedHashMap<>();
        Map<Integer, String> serviceNames = new LinkedHashMap<>();
        List<MaterialSlipSuggestionResponse.Unmatched> unmatched = new ArrayList<>();
        for (EffectiveQuotation.Line line : quotation.lines()) {
            if (line.category() != QuoteItemCategory.MATERIAL || line.quantity() == null
                    || line.quantity().signum() <= 0) {
                continue;
            }
            if (line.serviceId() == null) {
                unmatched.add(new MaterialSlipSuggestionResponse.Unmatched(null, line.itemName(), line.quantity()));
                continue;
            }
            byService.merge(line.serviceId(), line.quantity(), BigDecimal::add);
            serviceNames.putIfAbsent(line.serviceId(), line.itemName());
        }

        Map<Integer, InventoryItem> itemsByService = byService.isEmpty() ? Map.of()
                : itemRepository.findAllByServiceIdIn(byService.keySet()).stream()
                .collect(Collectors.toMap(item -> item.getService().getId(), Function.identity()));
        Map<Integer, Integer> quantities = new TreeMap<>();
        Map<Integer, InventoryItem> items = new HashMap<>();
        byService.forEach((serviceId, qty) -> {
            InventoryItem item = itemsByService.get(serviceId);
            if (item == null) {
                unmatched.add(new MaterialSlipSuggestionResponse.Unmatched(serviceId, serviceNames.get(serviceId),
                        qty));
                return;
            }
            quantities.merge(item.getId(), qty.setScale(0, RoundingMode.CEILING).intValueExact(), Integer::sum);
            items.put(item.getId(), item);
        });
        return new QuotationMatch(quantities, items, unmatched);
    }
}
