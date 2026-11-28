package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.Tier;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.VehiclePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult.Line;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Tiền xe theo bậc km (dòng VEHICLE). Hàm thuần: không đọc DB, không gọi bản đồ.
 *
 * <p>Tiền 1 xe = max(Σ số km rơi vào từng bậc × giá bậc, giá tối thiểu của loại xe).
 * Km điểm đi → điểm đến được làm tròn theo {@link KmRounding} trước khi tính.
 * Mỗi loại xe 1 dòng, số lượng = số xe loại đó.
 */
public final class VehicleFareCalculator {

    private static final String UNIT = "xe";

    private VehicleFareCalculator() {
    }

    /** Các dòng VEHICLE của đầu vào, theo thứ tự loại xe trong đầu vào. */
    public static List<Line> lines(PricingInput input, PriceBook book) {
        BigDecimal km = KmRounding.round(input.distanceKm());
        List<Line> lines = new ArrayList<>();
        for (VehicleItem item : input.vehicles()) {
            VehiclePrice type = book.vehicleType(item.vehicleTypeId())
                    .orElseThrow(() -> new AppException(ErrorCode.ERR_PRICE_INVALID_INPUT,
                            "không có loại xe id " + item.vehicleTypeId() + " trong bảng giá"));
            Fare fare = fare(type, km);
            BigDecimal quantity = BigDecimal.valueOf(item.quantity());
            lines.add(Line.builder()
                    .category(QuoteItemCategory.VEHICLE)
                    .vehicleTypeId(type.id())
                    .itemName(type.name())
                    .unit(UNIT)
                    .quantity(quantity)
                    .unitPrice(fare.amount())
                    .lineAmount(fare.amount().multiply(quantity))
                    .note(note(input.distanceKm(), km, fare))
                    .build());
        }
        return lines;
    }

    /**
     * Tiền 1 xe cho số km đã làm tròn.
     *
     * @param km số km đã làm tròn (số nguyên)
     */
    public static Fare fare(VehiclePrice type, BigDecimal km) {
        if (type.tiers().isEmpty()) {
            throw new AppException(ErrorCode.ERR_PRICE_INVALID_INPUT, "loại xe " + type.name() + " chưa có bậc giá");
        }

        List<String> parts = new ArrayList<>();
        BigDecimal byTiers = BigDecimal.ZERO;
        for (Tier tier : type.tiers()) {
            BigDecimal end = tier.toKm() == null ? km : km.min(tier.toKm());
            BigDecimal kmInTier = end.subtract(tier.fromKm());
            if (kmInTier.signum() <= 0) {
                continue;
            }
            byTiers = byTiers.add(kmInTier.multiply(tier.pricePerKm()));
            parts.add(NoteFormat.number(kmInTier) + " × " + NoteFormat.money(tier.pricePerKm()));
        }
        byTiers = byTiers.setScale(0, RoundingMode.HALF_UP);

        boolean minFareApplied = byTiers.compareTo(type.minFare()) < 0;
        BigDecimal amount = minFareApplied ? type.minFare().setScale(0, RoundingMode.HALF_UP) : byTiers;
        return new Fare(amount, byTiers, minFareApplied, String.join(" + ", parts));
    }

    /**
     * "14 km: 10 × 30.000 + 4 × 20.000";
     * km lẻ: "15 km (14,3 km làm tròn lên): 10 × 30.000 + 5 × 20.000";
     * dưới giá tối thiểu: "2 km: 2 × 30.000 = 60.000, áp giá tối thiểu 150.000".
     */
    private static String note(BigDecimal rawKm, BigDecimal km, Fare fare) {
        StringBuilder note = new StringBuilder(NoteFormat.number(km)).append(" km");
        if (rawKm.compareTo(km) != 0) {
            note.append(" (").append(NoteFormat.number(rawKm)).append(" km làm tròn lên)");
        }
        if (fare.breakdown().isEmpty()) {
            note.append(": áp giá tối thiểu ").append(NoteFormat.money(fare.amount()));
            return note.toString();
        }
        note.append(": ").append(fare.breakdown());
        if (fare.minFareApplied()) {
            note.append(" = ").append(NoteFormat.money(fare.byTiers()))
                    .append(", áp giá tối thiểu ").append(NoteFormat.money(fare.amount()));
        }
        return note.toString();
    }

    /**
     * Tiền 1 xe.
     *
     * @param amount         số tiền tính (đã áp giá tối thiểu)
     * @param byTiers        tổng theo bậc, trước khi so với giá tối thiểu
     * @param minFareApplied true nếu tổng theo bậc thấp hơn giá tối thiểu
     * @param breakdown      diễn giải theo bậc, ví dụ "10 × 30.000 + 4 × 20.000"
     */
    public record Fare(BigDecimal amount, BigDecimal byTiers, boolean minFareApplied, String breakdown) {
    }
}
