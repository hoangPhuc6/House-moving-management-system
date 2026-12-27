package com.example.house_moving_service.modules.quotation.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingRouteResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.ActorRole;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.TruckOnlyOrder;
import com.example.house_moving_service.modules.pricing.engine.NoteFormat;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.config.PricingProperties;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import com.example.house_moving_service.modules.pricing.service.QuotePricingService;
import com.example.house_moving_service.modules.pricing.service.TruckOnlyEstimateService;
import com.example.house_moving_service.modules.quotation.dto.request.CreateQuoteRequest;
import com.example.house_moving_service.modules.quotation.dto.request.RejectQuotationRequest;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.dto.response.TripNeeds;
import com.example.house_moving_service.modules.quotation.entity.Quotation;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.quotation.repository.QuotationRepository;
import com.example.house_moving_service.modules.quotation.service.QuoteService;
import com.example.house_moving_service.modules.quotation.service.SurveyCompletionChecker;
import com.example.house_moving_service.modules.quotation.service.SurveyQuoteGateway;
import com.example.house_moving_service.modules.quotation.util.QuotationAuditAction;
import com.example.house_moving_service.modules.voucher.dto.VoucherDiscountRule;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@Slf4j
@RequiredArgsConstructor
public class QuoteServiceImpl implements QuoteService {

    /** Đơn trọn gói được gửi báo giá: lần đầu (chờ khảo sát) hoặc lập lại trước khi cọc. */
    private static final Set<BookingStatus> QUOTABLE_STATUSES =
            EnumSet.of(BookingStatus.NEW_PENDING_SURVEY, BookingStatus.SURVEYED_PENDING_CONFIRM);

    /** Đơn có báo giá và chưa kết thúc: khách chấp nhận / từ chối được (báo giá đầu, bản phát sinh, quyết toán). */
    private static final Set<BookingStatus> RESPONDABLE_STATUSES = EnumSet.of(
            BookingStatus.SURVEYED_PENDING_CONFIRM,
            BookingStatus.QUOTED_PENDING_SCHEDULE,
            BookingStatus.ASSIGNED,
            BookingStatus.IN_TRANSIT,
            BookingStatus.PENDING_PAYMENT_OR_CLAIM);

    /** Chỉ Điều phối / Admin được nhập giảm giá. */
    private static final Set<ActorRole> DISCOUNT_ROLES = EnumSet.of(ActorRole.COORDINATOR, ActorRole.ADMIN);

