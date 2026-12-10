package com.example.house_moving_service.modules.quotation.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.pricing.engine.NoteFormat;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges;
import com.example.house_moving_service.modules.pricing.service.QuotePricingService;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.entity.Quotation;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.quotation.mapper.QuotationMapper;
import com.example.house_moving_service.modules.quotation.repository.QuotationRepository;
import com.example.house_moving_service.modules.quotation.service.QuoteRevisionService;
import com.example.house_moving_service.modules.quotation.util.QuotationAuditAction;
import com.example.house_moving_service.modules.voucher.dto.VoucherDiscountRule;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
@Slf4j
@RequiredArgsConstructor
public class QuoteRevisionServiceImpl implements QuoteRevisionService {

    /** Bản phát sinh: đội đã được gán, đang ở điểm đi hoặc đang chở. */
    private static final Set<BookingStatus> REVISION_STATUSES =
            EnumSet.of(BookingStatus.ASSIGNED, BookingStatus.IN_TRANSIT);

    /** Bản quyết toán: đang chở hoặc đã bàn giao, chưa thu tiền cuối. */
    private static final Set<BookingStatus> SETTLEMENT_STATUSES =
            EnumSet.of(BookingStatus.IN_TRANSIT, BookingStatus.PENDING_PAYMENT_OR_CLAIM);

    private final QuotationRepository quotationRepository;
    private final QuotationVersionWriter versionWriter;
    private final QuotationResponseAssembler responseAssembler;
    private final QuotationMapper quotationMapper;
    private final QuotePricingService quotePricingService;
    private final BookingWorkflowService bookingWorkflowService;
    private final BookingAuditLogger bookingAuditLogger;
    private final QuoteVoucherDiscount quoteVoucherDiscount;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QuotationResponse revise(Integer bookingId, QuoteChanges changes, Long actorUserId, String note) {
        return revise(bookingId, changes, actorUserId, note, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public QuotationResponse revise(Integer bookingId, QuoteChanges changes, Long actorUserId, String note,
                                    boolean settlement) {
        String kind = settlement ? "Bản quyết toán" : "Bản phát sinh";
        log.info("{} for booking id: {} by user: {}", kind, bookingId, actorUserId);
        if (changes == null) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "thiếu nội dung thay đổi");
        }

        BookingSnapshot snapshot = bookingWorkflowService.lockForUpdate(bookingId);
        if (!(settlement ? SETTLEMENT_STATUSES : REVISION_STATUSES).contains(snapshot.status())) {
            throw new AppException(ErrorCode.ERR_BOOKING_INVALID_STATUS);
        }

        // Bản trước = báo giá đang hiệu lực, dòng theo id tăng dần (QuantityChange đổi theo vị trí dòng)
        Quotation effective = quotationRepository
                .findTopByBookingIdAndStatusOrderByVersionDesc(bookingId, QuotationStatus.ACCEPTED)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_QUOTATION_NO_EFFECTIVE));
        PricingResult previous = quotationMapper.toPricingResult(effective);
        // Đơn có voucher: số giảm tính lại theo tổng mới (kiểm lại min_order_value); không voucher: giữ số giảm cũ
        VoucherDiscountRule voucher = quoteVoucherDiscount.ruleOf(snapshot).orElse(null);
        PricingResult result = voucher == null
                ? quotePricingService.reprice(previous, changes)
                : quotePricingService.reprice(previous, changes, quoteVoucherDiscount.discountOf(voucher));

        // Quyết toán không đổi tiền (so sau khi đã tính lại số giảm): bản đang hiệu lực chính là số quyết toán
        if (settlement && sameMoney(previous, result)) {
            log.info("Settlement of booking id: {} changes no amount, keep quotation version {}",
                    bookingId, effective.getVersion());
            // Gửi lại thay mọi bản sau bản hiệu lực: bản SENT còn chờ (khách xác nhận sẽ không chấp nhận nhầm bản cũ)
            // và bản khách đã từ chối (để bản mới nhất không còn là REJECTED, khách xác nhận được tiếp)
            List<Quotation> replaced = quotationRepository.findAllByBookingIdAndStatusIn(bookingId,
                            EnumSet.of(QuotationStatus.SENT, QuotationStatus.REJECTED)).stream()
                    .filter(q -> q.getVersion() > effective.getVersion())
                    .toList();
            replaced.forEach(q -> q.setStatus(QuotationStatus.SUPERSEDED));
            quotationRepository.saveAll(replaced);
            return responseAssembler.toResponse(effective);
        }

        // Lập sau khi đã cọc nên không có hạn; bản SENT đang chờ (nếu có) → SUPERSEDED
        Quotation quotation = versionWriter.saveNewVersion(bookingId, result, null, actorUserId, null,
                QuoteVoucherDiscount.noteWithReason(trimToNull(note), voucher, result));
        bookingAuditLogger.log(bookingId, actorUserId, QuotationAuditAction.QUOTE_REVISED,
                kind + " phiên bản " + quotation.getVersion() + ": " + NoteFormat.money(quotation.getFinalAmount())
                        + " đ (đang hiệu lực: phiên bản " + effective.getVersion() + ", "
                        + NoteFormat.money(effective.getFinalAmount()) + " đ)"
                        + QuoteVoucherDiscount.auditSuffix(voucher, result));
        return responseAssembler.toResponse(quotation);
    }

    private static boolean sameMoney(PricingResult previous, PricingResult result) {
        return previous.amount().compareTo(result.amount()) == 0
                && previous.finalAmount().compareTo(result.finalAmount()) == 0;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
