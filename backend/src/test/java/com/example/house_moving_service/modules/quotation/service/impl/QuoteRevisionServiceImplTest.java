package com.example.house_moving_service.modules.quotation.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import com.example.house_moving_service.modules.pricing.service.QuotePricingService;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.entity.Quotation;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.quotation.mapper.QuotationMapper;
import com.example.house_moving_service.modules.quotation.repository.QuotationRepository;
import com.example.house_moving_service.modules.quotation.util.QuotationAuditAction;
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
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Bản phát sinh / quyết toán. Dùng mapper thật để kiểm việc dựng lại "bản trước" (thứ tự dòng, căn cứ, cọc) đưa vào
 * reprice; engine (reprice) được mock, phần tính toán đã có test của M2.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class QuoteRevisionServiceImplTest {

    private static final Integer BOOKING_ID = 20;
    private static final Long LEADER_ID = 9L;

    @Mock private QuotationRepository quotationRepository;
    @Mock private BookingWorkflowService bookingWorkflowService;
    @Mock private BookingAuditLogger bookingAuditLogger;
    @Mock private UserLookupService userLookupService;
    @Mock private QuotePricingService quotePricingService;

    private QuoteRevisionServiceImpl service;
    private final List<Quotation> stored = new ArrayList<>();
    private Quotation accepted;

    @BeforeEach
    void setUp() {
        QuotationMapper mapper = new QuotationMapper();
        QuotationVersionWriter writer = new QuotationVersionWriter(quotationRepository, bookingWorkflowService,
                userLookupService, mapper);
        service = new QuoteRevisionServiceImpl(quotationRepository, writer,
                new QuotationResponseAssembler(quotationRepository, mapper), mapper, quotePricingService,
                bookingWorkflowService, bookingAuditLogger);

        Booking booking = Booking.builder().id(BOOKING_ID).build();
        when(bookingWorkflowService.getReference(BOOKING_ID)).thenReturn(booking);
        when(userLookupService.getUserReference(any())).thenAnswer(inv -> User.builder().id(inv.getArgument(0)).build());
        when(quotationRepository.findUserNames(anyCollection())).thenReturn(List.of());
        when(quotationRepository.save(any(Quotation.class))).thenAnswer(inv -> {
            Quotation q = inv.getArgument(0);
            if (q.getId() == null) {
                q.setId(200 + stored.size());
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

        // Bản đang hiệu lực v1: xe, nhân công, vật tư; cọc 600.000
        accepted = Quotation.builder().booking(booking).version(1).status(QuotationStatus.ACCEPTED)
                .amount(new BigDecimal("2000000")).discountAmount(new BigDecimal("100000"))
                .finalAmount(new BigDecimal("1900000")).depositRequired(new BigDecimal("600000"))
                .estimatedHours(new BigDecimal("5")).workers(3).distanceKm(new BigDecimal("14"))
                .build();
        mapper.applyResult(accepted, PricingResult.builder()
                .lines(List.of(
                        line(QuoteItemCategory.VEHICLE, "Xe 1,5 tấn", "1", "800000"),
                        line(QuoteItemCategory.LABOR, "Nhân công", "3", "300000"),
                        line(QuoteItemCategory.MATERIAL, "Thùng carton", "15", "20000")))
                .amount(accepted.getAmount()).discountAmount(accepted.getDiscountAmount())
                .finalAmount(accepted.getFinalAmount()).depositRequired(accepted.getDepositRequired())
                .basis(PricingResult.Basis.builder().workers(3).estimatedHours(new BigDecimal("5"))
                        .distanceKm(new BigDecimal("14")).build())
                .build());
        quotationRepository.save(accepted);
        when(quotationRepository.findTopByBookingIdAndStatusOrderByVersionDesc(BOOKING_ID, QuotationStatus.ACCEPTED))
                .thenAnswer(inv -> stored.stream().filter(q -> q.getStatus() == QuotationStatus.ACCEPTED)
                        .max((a, b) -> a.getVersion() - b.getVersion()));
    }

    private void bookingIn(BookingStatus status) {
        when(bookingWorkflowService.lockForUpdate(BOOKING_ID))
                .thenReturn(BookingSnapshot.builder().id(BOOKING_ID).status(status).build());
    }

    private static PricingResult.Line line(QuoteItemCategory category, String name, String quantity, String unitPrice) {
        BigDecimal qty = new BigDecimal(quantity);
        BigDecimal price = new BigDecimal(unitPrice);
        return PricingResult.Line.builder().category(category).itemName(name).quantity(qty).unitPrice(price)
                .lineAmount(qty.multiply(price)).build();
    }

    /** Kết quả reprice: thêm 1 dòng phụ phí 200.000, giữ giảm giá và cọc như bản trước. */
    private static PricingResult withSurcharge(PricingResult previous) {
        List<PricingResult.Line> lines = new ArrayList<>(previous.lines());
        lines.add(PricingResult.Line.builder().category(QuoteItemCategory.SURCHARGE).itemName("Thêm chuyến")
                .quantity(BigDecimal.ONE).unitPrice(new BigDecimal("200000")).lineAmount(new BigDecimal("200000"))
                .isOffCatalog(true).note("Khách thêm tủ lớn, phải chạy thêm 1 chuyến").build());
        return PricingResult.builder().lines(lines)
                .amount(previous.amount().add(new BigDecimal("200000")))
                .discountAmount(previous.discountAmount())
                .finalAmount(previous.finalAmount().add(new BigDecimal("200000")))
                .depositRequired(previous.depositRequired())
                .basis(previous.basis()).build();
    }

    private static QuoteChanges surchargeChange() {
        return QuoteChanges.builder()
                .offCatalog(List.of(PricingInput.OffCatalogItem.builder().name("Thêm chuyến")
                        .category(QuoteItemCategory.SURCHARGE).quantity(BigDecimal.ONE)
                        .unitPrice(new BigDecimal("200000")).note("Khách thêm tủ lớn, phải chạy thêm 1 chuyến").build()))
                .build();
    }

    @Test
    @DisplayName("Phát sinh: dựng lại bản trước đúng thứ tự dòng, giữ cọc, lưu version mới SENT không hạn, created_by = trưởng nhóm")
    void revise_Success() {
        bookingIn(BookingStatus.ASSIGNED);
        when(quotePricingService.reprice(any(), any())).thenAnswer(inv -> withSurcharge(inv.getArgument(0)));

        QuotationResponse response = service.revise(BOOKING_ID, surchargeChange(), LEADER_ID, "Phát sinh tại điểm đi");

        ArgumentCaptor<PricingResult> previous = ArgumentCaptor.forClass(PricingResult.class);
        verify(quotePricingService).reprice(previous.capture(), any());
        assertThat(previous.getValue().lines()).extracting(PricingResult.Line::category)
                .containsExactly(QuoteItemCategory.VEHICLE, QuoteItemCategory.LABOR, QuoteItemCategory.MATERIAL);
        assertThat(previous.getValue().depositRequired()).isEqualByComparingTo("600000");
        assertThat(previous.getValue().basis().workers()).isEqualTo(3);

        Quotation revision = stored.get(1);
        assertThat(revision.getVersion()).isEqualTo(2);
        assertThat(revision.getStatus()).isEqualTo(QuotationStatus.SENT);
        assertThat(revision.getValidUntil()).isNull();
        assertThat(revision.getCreatedBy().getId()).isEqualTo(LEADER_ID);
        assertThat(revision.getDepositRequired()).isEqualByComparingTo("600000");
        assertThat(revision.getFinalAmount()).isEqualByComparingTo("2100000");
        assertThat(revision.getItems().get(3).getCategory()).isEqualTo(QuoteItemCategory.SURCHARGE);
        assertThat(revision.getItems().get(3).getNote()).isNotBlank();
        assertThat(revision.getItems().get(3).isOffCatalog()).isTrue();
        // Bản ACCEPTED giữ hiệu lực tới khi khách chấp nhận bản mới
        assertThat(accepted.getStatus()).isEqualTo(QuotationStatus.ACCEPTED);
        assertThat(response.getVersion()).isEqualTo(2);
        verify(bookingAuditLogger).log(eq(BOOKING_ID), eq(LEADER_ID), eq(QuotationAuditAction.QUOTE_REVISED), anyString());
    }

    @Test
    @DisplayName("Phát sinh khi đã có bản SENT khác → bản đó SUPERSEDED")
    void revise_SupersedesPendingSent() {
        bookingIn(BookingStatus.IN_TRANSIT);
        Quotation pending = quotationRepository.save(Quotation.builder().version(2).status(QuotationStatus.SENT).build());
        when(quotePricingService.reprice(any(), any())).thenAnswer(inv -> withSurcharge(inv.getArgument(0)));

        service.revise(BOOKING_ID, surchargeChange(), LEADER_ID, null);

        assertThat(pending.getStatus()).isEqualTo(QuotationStatus.SUPERSEDED);
        assertThat(stored.get(2).getVersion()).isEqualTo(3);
    }

    @Test
    @DisplayName("Đơn chưa có bản ACCEPTED → 6008")
    void revise_NoEffective_Throws() {
        bookingIn(BookingStatus.ASSIGNED);
        accepted.setStatus(QuotationStatus.SUPERSEDED);

        assertThatThrownBy(() -> service.revise(BOOKING_ID, surchargeChange(), LEADER_ID, null))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_QUOTATION_NO_EFFECTIVE);
    }

    @Test
    @DisplayName("Phát sinh khi đơn chưa gán đội (chờ cọc) → 4002")
    void revise_WrongStatus_Throws() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);

        assertThatThrownBy(() -> service.revise(BOOKING_ID, surchargeChange(), LEADER_ID, null))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
        verify(quotePricingService, never()).reprice(any(), any());
    }

    @Test
    @DisplayName("Sửa giờ thiếu lý do → lỗi 3019 của engine trả nguyên, không lưu version mới")
    void revise_HoursWithoutReason_PropagatesEngineError() {
        bookingIn(BookingStatus.PENDING_PAYMENT_OR_CLAIM);
        when(quotePricingService.reprice(any(), any()))
                .thenThrow(new AppException(ErrorCode.ERR_PRICE_HOURS_REASON_REQUIRED, "giờ khác giờ hệ thống ghi"));

        QuoteChanges changes = QuoteChanges.builder().hours(new BigDecimal("6")).recordedHours(new BigDecimal("5.5")).build();
        assertThatThrownBy(() -> service.revise(BOOKING_ID, changes, LEADER_ID, null, true))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_PRICE_HOURS_REASON_REQUIRED);
        assertThat(stored).hasSize(1);
    }

    @Test
    @DisplayName("Quyết toán không đổi tiền → không lập version mới, trả bản ACCEPTED hiện tại")
    void settle_NoMoneyChange_KeepsEffective() {
        bookingIn(BookingStatus.PENDING_PAYMENT_OR_CLAIM);
        when(quotePricingService.reprice(any(), any())).thenAnswer(inv -> inv.getArgument(0));

        QuotationResponse response = service.revise(BOOKING_ID,
                QuoteChanges.builder().hours(new BigDecimal("4")).build(), LEADER_ID, null, true);

        assertThat(response.getVersion()).isEqualTo(1);
        assertThat(response.getStatus()).isEqualTo(QuotationStatus.ACCEPTED);
        assertThat(stored).hasSize(1);
        verify(bookingAuditLogger, never()).log(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Quyết toán đổi tiền (vật tư thực dùng) → version mới SENT không hạn")
    void settle_MoneyChanged_SavesVersion() {
        bookingIn(BookingStatus.PENDING_PAYMENT_OR_CLAIM);
        when(quotePricingService.reprice(any(), any())).thenAnswer(inv -> withSurcharge(inv.getArgument(0)));

        QuoteChanges changes = QuoteChanges.builder()
                .quantityChanges(List.of(new QuoteChanges.QuantityChange(2, new BigDecimal("12")))).build();
        service.revise(BOOKING_ID, changes, LEADER_ID, "Quyết toán", true);

        assertThat(stored).hasSize(2);
        assertThat(stored.get(1).getValidUntil()).isNull();
    }

    @Test
    @DisplayName("Quyết toán khi đơn mới ASSIGNED → 4002")
    void settle_WrongStatus_Throws() {
        bookingIn(BookingStatus.ASSIGNED);

        assertThatThrownBy(() -> service.revise(BOOKING_ID, QuoteChanges.builder().build(), LEADER_ID, null, true))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_INVALID_STATUS);
    }

    @Test
    @DisplayName("Không có nội dung thay đổi → 1001")
    void revise_NullChanges_Throws() {
        assertThatThrownBy(() -> service.revise(BOOKING_ID, null, LEADER_ID, null))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_INVALID_INPUT);
    }
}