    private static final DateTimeFormatter START_FORMAT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    private final QuotationRepository quotationRepository;
    private final QuotationVersionWriter versionWriter;
    private final QuotationResponseAssembler responseAssembler;
    private final BookingWorkflowService bookingWorkflowService;
    private final BookingAuditLogger bookingAuditLogger;
    private final QuotePricingService quotePricingService;
    private final TruckOnlyEstimateService truckOnlyEstimateService;
    private final PricingSettingsProvider pricingSettingsProvider;
    private final SurveyCompletionChecker surveyCompletionChecker;
    private final SurveyQuoteGateway surveyQuoteGateway;
    private final QuoteVoucherDiscount quoteVoucherDiscount;
    private final QuoteSlotGuard quoteSlotGuard;
    private final PricingProperties pricingProperties;
    private final Clock clock;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QuotationResponse createQuote(Integer bookingId, CreateQuoteRequest request, Long actorUserId) {
        log.info("Creating full-package quote for booking id: {} by user: {}", bookingId, actorUserId);

        // 1. Khóa đơn rồi mới kiểm trạng thái: 2 người gửi cùng lúc thì người sau chờ, version không trùng
        BookingSnapshot snapshot = bookingWorkflowService.lockForUpdate(bookingId);
        Booking booking = bookingWorkflowService.getReference(bookingId);
        // Đơn thuê xe: hệ thống lập bản đầu lúc duyệt; ở đây chỉ báo giá lại sau khi khách thương lượng
        boolean truckOnly = booking.getServiceMode() == ServiceMode.TRUCK_ONLY;
        if (truckOnly ? snapshot.status() != BookingStatus.SURVEYED_PENDING_CONFIRM
                : !QUOTABLE_STATUSES.contains(snapshot.status())) {
            throw new AppException(ErrorCode.ERR_BOOKING_INVALID_STATUS);
        }
        LocalDateTime validUntil = validUntil(snapshot.desiredStartAt());

        // 2. Quyền: role đã chặn ở controller; nhân viên chỉ gửi cho đơn mình khảo sát (lần mới nhất);
        //    giảm giá chỉ Điều phối / Admin. Đơn có voucher: số giảm tính theo voucher, không giảm tay thêm
        ActorRole actorRole = bookingAuditLogger.resolveActorRole(actorUserId);
        if (actorRole == ActorRole.STAFF
                && (truckOnly || !surveyQuoteGateway.isLatestSurveyor(bookingId, actorUserId))) {
            throw new AppException(ErrorCode.ERR_FORBIDDEN);
        }
        VoucherDiscountRule voucher = quoteVoucherDiscount.ruleOf(snapshot).orElse(null);
        BigDecimal discount = request.getDiscountAmount() != null ? request.getDiscountAmount() : BigDecimal.ZERO;
        if (voucher != null && discount.signum() > 0) {
            throw new AppException(ErrorCode.ERR_PRICE_DISCOUNT_INVALID, "đơn đã áp voucher, không giảm tay thêm");
        }
        if (discount.signum() > 0 && !DISCOUNT_ROLES.contains(actorRole)) {
            throw new AppException(ErrorCode.ERR_FORBIDDEN);
        }

        // 3. Khảo sát lần mới nhất phải xong (đơn thuê xe không khảo sát)
        if (!truckOnly && !surveyCompletionChecker.isLatestSurveyCompleted(bookingId)) {
            throw new AppException(ErrorCode.ERR_SURVEY_RESULT_INCOMPLETE, "lần khảo sát mới nhất chưa hoàn tất");
        }

        // 4. Tính giá: km từ lộ trình (người lập chốt lại thì ghi vào lộ trình trước), còn lại từ người lập; có voucher thì số giảm tính từ tổng trước giảm
        //    (kiểm lại min_order_value), cọc vẫn do engine tính trên tổng sau giảm
        if (request.getDistanceKm() != null) {
            bookingWorkflowService.confirmDistance(bookingId, request.getDistanceKm(), actorUserId);
        }
        BookingRouteResponse route = bookingWorkflowService.getRoute(bookingId);
        PricingInput input = toPricingInput(request, route, discount);
        PricingResult result = voucher == null
                ? quotePricingService.price(input)
                : quotePricingService.price(input, quoteVoucherDiscount.discountOf(voucher));

        // Trùng giờ với đơn đã cọc khác mà hết xe / người thì chưa gửi: đổi giờ đi với khách hoặc đổi loại xe trước
        quoteSlotGuard.ensureFree(bookingId, snapshot.desiredStartAt(), needsOf(request));

        // 5. Chốt lần khảo sát mới nhất (SUBMITTED, khóa danh sách đồ và ảnh) trong transaction này, rồi lưu version
        //    mới ghi survey_id của lần đó (bản SENT / REJECTED cũ → SUPERSEDED)
        Integer surveyId = truckOnly ? null : surveyQuoteGateway.submitLatestSurvey(bookingId, actorUserId);
        Quotation quotation = versionWriter.saveNewVersion(bookingId, result, surveyId, actorUserId,
                validUntil, QuoteVoucherDiscount.noteWithReason(trimToNull(request.getNote()), voucher, result));

        // 6. Báo giá đầu: đơn sang chờ khách chốt và cọc; báo giá lại: giữ trạng thái, chỉ ghi nhật ký
        String detail = "Báo giá phiên bản " + quotation.getVersion() + ": " + NoteFormat.money(quotation.getFinalAmount())
                + " đ" + QuoteVoucherDiscount.auditSuffix(voucher, result);
        if (snapshot.status() == BookingStatus.NEW_PENDING_SURVEY) {
            bookingWorkflowService.transitionStatus(bookingId, BookingStatus.SURVEYED_PENDING_CONFIRM, actorUserId,
                    QuotationAuditAction.QUOTE_SENT, detail);
        } else {
            bookingAuditLogger.log(bookingId, actorUserId, QuotationAuditAction.QUOTE_SENT, detail + " (báo giá lại)");
        }

        return responseAssembler.toResponse(quotation);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QuotationResponse createSystemQuoteForTruckOnly(Integer bookingId, TruckOnlyOrder order, RouteDistances route) {
        // Đơn đã được khóa trong transaction duyệt; cùng hàm tính với lúc khách đặt nên giá khớp giá khách đã xem
        // Voucher khách giữ lúc đặt đơn trừ ngay vào báo giá hệ thống, tính như createQuote
        BookingSnapshot snapshot = bookingWorkflowService.getSnapshot(bookingId);
        VoucherDiscountRule voucher = quoteVoucherDiscount.ruleOf(snapshot).orElse(null);
        PricingResult result = voucher == null
                ? truckOnlyEstimateService.price(order, route)
                : truckOnlyEstimateService.price(order, route, quoteVoucherDiscount.discountOf(voucher));
        Quotation quotation = versionWriter.saveNewVersion(bookingId, result, null, null, validUntil(snapshot.desiredStartAt()),
                QuoteVoucherDiscount.noteWithReason(null, voucher, result));

        bookingAuditLogger.log(bookingId, null, QuotationAuditAction.QUOTE_SENT,
                "Báo giá hệ thống phiên bản " + quotation.getVersion() + ": "
                        + NoteFormat.money(quotation.getFinalAmount()) + " đ"
                        + QuoteVoucherDiscount.auditSuffix(voucher, result));
        log.info("Created system quote for truck-only booking id: {}, version {}", bookingId, quotation.getVersion());
        return responseAssembler.toResponse(quotation);
    }

    @Override
    @Transactional(readOnly = true)
    public List<QuotationResponse> getQuotations(Integer bookingId) {
        bookingWorkflowService.getSnapshot(bookingId);
        return responseAssembler.toResponses(quotationRepository.findAllByBookingIdOrderByVersionDesc(bookingId));
    }

    @Override
    @Transactional(readOnly = true)
    public QuotationResponse getQuotation(Integer bookingId, Integer quotationId) {
        return responseAssembler.toResponse(findQuotation(bookingId, quotationId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<QuotationResponse> getCustomerQuotations(Integer bookingId, Long currentUserId) {
        ensureOwner(bookingWorkflowService.getSnapshot(bookingId), currentUserId);
        return responseAssembler.toResponses(quotationRepository.findAllByBookingIdOrderByVersionDesc(bookingId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QuotationResponse acceptQuotation(Integer bookingId, Integer quotationId, Long currentUserId) {
        log.info("Customer {} accepting quotation {} of booking {}", currentUserId, quotationId, bookingId);
        ensureOwner(bookingWorkflowService.getSnapshot(bookingId), currentUserId);
        return accept(bookingId, quotationId, currentUserId, "Khách chấp nhận");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QuotationResponse acceptOnBehalf(Integer bookingId, Integer quotationId, Long adminUserId) {
        log.info("Admin {} accepting quotation {} of booking {} on behalf of customer", adminUserId, quotationId, bookingId);
        return accept(bookingId, quotationId, adminUserId, "Admin xác nhận thay khách");
    }

    private QuotationResponse accept(Integer bookingId, Integer quotationId, Long actorUserId, String who) {
        Quotation quotation = findRespondable(bookingId, quotationId, true);
        if (quotation.getValidUntil() != null && !quotation.getValidUntil().isAfter(LocalDateTime.now(clock))) {
            throw new AppException(ErrorCode.ERR_QUOTATION_EXPIRED);
        }
        // Bản trước cọc: đơn khác có thể vừa lấy mất xe trong lúc khách cân nhắc. Bản phát sinh thì đội đã đi rồi
        if (quotation.getValidUntil() != null && !quoteSlotGuard.shortagesOf(quotation).isEmpty()) {
            throw new AppException(ErrorCode.ERR_BOOKING_SLOT_FULL);
        }

        // Bản ACCEPTED trước (báo giá đầu khi chấp nhận bản phát sinh / quyết toán) hết hiệu lực
        List<Quotation> previous = quotationRepository.findAllByBookingIdAndStatusIn(bookingId,
                EnumSet.of(QuotationStatus.ACCEPTED));
        previous.forEach(q -> q.setStatus(QuotationStatus.SUPERSEDED));
        quotationRepository.saveAll(previous);

        quotation.setStatus(QuotationStatus.ACCEPTED);
        quotation.setAcceptedAt(LocalDateTime.now(clock));
        Quotation saved = quotationRepository.save(quotation);

        bookingWorkflowService.recordAcceptedQuote(bookingId, saved.getFinalAmount(), actorUserId);
        bookingAuditLogger.log(bookingId, actorUserId, QuotationAuditAction.QUOTE_ACCEPTED,
                who + " báo giá phiên bản " + saved.getVersion() + ": "
                        + NoteFormat.money(saved.getFinalAmount()) + " đ");
        // Voucher giảm hết: không có gì để cọc, chấp nhận là giữ lịch luôn (không thì đơn kẹt ở chờ cọc)
        if (saved.getValidUntil() != null && saved.getDepositRequired() != null && saved.getDepositRequired().signum() == 0) {
            bookingWorkflowService.transitionStatus(bookingId, BookingStatus.QUOTED_PENDING_SCHEDULE, actorUserId,
                    QuotationAuditAction.QUOTE_ACCEPTED, "Báo giá không cần cọc, chờ xếp xe");
        }
        log.info("Quotation id: {} (version {}) of booking id: {} accepted", saved.getId(), saved.getVersion(), bookingId);
        return responseAssembler.toResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QuotationResponse rejectQuotation(Integer bookingId, Integer quotationId,
                                             RejectQuotationRequest request, Long currentUserId) {
        log.info("Customer {} rejecting quotation {} of booking {}", currentUserId, quotationId, bookingId);
        ensureOwner(bookingWorkflowService.getSnapshot(bookingId), currentUserId);
        Quotation quotation = findRespondable(bookingId, quotationId, false);

        quotation.setStatus(QuotationStatus.REJECTED);
        Quotation saved = quotationRepository.save(quotation);

        // Đơn giữ trạng thái; bản phát sinh bị từ chối thì bản ACCEPTED trước vẫn hiệu lực
        String reason = request != null ? trimToNull(request.getReason()) : null;
        bookingAuditLogger.log(bookingId, currentUserId, QuotationAuditAction.QUOTE_REJECTED,
                "Khách từ chối báo giá phiên bản " + saved.getVersion() + (reason != null ? ": " + reason : ""));
        return responseAssembler.toResponse(saved);
    }

    /**
     * Báo giá phản hồi được (người gọi đã kiểm chủ đơn): đơn đang có báo giá; báo giá là version mới nhất và đang SENT.
     * Đơn được khóa để không chạy song song với job hết hạn hay lập version mới.
     *
     * @param accepting khi chấp nhận: bản lập trước khi cọc (có valid_until) chỉ chấp nhận được lúc đơn còn chờ cọc
     */
    private Quotation findRespondable(Integer bookingId, Integer quotationId, boolean accepting) {
        BookingSnapshot snapshot = bookingWorkflowService.lockForUpdate(bookingId);
        if (!RESPONDABLE_STATUSES.contains(snapshot.status())) {
            throw new AppException(ErrorCode.ERR_BOOKING_INVALID_STATUS);
        }
        Quotation quotation = findQuotation(bookingId, quotationId);
        Integer latestId = quotationRepository.findTopByBookingIdOrderByVersionDesc(bookingId)
                .map(Quotation::getId)
                .orElse(null);
        if (!Objects.equals(latestId, quotation.getId())) {
            throw new AppException(ErrorCode.ERR_QUOTATION_NOT_LATEST, quotation.getVersion());
        }
        if (quotation.getStatus() != QuotationStatus.SENT) {
            throw new AppException(ErrorCode.ERR_QUOTATION_INVALID_STATUS);
        }
        // Bản lập trước khi cọc tính cọc theo % và có hạn; đơn đã cọc theo bản trước thì chấp nhận bản này sẽ đổi
        // final_amount và làm sai số cọc đã thu. Sau cọc chỉ chấp nhận bản phát sinh / quyết toán (valid_until = null).
        if (accepting && quotation.getValidUntil() != null && snapshot.status() != BookingStatus.SURVEYED_PENDING_CONFIRM) {
            log.warn("Reject accepting pre-deposit quotation id: {} of booking id: {} in status {}",
                    quotation.getId(), bookingId, snapshot.status());
            throw new AppException(ErrorCode.ERR_QUOTATION_INVALID_STATUS);
        }
        return quotation;
    }

    private Quotation findQuotation(Integer bookingId, Integer quotationId) {
        return quotationRepository.findByIdAndBookingId(quotationId, bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_QUOTATION_NOT_FOUND, quotationId));
    }

    /**
     * Chống IDOR: chỉ chủ đơn. Dùng customerUserId của snapshot phần đặt đơn (cùng cách so của M3), nên khi M1 đổi
     * khóa customers chỉ phải sửa một chỗ ở phần đặt đơn.
     */
    private static void ensureOwner(BookingSnapshot snapshot, Long currentUserId) {
        if (snapshot.customerUserId() == null || !snapshot.customerUserId().equals(currentUserId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN);
        }
    }

    /**
     * Hạn chốt và cọc: quote_valid_hours kể từ bây giờ, nhưng luôn trước giờ xe đi min-lead-hours. Không có mốc sau thì
     * khách cọc được khi giờ đi đã qua, đơn không còn xếp chuyến được.
     */
    private LocalDateTime validUntil(LocalDateTime startAt) {
        LocalDateTime now = LocalDateTime.now(clock);
        Integer hours = pricingSettingsProvider.get().quoteValidHours();
        LocalDateTime byPolicy = now.plusHours(hours != null ? hours : 24);
        if (startAt == null) {
            return byPolicy;
        }
        LocalDateTime lastChance = startAt.minusHours(pricingProperties.getMinLeadHours());
        if (!lastChance.isAfter(now)) {
            throw new AppException(ErrorCode.ERR_QUOTATION_START_TOO_SOON, startAt.format(START_FORMAT),
                    pricingProperties.getMinLeadHours());
        }
        return lastChance.isBefore(byPolicy) ? lastChance : byPolicy;
    }

    private static TripNeeds needsOf(CreateQuoteRequest request) {
        Map<Integer, Integer> vehicles = new LinkedHashMap<>();
        request.getVehicles().forEach(v -> vehicles.merge(v.getVehicleTypeId(), v.getQuantity(), Integer::sum));
        return new TripNeeds(vehicles, request.getWorkers() != null ? request.getWorkers() : 0, request.getEstimatedHours());
    }

    private static PricingInput toPricingInput(CreateQuoteRequest request, BookingRouteResponse route, BigDecimal discount) {
        return PricingInput.builder()
                .distanceKm(route.getEstimatedDistanceKm())
                .depotToPickupKm(route.getDepotToPickupKm())
                .depotToDropoffKm(route.getDepotToDropoffKm())
                .vehicles(request.getVehicles().stream()
                        .map(v -> new PricingInput.VehicleItem(v.getVehicleTypeId(), v.getQuantity()))
                        .toList())
                .workers(request.getWorkers())
                .estimatedHours(request.getEstimatedHours())
                .floorsFrom(request.getFloorsFrom())
                .floorsTo(request.getFloorsTo())
                .alleyFromM(request.getAlleyFromM())
                .alleyToM(request.getAlleyToM())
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
                .discountAmount(discount)
                .lockedDeposit(null)
                .build();
    }

    private static List<PricingInput.ServiceItem> toServiceItems(List<CreateQuoteRequest.ServiceLine> lines) {
        return lines == null ? List.of() : lines.stream()
                .map(s -> new PricingInput.ServiceItem(s.getServiceId(), s.getQuantity(), s.getNote()))
                .toList();
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
