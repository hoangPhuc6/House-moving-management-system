package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult.Basis;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult.Line;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Engine tính giá báo giá: điểm vào duy nhất bên gọi cần biết. Hàm thuần: không đọc DB, không gọi bản đồ.
 *
 * <p>Kiểm tra đầu vào trước ({@link PricingInputValidator}), sai thì dừng, không tính gì. Sau đó gọi lần lượt
 * từng phần tính để gom các dòng (đúng thứ tự trên báo giá của đặc tả), rồi tính tổng, giảm giá,
 * tổng sau giảm, cọc và căn cứ báo giá.
 *
 * <p>Không có phụ phí lầu, hẻm: nhân công tính theo giờ nên công khiêng lầu, hẻm đã nằm trong số giờ.
 * Số lầu, số mét hẻm chỉ ghi vào căn cứ báo giá.
 */
public final class QuotePricingEngine {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private QuotePricingEngine() {
    }

    public static PricingResult price(PricingInput input, PriceBook book) {
        return price(input, book, null);
    }

    /**
     * Như {@link #price(PricingInput, PriceBook)}, nhưng số giảm tính từ tổng trước giảm (ví dụ voucher do bên gọi
     * tính); {@code input.discountAmount()} khi đó bỏ qua. {@code discountOf} null = dùng {@code input.discountAmount()}.
     */
    public static PricingResult price(PricingInput input, PriceBook book, UnaryOperator<BigDecimal> discountOf) {
        PricingInputValidator.validate(input, book);

        List<Line> lines = new ArrayList<>();
        lines.addAll(VehicleFareCalculator.lines(input, book));
        lines.addAll(OutOfAreaFeeCalculator.lines(input, book));
        lines.addAll(LaborFeeCalculator.lines(input, book));
        lines.addAll(ServiceItemCalculator.lines(input, book));
        lines.replaceAll(QuotePricingEngine::roundAmount);

        BigDecimal amount = lines.stream().map(Line::lineAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal discount = money(discountOf == null ? input.discountAmount() : discountOf.apply(amount));
        if (discount.signum() < 0) {
            throw new AppException(ErrorCode.ERR_PRICE_DISCOUNT_INVALID, "số tiền giảm không được âm");
        }
        if (discount.compareTo(amount) > 0) {
            throw new AppException(ErrorCode.ERR_PRICE_DISCOUNT_INVALID, "giảm " + NoteFormat.money(discount)
                    + " lớn hơn tổng báo giá " + NoteFormat.money(amount));
        }
        BigDecimal finalAmount = amount.subtract(discount);
        if (input.lockedDeposit() != null && input.lockedDeposit().compareTo(finalAmount) > 0) {
            throw new AppException(ErrorCode.ERR_PRICE_DEPOSIT_INVALID, "cọc " + NoteFormat.money(input.lockedDeposit())
                    + " lớn hơn tổng báo giá sau giảm " + NoteFormat.money(finalAmount));
        }

        return PricingResult.builder()
                .lines(lines)
                .amount(amount)
                .discountAmount(discount)
                .finalAmount(finalAmount)
                .depositRequired(deposit(finalAmount, input.lockedDeposit(), book.settings()))
                .basis(basis(input, book.settings()))
                .build();
    }

    /**
     * Phí chờ khách ở hiện trường (không thuộc báo giá), xem {@link WaitFeeCalculator}.
     * Đặt ở đây để bên gọi chỉ cần biết một class của engine.
     */
    public static BigDecimal waitFee(int waitingMinutes, PriceBook book) {
        return WaitFeeCalculator.waitFee(waitingMinutes, book);
    }

    /**
     * Cọc: số cọc giữ nguyên nếu bên gọi truyền (báo giá gửi sau khi khách đã cọc),
     * ngược lại tổng sau giảm × % cọc / 100, làm tròn theo đồng.
     */
    static BigDecimal deposit(BigDecimal finalAmount, BigDecimal lockedDeposit, PricingSettingsSnapshot settings) {
        if (lockedDeposit != null) {
            return money(lockedDeposit);
        }
        return money(finalAmount.multiply(settings.depositPercent()).divide(HUNDRED, 2, RoundingMode.HALF_UP));
    }

    /** Căn cứ báo giá để lưu vào quotations: km đã làm tròn, bán kính lúc tính, số người, giờ, lầu, hẻm. */
    private static Basis basis(PricingInput input, PricingSettingsSnapshot settings) {
        return Basis.builder()
                .distanceKm(roundKm(input.distanceKm()))
                .depotToPickupKm(roundKm(input.depotToPickupKm()))
                .depotToDropoffKm(roundKm(input.depotToDropoffKm()))
                .serviceRadiusKm(settings.serviceRadiusKm())
                .workers(input.workers())
                .estimatedHours(input.estimatedHours())
                .floorsFrom(input.floorsFrom())
                .floorsTo(input.floorsTo())
                .alleyFromM(input.alleyFromM())
                .alleyToM(input.alleyToM())
                .build();
    }

    /** Thành tiền mỗi dòng làm tròn theo đồng, để tổng báo giá là số nguyên đồng. */
    private static Line roundAmount(Line line) {
        BigDecimal rounded = money(line.lineAmount());
        if (rounded.compareTo(line.lineAmount()) == 0) {
            return line;
        }
        return Line.builder()
                .category(line.category())
                .vehicleTypeId(line.vehicleTypeId())
                .serviceId(line.serviceId())
                .itemName(line.itemName())
                .unit(line.unit())
                .quantity(line.quantity())
                .unitPrice(line.unitPrice())
                .lineAmount(rounded)
                .isOffCatalog(line.isOffCatalog())
                .note(line.note())
                .build();
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(0, RoundingMode.HALF_UP);
    }

    private static BigDecimal roundKm(BigDecimal km) {
        return km == null ? null : KmRounding.round(km);
    }
}
