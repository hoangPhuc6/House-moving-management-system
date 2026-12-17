package com.example.house_moving_service.modules.quotation.service.impl;

import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.pricing.engine.NoteFormat;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.voucher.dto.VoucherDiscountRule;
import com.example.house_moving_service.modules.voucher.service.VoucherLookupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * Voucher trên báo giá (D-08): mọi version báo giá của đơn có voucher đều tính lại discount_amount theo voucher và
 * tổng trước giảm của chính version đó. Pricing không biết voucher: bên này đưa cách tính số giảm vào
 * {@code QuotePricingService}.
 */
@Component
@Slf4j
@RequiredArgsConstructor
class QuoteVoucherDiscount {

    private final VoucherLookupService voucherLookupService;

    /** Voucher khách giữ trên đơn; rỗng nếu đơn không dùng voucher. */
    Optional<VoucherDiscountRule> ruleOf(BookingSnapshot booking) {
        if (booking.voucherId() == null) {
            return Optional.empty();
        }
        Optional<VoucherDiscountRule> rule = voucherLookupService.findRule(booking.voucherId());
        if (rule.isEmpty()) {
            log.warn("Booking id: {} holds voucher id: {} that no longer exists, quote without voucher",
                    booking.id(), booking.voucherId());
        }
        return rule;
    }

    /** Tổng trước giảm → số giảm theo voucher (0 nếu chưa đạt min_order_value). */
    UnaryOperator<BigDecimal> discountOf(VoucherDiscountRule rule) {
        return amount -> voucherLookupService.discountFor(rule, amount);
    }

    /** Ghi vào nhật ký: " (voucher TET2027: giảm 150.000 đ)". Rỗng nếu không có voucher. */
    static String auditSuffix(VoucherDiscountRule rule, PricingResult result) {
        if (rule == null) {
            return "";
        }
        if (!rule.meetsMinOrder(result.amount())) {
            return " (voucher " + rule.code() + ": chưa đạt giá trị tối thiểu "
                    + NoteFormat.money(rule.minOrderValue()) + " đ, không giảm)";
        }
        return " (voucher " + rule.code() + ": giảm " + NoteFormat.money(result.discountAmount()) + " đ)";
    }

    /**
     * Ghi chú báo giá: không còn đạt min_order_value thì nối lý do giảm 0 để khách thấy (schema: ghi lý do ở
     * quotations.note). Ngược lại giữ nguyên ghi chú.
     */
    static String noteWithReason(String note, VoucherDiscountRule rule, PricingResult result) {
        if (rule == null || rule.meetsMinOrder(result.amount())) {
            return note;
        }
        String reason = "Voucher " + rule.code() + " không được áp: tổng " + NoteFormat.money(result.amount())
                + " đ chưa đạt giá trị tối thiểu " + NoteFormat.money(rule.minOrderValue()) + " đ";
        return note == null ? reason : note + "\n" + reason;
    }
}
