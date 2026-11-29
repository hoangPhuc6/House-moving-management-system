package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.ServicePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult.Line;
import com.example.house_moving_service.modules.pricing.engine.model.SystemServiceCode;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Phụ phí lầu và hẻm (dòng SURCHARGE). Hàm thuần: không đọc DB.
 *
 * <ul>
 *   <li>Lầu: mỗi đầu có lầu phải khiêng bộ thì 1 dòng, số lầu × giá SURCHARGE_STAIRS.</li>
 *   <li>Hẻm: mỗi đầu có hẻm phải khiêng bộ thì 1 dòng, ⌈số mét / 50⌉ đoạn × giá SURCHARGE_DEEP_ALLEY.</li>
 * </ul>
 * Thứ tự dòng: lầu điểm đi, lầu điểm đến, hẻm điểm đi, hẻm điểm đến. Đầu nào 0 lầu / 0 m thì không có dòng.
 */
public final class AccessSurchargeCalculator {

    /** Độ dài 1 đoạn hẻm tính phí (m), khớp đơn vị "đoạn 50m" của dịch vụ SURCHARGE_DEEP_ALLEY. */
    static final int ALLEY_SEGMENT_M = 50;

    private AccessSurchargeCalculator() {
    }

    public static List<Line> lines(PricingInput input, PriceBook book) {
        List<Line> lines = new ArrayList<>();
        addStairs(lines, book, "Điểm đi", input.floorsFrom());
        addStairs(lines, book, "Điểm đến", input.floorsTo());
        addAlley(lines, book, "Điểm đi", input.alleyFromM());
        addAlley(lines, book, "Điểm đến", input.alleyToM());
        return lines;
    }

    /** Số đoạn hẻm tính phí: làm tròn lên theo đoạn 50 m. Ví dụ 50 m → 1, 60 m → 2, 0 m → 0. */
    public static int alleySegments(int meters) {
        return meters <= 0 ? 0 : (meters + ALLEY_SEGMENT_M - 1) / ALLEY_SEGMENT_M;
    }

    /** Note "Điểm đi 2 lầu" như đặc tả. */
    private static void addStairs(List<Line> lines, PriceBook book, String side, int floors) {
        if (floors <= 0) {
            return;
        }
        ServicePrice stairs = PriceBookLookup.systemService(book, SystemServiceCode.SURCHARGE_STAIRS);
        lines.add(line(stairs, floors, side + " " + floors + " lầu"));
    }

    /** Note "Điểm đi hẻm 60 m, tính 2 đoạn 50 m". */
    private static void addAlley(List<Line> lines, PriceBook book, String side, int meters) {
        int segments = alleySegments(meters);
        if (segments == 0) {
            return;
        }
        ServicePrice alley = PriceBookLookup.systemService(book, SystemServiceCode.SURCHARGE_DEEP_ALLEY);
        lines.add(line(alley, segments,
                side + " hẻm " + meters + " m, tính " + segments + " đoạn " + ALLEY_SEGMENT_M + " m"));
    }

    private static Line line(ServicePrice service, int quantity, String note) {
        BigDecimal qty = BigDecimal.valueOf(quantity);
        return Line.builder()
                .category(QuoteItemCategory.SURCHARGE)
                .serviceId(service.id())
                .itemName(service.name())
                .unit(service.unit())
                .quantity(qty)
                .unitPrice(service.price())
                .lineAmount(qty.multiply(service.price()))
                .note(note)
                .build();
    }
}
