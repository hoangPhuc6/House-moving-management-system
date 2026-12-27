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
import com.example.house_moving_service.modules.booking.service.TripCapacityGateway;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.pricing.config.PricingProperties;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.TruckOnlyOrder;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import com.example.house_moving_service.modules.pricing.service.QuotePricingService;
import com.example.house_moving_service.modules.pricing.service.TruckOnlyEstimateService;
import com.example.house_moving_service.modules.quotation.dto.request.CreateQuoteRequest;
import com.example.house_moving_service.modules.quotation.dto.request.RejectQuotationRequest;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.entity.Quotation;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.quotation.mapper.QuotationMapper;
import com.example.house_moving_service.modules.quotation.repository.QuotationRepository;
import com.example.house_moving_service.modules.quotation.service.SurveyCompletionChecker;
import com.example.house_moving_service.modules.quotation.service.SurveyQuoteGateway;
import com.example.house_moving_service.modules.quotation.util.QuotationAuditAction;
import com.example.house_moving_service.modules.voucher.dto.VoucherDiscountRule;
import com.example.house_moving_service.modules.voucher.enums.DiscountType;
import com.example.house_moving_service.modules.voucher.service.VoucherLookupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class QuoteServiceImplTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDateTime NOW = LocalDateTime.of(2030, 3, 1, 9, 0);
    private static final Integer BOOKING_ID = 10;
    private static final Long STAFF_ID = 5L;
    private static final Integer SURVEY_ID = 900;
    private static final Long CUSTOMER_ID = 7L;

    @Mock private QuotationRepository quotationRepository;
    @Mock private BookingWorkflowService bookingWorkflowService;
    @Mock private BookingAuditLogger bookingAuditLogger;
    @Mock private UserLookupService userLookupService;
    @Mock private QuotePricingService quotePricingService;
    @Mock private TruckOnlyEstimateService truckOnlyEstimateService;
    @Mock private PricingSettingsProvider pricingSettingsProvider;
    @Mock private SurveyCompletionChecker surveyCompletionChecker;
    @Mock private VoucherLookupService voucherLookupService;
    @Mock private SurveyQuoteGateway surveyQuoteGateway;
    @Mock private TripCapacityGateway tripCapacityGateway;

    private QuoteServiceImpl service;
    private Booking booking;
    /** Báo giá đã lưu theo id, giả lập bảng quotations. */
    private final List<Quotation> stored = new ArrayList<>();

    @BeforeEach
    void setUp() {
        QuotationMapper mapper = new QuotationMapper();
        QuotationVersionWriter writer = new QuotationVersionWriter(quotationRepository, bookingWorkflowService,
                userLookupService, mapper);
        QuotationResponseAssembler assembler = new QuotationResponseAssembler(quotationRepository, mapper);
        Clock clock = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
        service = new QuoteServiceImpl(quotationRepository, writer, assembler, bookingWorkflowService, bookingAuditLogger,
                quotePricingService, truckOnlyEstimateService, pricingSettingsProvider, surveyCompletionChecker,
                surveyQuoteGateway, new QuoteVoucherDiscount(voucherLookupService),
                new QuoteSlotGuard(tripCapacityGateway, new QuotationMapper()), new PricingProperties(), clock);

        booking = Booking.builder().id(BOOKING_ID).bookingCode("BK-2030-0001").serviceMode(ServiceMode.FULL_PACKAGE).build();
        when(bookingWorkflowService.getReference(BOOKING_ID)).thenReturn(booking);
        when(bookingWorkflowService.getRoute(BOOKING_ID)).thenReturn(BookingRouteResponse.builder()
                .estimatedDistanceKm(new BigDecimal("14.30"))
                .depotToPickupKm(new BigDecimal("6.00"))
                .depotToDropoffKm(new BigDecimal("12.40"))
                .build());
        when(pricingSettingsProvider.get()).thenReturn(PricingSettingsSnapshot.builder().quoteValidHours(24).build());
        when(surveyCompletionChecker.isLatestSurveyCompleted(BOOKING_ID)).thenReturn(true);
        when(bookingAuditLogger.resolveActorRole(STAFF_ID)).thenReturn(ActorRole.STAFF);
        when(surveyQuoteGateway.isLatestSurveyor(BOOKING_ID, STAFF_ID)).thenReturn(true);
        when(surveyQuoteGateway.submitLatestSurvey(eq(BOOKING_ID), any())).thenReturn(SURVEY_ID);
        when(userLookupService.getUserReference(any())).thenAnswer(inv -> User.builder().id(inv.getArgument(0)).build());
        when(quotationRepository.findUserNames(anyCollection())).thenReturn(List.of());

        // Bảng quotations giả lập
        when(quotationRepository.save(any(Quotation.class))).thenAnswer(inv -> {
            Quotation q = inv.getArgument(0);
            if (q.getId() == null) {
                q.setId(100 + stored.size());
                stored.add(q);
            }
            return q;
        });
        when(quotationRepository.findMaxVersion(BOOKING_ID)).thenAnswer(inv ->
                stored.stream().mapToInt(Quotation::getVersion).max().orElse(0));
        when(quotationRepository.findAllByBookingIdAndStatusIn(eq(BOOKING_ID), anyCollection())).thenAnswer(inv -> {
            Collection<?> statuses = inv.getArgument(1);
            return stored.stream().filter(q -> statuses.contains(q.getStatus())).toList();
        });
        when(quotationRepository.findByIdAndBookingId(anyInt(), eq(BOOKING_ID))).thenAnswer(inv ->
                stored.stream().filter(q -> q.getId().equals(inv.getArgument(0))).findFirst());
        when(quotationRepository.findTopByBookingIdOrderByVersionDesc(BOOKING_ID)).thenAnswer(inv ->
                stored.stream().max((a, b) -> a.getVersion() - b.getVersion()));
    }

    private void bookingIn(BookingStatus status) {
        BookingSnapshot snapshot = BookingSnapshot.builder().id(BOOKING_ID).status(status).customerUserId(CUSTOMER_ID).build();
        when(bookingWorkflowService.lockForUpdate(BOOKING_ID)).thenReturn(snapshot);
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(snapshot);
    }

    private static PricingResult result(String finalAmount) {
        BigDecimal amount = new BigDecimal(finalAmount);
        return PricingResult.builder()
                .lines(List.of(
                        line(QuoteItemCategory.VEHICLE, 2, null, "Xe 1,5 tấn", "1", "500000"),
                        line(QuoteItemCategory.LABOR, null, 3, "Nhân công", "4.5", "100000"),
                        line(QuoteItemCategory.MATERIAL, null, 7, "Thùng carton", "10", "20000")))
                .amount(amount)
                .discountAmount(BigDecimal.ZERO)
                .finalAmount(amount)
                .depositRequired(amount.multiply(new BigDecimal("0.3")))
                .basis(PricingResult.Basis.builder()
                        .distanceKm(new BigDecimal("14")).depotToPickupKm(new BigDecimal("6"))
                        .depotToDropoffKm(new BigDecimal("12")).serviceRadiusKm(new BigDecimal("20"))
                        .workers(3).estimatedHours(new BigDecimal("5")).floorsFrom(2).build())
                .build();
    }

    private static PricingResult.Line line(QuoteItemCategory category, Integer vehicleTypeId, Integer serviceId,
                                           String name, String quantity, String unitPrice) {
        BigDecimal qty = new BigDecimal(quantity);
        BigDecimal price = new BigDecimal(unitPrice);
        return PricingResult.Line.builder().category(category).vehicleTypeId(vehicleTypeId).serviceId(serviceId)
                .itemName(name).quantity(qty).unitPrice(price).lineAmount(qty.multiply(price)).build();
    }

    private static CreateQuoteRequest request() {
        return CreateQuoteRequest.builder()
                .vehicles(List.of(new CreateQuoteRequest.VehicleLine(2, 1)))
                .workers(3)
                .estimatedHours(new BigDecimal("5"))
                .floorsFrom(2)
                .materials(List.of(new CreateQuoteRequest.ServiceLine(7, new BigDecimal("10"), null)))
                .note("Ghi chú cho khách")
                .build();
    }

    private Quotation storedQuotation(int version, QuotationStatus status, LocalDateTime validUntil) {
        Quotation q = Quotation.builder().booking(booking).version(version).status(status).validUntil(validUntil)
                .finalAmount(new BigDecimal("1000000")).build();
        return quotationRepository.save(q);
    }

    // ---------- Gửi báo giá trọn gói ----------

    @Test
    @DisplayName("Báo giá đầu: lưu SENT đủ cột căn cứ, dòng đúng thứ tự, cọc từ engine, hạn = now + 24h, đơn sang SURVEYED_PENDING_CONFIRM")
    void createQuote_FirstQuote_SavesAndTransitions() {
        bookingIn(BookingStatus.NEW_PENDING_SURVEY);
        when(quotePricingService.price(any())).thenReturn(result("1950000"));

        QuotationResponse response = service.createQuote(BOOKING_ID, request(), STAFF_ID);

        Quotation saved = stored.get(0);
        assertThat(saved.getVersion()).isEqualTo(1);
        assertThat(saved.getStatus()).isEqualTo(QuotationStatus.SENT);
        assertThat(saved.getValidUntil()).isEqualTo(NOW.plusHours(24));
        assertThat(saved.getDepositRequired()).isEqualByComparingTo("585000");
        assertThat(saved.getEstimatedHours()).isEqualByComparingTo("5");
        assertThat(saved.getWorkers()).isEqualTo(3);
        assertThat(saved.getServiceRadiusKm()).isEqualByComparingTo("20");
        assertThat(saved.getCreatedBy().getId()).isEqualTo(STAFF_ID);
        assertThat(saved.getItems()).extracting(i -> i.getCategory())
                .containsExactly(QuoteItemCategory.VEHICLE, QuoteItemCategory.LABOR, QuoteItemCategory.MATERIAL);
        assertThat(saved.getItems().get(1).getQuantity()).isEqualByComparingTo("4.5");
        assertThat(response.getItems()).hasSize(3);
        assertThat(response.getBasis().workers()).isEqualTo(3);

        verify(bookingWorkflowService).transitionStatus(eq(BOOKING_ID), eq(BookingStatus.SURVEYED_PENDING_CONFIRM),
                eq(STAFF_ID), eq(QuotationAuditAction.QUOTE_SENT), anyString());
    }

    @Test
    @DisplayName("Km lấy từ lộ trình của đơn, không từ request; cọc khóa = null")
    void createQuote_UsesRouteDistances() {
        bookingIn(BookingStatus.NEW_PENDING_SURVEY);
        when(quotePricingService.price(any())).thenReturn(result("1950000"));

        service.createQuote(BOOKING_ID, request(), STAFF_ID);

        ArgumentCaptor<PricingInput> input = ArgumentCaptor.forClass(PricingInput.class);
        verify(quotePricingService).price(input.capture());
        assertThat(input.getValue().distanceKm()).isEqualByComparingTo("14.30");
        assertThat(input.getValue().depotToPickupKm()).isEqualByComparingTo("6.00");
        assertThat(input.getValue().depotToDropoffKm()).isEqualByComparingTo("12.40");
        assertThat(input.getValue().lockedDeposit()).isNull();
        assertThat(input.getValue().vehicles()).containsExactly(new PricingInput.VehicleItem(2, 1));
    }

    @Test
    @DisplayName("Báo giá lại: bản SENT / REJECTED cũ → SUPERSEDED, chỉ 1 bản SENT, đơn giữ trạng thái")
    void createQuote_Requote_SupersedesOldVersions() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        Quotation rejected = storedQuotation(1, QuotationStatus.REJECTED, NOW.plusHours(2));
        Quotation sent = storedQuotation(2, QuotationStatus.SENT, NOW.plusHours(3));
        when(quotePricingService.price(any())).thenReturn(result("2000000"));

        service.createQuote(BOOKING_ID, request(), STAFF_ID);

        assertThat(rejected.getStatus()).isEqualTo(QuotationStatus.SUPERSEDED);
        assertThat(sent.getStatus()).isEqualTo(QuotationStatus.SUPERSEDED);
        assertThat(stored.get(2).getVersion()).isEqualTo(3);
        assertThat(stored).filteredOn(q -> q.getStatus() == QuotationStatus.SENT).hasSize(1);
        verify(bookingWorkflowService, never()).transitionStatus(any(), any(), any(), any(), any());
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(STAFF_ID), eq(QuotationAuditAction.QUOTE_SENT), anyString());
    }

    @Test
    @DisplayName("Báo giá lại khi đã có bản ACCEPTED (chưa cọc): bản ACCEPTED giữ nguyên tới khi bản mới được chấp nhận")
    void createQuote_Requote_KeepsAccepted() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        Quotation accepted = storedQuotation(1, QuotationStatus.ACCEPTED, NOW.plusHours(2));
        when(quotePricingService.price(any())).thenReturn(result("2000000"));

        service.createQuote(BOOKING_ID, request(), STAFF_ID);

        assertThat(accepted.getStatus()).isEqualTo(QuotationStatus.ACCEPTED);
    }

    @Test
    @DisplayName("Khảo sát lần mới nhất chưa hoàn tất → 5012, không tính giá")
    void createQuote_SurveyNotCompleted_Throws() {
        bookingIn(BookingStatus.NEW_PENDING_SURVEY);
        when(surveyCompletionChecker.isLatestSurveyCompleted(BOOKING_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.createQuote(BOOKING_ID, request(), STAFF_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_SURVEY_RESULT_INCOMPLETE);
        verify(quotePricingService, never()).price(any());
    }

    @Test
    @DisplayName("Đơn sai trạng thái (đã cọc) → 4002")
    void createQuote_WrongBookingStatus_Throws() {
        bookingIn(BookingStatus.QUOTED_PENDING_SCHEDULE);

        assertThatThrownBy(() -> service.createQuote(BOOKING_ID, request(), STAFF_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
    }

    @Test
    @DisplayName("Đơn thuê xe chưa duyệt không lập báo giá tay → 4002")
    void createQuote_TruckOnlyNotApproved_Throws() {
        bookingIn(BookingStatus.PENDING_REVIEW);
        booking.setServiceMode(ServiceMode.TRUCK_ONLY);

        assertThatThrownBy(() -> service.createQuote(BOOKING_ID, request(), STAFF_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
    }

    @Test
    @DisplayName("Khách từ chối báo giá thuê xe: Điều phối báo giá lại không cần khảo sát; nhân viên → 1006")
    void createQuote_TruckOnlyRequote() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        booking.setServiceMode(ServiceMode.TRUCK_ONLY);
        when(surveyCompletionChecker.isLatestSurveyCompleted(BOOKING_ID)).thenReturn(false);
        Quotation rejected = storedQuotation(1, QuotationStatus.REJECTED, NOW.plusHours(2));
        when(quotePricingService.price(any())).thenReturn(result("900000"));

        assertThatThrownBy(() -> service.createQuote(BOOKING_ID, request(), STAFF_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_FORBIDDEN);

        when(bookingAuditLogger.resolveActorRole(6L)).thenReturn(ActorRole.COORDINATOR);
        service.createQuote(BOOKING_ID, request(), 6L);

        assertThat(rejected.getStatus()).isEqualTo(QuotationStatus.SUPERSEDED);
        assertThat(stored.get(1).getStatus()).isEqualTo(QuotationStatus.SENT);
        verify(surveyQuoteGateway, never()).submitLatestSurvey(any(), any());
    }

    @Test
    @DisplayName("Xe đi trong vòng 24 giờ: hạn báo giá dừng trước giờ đi 2 tiếng; sát hơn 2 tiếng → 6009")
    void createQuote_ValidUntilBeforeStart() {
        when(quotePricingService.price(any())).thenReturn(result("1950000"));
        startingAt(NOW.plusHours(10));
        service.createQuote(BOOKING_ID, request(), STAFF_ID);
        assertThat(stored.get(0).getValidUntil()).isEqualTo(NOW.plusHours(8));

        startingAt(NOW.plusDays(5));
        service.createQuote(BOOKING_ID, request(), STAFF_ID);
        assertThat(stored.get(1).getValidUntil()).isEqualTo(NOW.plusHours(24));

        startingAt(NOW.plusHours(2));
        assertThatThrownBy(() -> service.createQuote(BOOKING_ID, request(), STAFF_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_QUOTATION_START_TOO_SOON);
    }

    private void startingAt(LocalDateTime start) {
        BookingSnapshot snapshot = BookingSnapshot.builder().id(BOOKING_ID).status(BookingStatus.NEW_PENDING_SURVEY)
                .customerUserId(CUSTOMER_ID).desiredStartAt(start).build();
        when(bookingWorkflowService.lockForUpdate(BOOKING_ID)).thenReturn(snapshot);
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(snapshot);
    }

    @Test
    @DisplayName("Người khảo sát chốt lại km: ghi vào lộ trình trước khi tính giá; không gửi thì giữ km của đơn")
    void createQuote_ConfirmsDistance() {
        bookingIn(BookingStatus.NEW_PENDING_SURVEY);
        when(quotePricingService.price(any())).thenReturn(result("1950000"));
        service.createQuote(BOOKING_ID, request(), STAFF_ID);
        verify(bookingWorkflowService, never()).confirmDistance(any(), any(), any());

        CreateQuoteRequest withKm = request();
        withKm.setDistanceKm(new BigDecimal("18.5"));
        service.createQuote(BOOKING_ID, withKm, STAFF_ID);
        var order = org.mockito.Mockito.inOrder(bookingWorkflowService, quotePricingService);
        order.verify(bookingWorkflowService).confirmDistance(BOOKING_ID, new BigDecimal("18.5"), STAFF_ID);
        order.verify(quotePricingService).price(any());
    }

    @Test
    @DisplayName("Báo giá không cần cọc (voucher giảm hết): khách chấp nhận là đơn sang chờ xếp xe; có cọc thì vẫn chờ cọc")
    void accept_ZeroDeposit_MovesToScheduling() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        Quotation paid = storedQuotation(1, QuotationStatus.SENT, NOW.plusHours(3));
        paid.setDepositRequired(new BigDecimal("300000"));
        service.acceptQuotation(BOOKING_ID, paid.getId(), CUSTOMER_ID);
        verify(bookingWorkflowService, never()).transitionStatus(any(), any(), any(), any(), any());

        Quotation free = storedQuotation(2, QuotationStatus.SENT, NOW.plusHours(3));
        free.setDepositRequired(BigDecimal.ZERO);
        service.acceptQuotation(BOOKING_ID, free.getId(), CUSTOMER_ID);
        verify(bookingWorkflowService).transitionStatus(eq(BOOKING_ID), eq(BookingStatus.QUOTED_PENDING_SCHEDULE),
                eq(CUSTOMER_ID), eq(QuotationAuditAction.QUOTE_ACCEPTED), anyString());
    }

    @Test
    @DisplayName("Nhân viên khảo sát nhập giảm giá → 1006; Điều phối nhập được")
    void createQuote_DiscountOnlyCoordinatorOrAdmin() {
        bookingIn(BookingStatus.NEW_PENDING_SURVEY);
        when(quotePricingService.price(any())).thenReturn(result("1950000"));
        CreateQuoteRequest withDiscount = request();
        withDiscount.setDiscountAmount(new BigDecimal("50000"));

        assertThatThrownBy(() -> service.createQuote(BOOKING_ID, withDiscount, STAFF_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_FORBIDDEN);

        when(bookingAuditLogger.resolveActorRole(STAFF_ID)).thenReturn(ActorRole.COORDINATOR);
        service.createQuote(BOOKING_ID, withDiscount, STAFF_ID);
        ArgumentCaptor<PricingInput> input = ArgumentCaptor.forClass(PricingInput.class);
        verify(quotePricingService).price(input.capture());
        assertThat(input.getValue().discountAmount()).isEqualByComparingTo("50000");
    }

    // ---------- Voucher (D-08) ----------

    private static final Integer VOUCHER_ID = 3;

    /** Đơn giữ voucher; số giảm tính bằng hàm thuần thật của voucher. */
    private void bookingWithVoucher(BookingStatus status, VoucherDiscountRule rule) {
        BookingSnapshot snapshot = BookingSnapshot.builder().id(BOOKING_ID).status(status)
                .customerUserId(CUSTOMER_ID).voucherId(VOUCHER_ID).build();
        when(bookingWorkflowService.lockForUpdate(BOOKING_ID)).thenReturn(snapshot);
        when(voucherLookupService.findRule(VOUCHER_ID)).thenReturn(Optional.of(rule));
        when(voucherLookupService.discountFor(any(), any()))
                .thenAnswer(inv -> ((VoucherDiscountRule) inv.getArgument(0)).discountFor(inv.getArgument(1)));
    }

    /** Engine giả: tổng trước giảm cố định, số giảm = discountOf(tổng), cọc 30% tổng sau giảm. */
    @SuppressWarnings("unchecked")
    private void engineWithAmount(String amount) {
        when(quotePricingService.price(any(), any())).thenAnswer(inv -> {
            PricingResult base = result(amount);
            BigDecimal discount = ((UnaryOperator<BigDecimal>) inv.getArgument(1)).apply(base.amount());
            BigDecimal finalAmount = base.amount().subtract(discount);
            return PricingResult.builder().lines(base.lines()).amount(base.amount()).discountAmount(discount)
                    .finalAmount(finalAmount).depositRequired(finalAmount.multiply(new BigDecimal("0.3")))
                    .basis(base.basis()).build();
        });
    }

    private static VoucherDiscountRule percent(String value, String max, String minOrder) {
        return VoucherDiscountRule.builder().code("TET2027").discountType(DiscountType.PERCENTAGE)
                .discountValue(new BigDecimal(value)).maxDiscountAmount(max == null ? null : new BigDecimal(max))
                .minOrderValue(new BigDecimal(minOrder)).build();
    }

    @Test
    @DisplayName("Đơn có voucher 10% trần 150.000: giảm theo voucher, cọc trên tổng sau giảm; nhân viên khảo sát gửi được; nhật ký ghi mã và số giảm")
    void createQuote_WithVoucher_DiscountFromVoucher() {
        bookingWithVoucher(BookingStatus.NEW_PENDING_SURVEY, percent("10", "150000", "1000000"));
        engineWithAmount("1950000");

        service.createQuote(BOOKING_ID, request(), STAFF_ID);

        Quotation saved = stored.get(0);
        assertThat(saved.getAmount()).isEqualByComparingTo("1950000");
        assertThat(saved.getDiscountAmount()).isEqualByComparingTo("150000");
        assertThat(saved.getFinalAmount()).isEqualByComparingTo("1800000");
        assertThat(saved.getDepositRequired()).isEqualByComparingTo("540000");
        assertThat(saved.getNote()).isEqualTo("Ghi chú cho khách");
        verify(quotePricingService, never()).price(any());
        ArgumentCaptor<PricingInput> input = ArgumentCaptor.forClass(PricingInput.class);
        verify(quotePricingService).price(input.capture(), any());
        assertThat(input.getValue().discountAmount()).isZero();
        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(bookingWorkflowService).transitionStatus(eq(BOOKING_ID), eq(BookingStatus.SURVEYED_PENDING_CONFIRM),
                eq(STAFF_ID), eq(QuotationAuditAction.QUOTE_SENT), detail.capture());
        assertThat(detail.getValue()).contains("voucher TET2027: giảm 150.000 đ");
    }

    @Test
    @DisplayName("Báo giá lại có voucher, tổng chưa đạt giá trị tối thiểu → giảm 0, không lỗi, ghi lý do vào ghi chú và nhật ký")
    void createQuote_WithVoucher_BelowMinOrder_ZeroDiscount() {
        bookingWithVoucher(BookingStatus.SURVEYED_PENDING_CONFIRM, percent("10", null, "2000000"));
        engineWithAmount("1950000");

        service.createQuote(BOOKING_ID, request(), STAFF_ID);

        Quotation saved = stored.get(0);
        assertThat(saved.getDiscountAmount()).isZero();
        assertThat(saved.getFinalAmount()).isEqualByComparingTo("1950000");
        assertThat(saved.getNote()).startsWith("Ghi chú cho khách\n")
                .contains("Voucher TET2027 không được áp", "2.000.000 đ");
        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(STAFF_ID), eq(QuotationAuditAction.QUOTE_SENT), detail.capture());
        assertThat(detail.getValue()).contains("báo giá lại", "chưa đạt giá trị tối thiểu");
    }

    @Test
    @DisplayName("Đơn có voucher mà người lập nhập giảm tay (kể cả Điều phối) → 3014, không tính giá, không lưu")
    void createQuote_WithVoucherAndManualDiscount_Throws() {
        bookingWithVoucher(BookingStatus.NEW_PENDING_SURVEY, percent("10", null, "0"));
        when(bookingAuditLogger.resolveActorRole(STAFF_ID)).thenReturn(ActorRole.COORDINATOR);
        CreateQuoteRequest withDiscount = request();
        withDiscount.setDiscountAmount(new BigDecimal("50000"));

        assertThatThrownBy(() -> service.createQuote(BOOKING_ID, withDiscount, STAFF_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_PRICE_DISCOUNT_INVALID);
        verify(quotePricingService, never()).price(any(), any());
        assertThat(stored).isEmpty();
    }

    @Test
    @DisplayName("Đơn không có voucher → tính như cũ (không tra voucher, không truyền cách tính số giảm)")
    void createQuote_NoVoucher_Unchanged() {
        bookingIn(BookingStatus.NEW_PENDING_SURVEY);
        when(quotePricingService.price(any())).thenReturn(result("1950000"));

        service.createQuote(BOOKING_ID, request(), STAFF_ID);

        verify(quotePricingService, never()).price(any(), any());
        verify(voucherLookupService, never()).findRule(any());
        assertThat(stored.get(0).getDiscountAmount()).isZero();
    }

    // ---------- Chốt khảo sát, người khảo sát ----------

    @Test
    @DisplayName("Gửi báo giá: chốt lần khảo sát mới nhất (người gửi là actor), ghi quotations.survey_id theo lần đó")
    void createQuote_SubmitsLatestSurveyAndStoresSurveyId() {
        bookingIn(BookingStatus.NEW_PENDING_SURVEY);
        when(quotePricingService.price(any())).thenReturn(result("1950000"));

        service.createQuote(BOOKING_ID, request(), STAFF_ID);

        verify(surveyQuoteGateway).submitLatestSurvey(BOOKING_ID, STAFF_ID);
        assertThat(stored.get(0).getSurveyId()).isEqualTo(SURVEY_ID);
    }

    @Test
    @DisplayName("Nhân viên không phải người khảo sát của lần mới nhất → 1006, không chốt khảo sát, không lưu")
    void createQuote_StaffNotSurveyor_Forbidden() {
        bookingIn(BookingStatus.NEW_PENDING_SURVEY);
        when(surveyQuoteGateway.isLatestSurveyor(BOOKING_ID, STAFF_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.createQuote(BOOKING_ID, request(), STAFF_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_FORBIDDEN);
        verify(surveyQuoteGateway, never()).submitLatestSurvey(any(), any());
        assertThat(stored).isEmpty();
    }

    @Test
    @DisplayName("Điều phối gửi được cho mọi đơn, không kiểm người khảo sát")
    void createQuote_Coordinator_NoSurveyorCheck() {
        bookingIn(BookingStatus.NEW_PENDING_SURVEY);
        when(bookingAuditLogger.resolveActorRole(STAFF_ID)).thenReturn(ActorRole.COORDINATOR);
        when(quotePricingService.price(any())).thenReturn(result("1950000"));

        service.createQuote(BOOKING_ID, request(), STAFF_ID);

        verify(surveyQuoteGateway, never()).isLatestSurveyor(any(), any());
        assertThat(stored).hasSize(1);
    }

    @Test
    @DisplayName("Chốt khảo sát lỗi (vd chưa có đồ) → lỗi trả nguyên vẹn, không lưu báo giá, đơn không đổi trạng thái")
    void createQuote_SubmitFails_NothingSaved() {
        bookingIn(BookingStatus.NEW_PENDING_SURVEY);
        when(quotePricingService.price(any())).thenReturn(result("1950000"));
        when(surveyQuoteGateway.submitLatestSurvey(BOOKING_ID, STAFF_ID))
                .thenThrow(new AppException(ErrorCode.ERR_SURVEY_RESULT_INCOMPLETE, "chưa có đồ đạc"));

        assertThatThrownBy(() -> service.createQuote(BOOKING_ID, request(), STAFF_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_SURVEY_RESULT_INCOMPLETE);
        assertThat(stored).isEmpty();
        verify(bookingWorkflowService, never()).transitionStatus(any(), any(), any(), any(), any());
    }

    // ---------- Báo giá hệ thống thuê xe ----------

    @Test
    @DisplayName("Thuê xe: tính bằng TruckOnlyEstimateService (cùng hàm lúc đặt), created_by = null, survey_id = null, không đổi trạng thái đơn")
    void createSystemQuoteForTruckOnly_SavesSystemQuote() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        TruckOnlyOrder order = TruckOnlyOrder.builder().rentalHours(new BigDecimal("4")).build();
        RouteDistances route = RouteDistances.builder().distanceKm(new BigDecimal("10")).build();
        when(truckOnlyEstimateService.price(order, route)).thenReturn(result("1200000"));

        QuotationResponse response = service.createSystemQuoteForTruckOnly(BOOKING_ID, order, route);

        Quotation saved = stored.get(0);
        assertThat(saved.getCreatedBy()).isNull();
        assertThat(saved.getSurveyId()).isNull();
        assertThat(saved.getFinalAmount()).isEqualByComparingTo("1200000");
        assertThat(saved.getValidUntil()).isEqualTo(NOW.plusHours(24));
        assertThat(response.getCreatedById()).isNull();
        verify(bookingAuditLogger).log(eq(BOOKING_ID), isNull(), eq(QuotationAuditAction.QUOTE_SENT), anyString());
        verify(bookingWorkflowService, never()).transitionStatus(any(), any(), any(), any(), any());
        verify(voucherLookupService, never()).findRule(any());
    }

    @Test
    @DisplayName("Thuê xe có voucher: trừ ngay vào báo giá hệ thống theo voucher khách giữ lúc đặt, nhật ký ghi mã và số giảm")
    @SuppressWarnings("unchecked")
    void createSystemQuoteForTruckOnly_WithVoucher_Discounts() {
        bookingWithVoucher(BookingStatus.SURVEYED_PENDING_CONFIRM, percent("10", "100000", "500000"));
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(BookingSnapshot.builder().id(BOOKING_ID)
                .status(BookingStatus.SURVEYED_PENDING_CONFIRM).customerUserId(CUSTOMER_ID).voucherId(VOUCHER_ID).build());
        TruckOnlyOrder order = TruckOnlyOrder.builder().rentalHours(new BigDecimal("4")).build();
        RouteDistances route = RouteDistances.builder().distanceKm(new BigDecimal("10")).build();
        when(truckOnlyEstimateService.price(eq(order), eq(route), any())).thenAnswer(inv -> {
            PricingResult base = result("1200000");
            BigDecimal discount = ((UnaryOperator<BigDecimal>) inv.getArgument(2)).apply(base.amount());
            BigDecimal finalAmount = base.amount().subtract(discount);
            return PricingResult.builder().lines(base.lines()).amount(base.amount()).discountAmount(discount)
                    .finalAmount(finalAmount).depositRequired(finalAmount.multiply(new BigDecimal("0.3")))
                    .basis(base.basis()).build();
        });

        service.createSystemQuoteForTruckOnly(BOOKING_ID, order, route);

        Quotation saved = stored.get(0);
        assertThat(saved.getAmount()).isEqualByComparingTo("1200000");
        assertThat(saved.getDiscountAmount()).isEqualByComparingTo("100000");
        assertThat(saved.getFinalAmount()).isEqualByComparingTo("1100000");
        assertThat(saved.getNote()).isNull();
        verify(truckOnlyEstimateService, never()).price(any(), any());
        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(bookingAuditLogger).log(eq(BOOKING_ID), isNull(), eq(QuotationAuditAction.QUOTE_SENT), detail.capture());
        assertThat(detail.getValue()).contains("voucher TET2027: giảm 100.000 đ");
    }

    @Test
    @DisplayName("Thuê xe: lỗi tính giá ném ra nguyên vẹn (để thao tác duyệt rollback), không lưu gì")
    void createSystemQuoteForTruckOnly_PricingError_Propagates() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        when(truckOnlyEstimateService.price(any(), any()))
                .thenThrow(new AppException(ErrorCode.ERR_PRICE_RENTAL_HOURS_INVALID, "thuê tối thiểu 2 giờ"));

        assertThatThrownBy(() -> service.createSystemQuoteForTruckOnly(BOOKING_ID,
                TruckOnlyOrder.builder().build(), RouteDistances.builder().build()))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_PRICE_RENTAL_HOURS_INVALID);
        assertThat(stored).isEmpty();
    }

    // ---------- Khách chấp nhận / từ chối ----------

    @Test
    @DisplayName("Chấp nhận: ACCEPTED, accepted_at, ghi final_amount qua recordAcceptedQuote, bản ACCEPTED cũ → SUPERSEDED")
    void accept_Success() {
        bookingIn(BookingStatus.IN_TRANSIT);
        Quotation oldAccepted = storedQuotation(1, QuotationStatus.ACCEPTED, null);
        Quotation revision = storedQuotation(2, QuotationStatus.SENT, null);
        revision.setFinalAmount(new BigDecimal("1300000"));

        QuotationResponse response = service.acceptQuotation(BOOKING_ID, revision.getId(), CUSTOMER_ID);

        assertThat(response.getStatus()).isEqualTo(QuotationStatus.ACCEPTED);
        assertThat(revision.getAcceptedAt()).isEqualTo(NOW);
        assertThat(oldAccepted.getStatus()).isEqualTo(QuotationStatus.SUPERSEDED);
        verify(bookingWorkflowService).recordAcceptedQuote(BOOKING_ID, new BigDecimal("1300000"), CUSTOMER_ID);
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(CUSTOMER_ID), eq(QuotationAuditAction.QUOTE_ACCEPTED), anyString());
        verify(bookingWorkflowService, never()).transitionStatus(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Chấp nhận v1, nhân viên lập lại v2 (SENT, còn hạn), đơn đã cọc theo v1 → chấp nhận v2 bị chặn 6005, giá chốt không đổi")
    void accept_PreDepositQuoteAfterDeposit_Throws() {
        bookingIn(BookingStatus.QUOTED_PENDING_SCHEDULE);
        Quotation v1 = storedQuotation(1, QuotationStatus.ACCEPTED, NOW.plusHours(2));
        Quotation v2 = storedQuotation(2, QuotationStatus.SENT, NOW.plusHours(20));

        assertThatThrownBy(() -> service.acceptQuotation(BOOKING_ID, v2.getId(), CUSTOMER_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_QUOTATION_INVALID_STATUS);
        assertThat(v1.getStatus()).isEqualTo(QuotationStatus.ACCEPTED);
        assertThat(v2.getStatus()).isEqualTo(QuotationStatus.SENT);
        verify(bookingWorkflowService, never()).recordAcceptedQuote(any(), any(), any());
    }

    @Test
    @DisplayName("Bản lập trước khi cọc, đơn còn chờ cọc → chấp nhận được; bản ACCEPTED trước → SUPERSEDED")
    void accept_PreDepositQuoteBeforeDeposit_Success() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        Quotation v1 = storedQuotation(1, QuotationStatus.ACCEPTED, NOW.plusHours(2));
        Quotation v2 = storedQuotation(2, QuotationStatus.SENT, NOW.plusHours(20));

        service.acceptQuotation(BOOKING_ID, v2.getId(), CUSTOMER_ID);

        assertThat(v2.getStatus()).isEqualTo(QuotationStatus.ACCEPTED);
        assertThat(v1.getStatus()).isEqualTo(QuotationStatus.SUPERSEDED);
    }

    @Test
    @DisplayName("Đơn đã cọc, bản lập trước khi cọc vẫn từ chối được (không đổi tiền)")
    void reject_PreDepositQuoteAfterDeposit_Allowed() {
        bookingIn(BookingStatus.QUOTED_PENDING_SCHEDULE);
        storedQuotation(1, QuotationStatus.ACCEPTED, NOW.plusHours(2));
        Quotation v2 = storedQuotation(2, QuotationStatus.SENT, NOW.plusHours(20));

        assertThat(service.rejectQuotation(BOOKING_ID, v2.getId(), null, CUSTOMER_ID).getStatus())
                .isEqualTo(QuotationStatus.REJECTED);
    }

    @Test
    @DisplayName("Chấp nhận bản cũ (không phải version mới nhất) → 6007")
    void accept_NotLatest_Throws() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        Quotation old = storedQuotation(1, QuotationStatus.SUPERSEDED, NOW.plusHours(1));
        storedQuotation(2, QuotationStatus.SENT, NOW.plusHours(5));

        assertThatThrownBy(() -> service.acceptQuotation(BOOKING_ID, old.getId(), CUSTOMER_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_QUOTATION_NOT_LATEST);
    }

    @Test
    @DisplayName("Chấp nhận báo giá quá hạn (valid_until = bây giờ) → 6006")
    void accept_Expired_Throws() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        Quotation sent = storedQuotation(1, QuotationStatus.SENT, NOW);

        assertThatThrownBy(() -> service.acceptQuotation(BOOKING_ID, sent.getId(), CUSTOMER_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_QUOTATION_EXPIRED);
        verify(bookingWorkflowService, never()).recordAcceptedQuote(any(), any(), any());
    }

    @Test
    @DisplayName("Chấp nhận bản mới nhất nhưng đã REJECTED → 6005")
    void accept_NotSent_Throws() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        Quotation rejected = storedQuotation(1, QuotationStatus.REJECTED, NOW.plusHours(1));

        assertThatThrownBy(() -> service.acceptQuotation(BOOKING_ID, rejected.getId(), CUSTOMER_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_QUOTATION_INVALID_STATUS);
    }

    @Test
    @DisplayName("Người không phải chủ đơn → ERR_BOOKING_FORBIDDEN")
    void accept_NotOwner_Throws() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        Quotation sent = storedQuotation(1, QuotationStatus.SENT, NOW.plusHours(1));

        assertThatThrownBy(() -> service.acceptQuotation(BOOKING_ID, sent.getId(), 999L))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_FORBIDDEN);
        assertThatThrownBy(() -> service.getCustomerQuotations(BOOKING_ID, 999L))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_FORBIDDEN);
    }

    @Test
    @DisplayName("Báo giá không thuộc đơn → 6001")
    void accept_NotFound_Throws() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);

        assertThatThrownBy(() -> service.acceptQuotation(BOOKING_ID, 12345, CUSTOMER_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_QUOTATION_NOT_FOUND);
    }

    @Test
    @DisplayName("Đơn đã hết hạn / đã hủy → 4002")
    void accept_BookingExpired_Throws() {
        bookingIn(BookingStatus.EXPIRED);
        Quotation sent = storedQuotation(1, QuotationStatus.SENT, NOW.plusHours(1));

        assertThatThrownBy(() -> service.acceptQuotation(BOOKING_ID, sent.getId(), CUSTOMER_ID))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
    }

    @Test
    @DisplayName("Từ chối: REJECTED (không cần còn hạn), lý do ghi nhật ký, đơn giữ trạng thái")
    void reject_Success() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        Quotation sent = storedQuotation(1, QuotationStatus.SENT, NOW.minusHours(1));

        QuotationResponse response = service.rejectQuotation(BOOKING_ID, sent.getId(),
                new RejectQuotationRequest("  Giá cao  "), CUSTOMER_ID);

        assertThat(response.getStatus()).isEqualTo(QuotationStatus.REJECTED);
        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(CUSTOMER_ID), eq(QuotationAuditAction.QUOTE_REJECTED), detail.capture());
        assertThat(detail.getValue()).endsWith(": Giá cao");
        verify(bookingWorkflowService, never()).recordAcceptedQuote(any(), any(), any());
        verify(bookingWorkflowService, never()).transitionStatus(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Xem báo giá của khách: chủ đơn thấy mọi version")
    void getCustomerQuotations_Owner() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        storedQuotation(1, QuotationStatus.SUPERSEDED, null);
        when(quotationRepository.findAllByBookingIdOrderByVersionDesc(BOOKING_ID)).thenReturn(List.copyOf(stored));

        assertThat(service.getCustomerQuotations(BOOKING_ID, CUSTOMER_ID)).hasSize(1);
    }

    @Test
    @DisplayName("Xem một version không thuộc đơn → 6001")
    void getQuotation_NotFound() {
        when(quotationRepository.findByIdAndBookingId(55, BOOKING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getQuotation(BOOKING_ID, 55))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_QUOTATION_NOT_FOUND);
    }
}
