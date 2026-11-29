package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.VehiclePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult.Line;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Phí ngoài vùng (dòng OUT_OF_AREA). Hàm thuần: không đọc DB, không gọi bản đồ.
 *
 * <p>Km vượt = max(0, bãi → điểm đi − bán kính) + max(0, bãi → điểm đến − bán kính); km từ bãi được làm
 * tròn theo {@link KmRounding} trước khi trừ. Mỗi loại xe 1 dòng, đơn giá = giá ngoài vùng của loại xe,
 * số lượng = km vượt × số xe loại đó (mỗi xe đều phải chạy phần km vượt).
 */
public final class OutOfAreaFeeCalculator {

    private static final String UNIT = "km";

    private OutOfAreaFeeCalculator() {
    }

    /** Các dòng OUT_OF_AREA; không vượt bán kính ở đầu nào thì trả danh sách rỗng. */
    public static List<Line> lines(PricingInput input, PriceBook book) {
        BigDecimal radius = book.settings().serviceRadiusKm();
        Side pickup = Side.of("Điểm đi", input.depotToPickupKm(), radius);
        Side dropoff = Side.of("Điểm đến", input.depotToDropoffKm(), radius);
        BigDecimal overKm = KmRounding.round(pickup.overKm().add(dropoff.overKm()));
        if (overKm.signum() == 0) {
            return List.of();
        }

        String sides = describe(pickup, dropoff, overKm);
        List<Line> lines = new ArrayList<>();
        for (VehicleItem item : input.vehicles()) {
            VehiclePrice type = PriceBookLookup.vehicleType(book, item.vehicleTypeId());
            BigDecimal quantity = overKm.multiply(BigDecimal.valueOf(item.quantity()));
            String note = item.quantity() > 1 ? sides + " × " + item.quantity() + " xe" : sides;
            lines.add(Line.builder()
                    .category(QuoteItemCategory.OUT_OF_AREA)
                    .vehicleTypeId(type.id())
                    .itemName("Phí ngoài vùng, " + lowerFirst(type.name()))
                    .unit(UNIT)
                    .quantity(quantity)
                    .unitPrice(type.outOfAreaPricePerKm())
                    .lineAmount(quantity.multiply(type.outOfAreaPricePerKm()))
                    .note(note)
                    .build());
        }
        return lines;
    }

    /**
     * Một đầu vượt: "Điểm đến cách bãi 24 km, vượt 4 km" (đúng như đặc tả).
     * Hai đầu vượt: "Điểm đi cách bãi 25 km, vượt 5 km; điểm đến cách bãi 24 km, vượt 4 km; tổng vượt 9 km".
     */
    private static String describe(Side pickup, Side dropoff, BigDecimal overKm) {
        List<String> parts = new ArrayList<>();
        for (Side side : List.of(pickup, dropoff)) {
            if (side.overKm().signum() > 0) {
                parts.add(side.describe());
            }
        }
        String text = String.join("; ", parts);
        if (parts.size() > 1) {
            text += "; tổng vượt " + NoteFormat.number(overKm) + " km";
        }
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private static String lowerFirst(String name) {
        return name.isEmpty() ? name : Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }

    /**
     * Khoảng cách từ bãi tới một đầu.
     *
     * @param rawKm  km bên gọi đưa vào; null = không có số liệu, coi như không vượt
     * @param km     km đã làm tròn
     * @param overKm phần vượt bán kính (≥ 0)
     */
    private record Side(String label, BigDecimal rawKm, BigDecimal km, BigDecimal overKm) {

        static Side of(String label, BigDecimal rawKm, BigDecimal radius) {
            if (rawKm == null) {
                return new Side(label, null, null, BigDecimal.ZERO);
            }
            BigDecimal km = KmRounding.round(rawKm);
            return new Side(label, rawKm, km, km.subtract(radius).max(BigDecimal.ZERO));
        }

        String describe() {
            String text = label.toLowerCase() + " cách bãi " + NoteFormat.number(km) + " km";
            if (rawKm.compareTo(km) != 0) {
                text += " (" + NoteFormat.number(rawKm) + " km làm tròn lên)";
            }
            return text + ", vượt " + NoteFormat.number(overKm) + " km";
        }
    }
}
