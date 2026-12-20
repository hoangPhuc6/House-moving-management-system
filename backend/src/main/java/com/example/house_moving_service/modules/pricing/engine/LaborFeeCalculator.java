package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.ServicePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult.Line;
import com.example.house_moving_service.modules.pricing.engine.model.SystemServiceCode;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Nhân công và ngoài giờ (2 dòng LABOR). Hàm thuần: không đọc DB.
 *
 * <ul>
 *   <li>Nhân công: số người bốc xếp (chưa tính tài xế) × giá LABOR. Giá này đã gồm labor_included_hours giờ.</li>
 *   <li>Ngoài giờ: phần giờ dự kiến vượt labor_included_hours, làm tròn lên theo overtime_block_minutes,
 *       × số người × giá LABOR_OVERTIME (đơn vị người·giờ). Không vượt thì không có dòng.</li>
 * </ul>
 */
public final class LaborFeeCalculator {

    private static final BigDecimal SIXTY = new BigDecimal("60");

    private LaborFeeCalculator() {
    }

    /** Dòng nhân công, và dòng ngoài giờ nếu có; không có người đi thì trả rỗng. */
    public static List<Line> lines(PricingInput input, PriceBook book) {
        if (input.workers() <= 0) {
            return List.of();
        }
        PricingSettingsSnapshot settings = book.settings();
        BigDecimal workers = BigDecimal.valueOf(input.workers());
        List<Line> lines = new ArrayList<>();

        ServicePrice labor = PriceBookLookup.systemService(book, SystemServiceCode.LABOR);
        lines.add(line(labor, workers, "Đã gồm " + NoteFormat.number(settings.laborIncludedHours()) + " giờ"));

        BigDecimal overtimeHours = overtimeHours(input.estimatedHours(), settings);
        if (overtimeHours.signum() > 0) {
            ServicePrice overtime = PriceBookLookup.systemService(book, SystemServiceCode.LABOR_OVERTIME);
            lines.add(line(overtime, overtimeHours.multiply(workers),
                    input.workers() + " người × " + NoteFormat.number(overtimeHours) + " giờ (dự kiến "
                            + NoteFormat.number(input.estimatedHours()) + "h)"));
        }
        return lines;
    }

    /**
     * Số giờ ngoài của 1 người, đã làm tròn lên theo block. Ví dụ block 30 phút: 5h → 1; 4,2h → 0,5; 4h → 0.
     * Giờ dự kiến để trống thì coi như không có ngoài giờ.
     */
    public static BigDecimal overtimeHours(BigDecimal estimatedHours, PricingSettingsSnapshot settings) {
        if (estimatedHours == null) {
            return BigDecimal.ZERO;
        }
        return roundUpToBlock(estimatedHours.subtract(settings.laborIncludedHours()), settings.overtimeBlockMinutes());
    }

    /**
     * Làm tròn lên một khoảng giờ theo block phút. Ví dụ block 30 phút: 1,2h → 1,5; 0,5h → 0,5; ≤ 0 → 0.
     * Dùng cho giờ ngoài khi báo giá và phần giờ lố khi lập bản sửa, bản quyết toán.
     */
    public static BigDecimal roundUpToBlock(BigDecimal hours, int blockMinutes) {
        BigDecimal overMinutes = hours.multiply(SIXTY);
        if (overMinutes.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal block = BigDecimal.valueOf(blockMinutes);
        BigDecimal blocks = overMinutes.divide(block, 0, RoundingMode.CEILING);
        // Block không chia hết 60 phút (vd 20 phút) thì giờ lẻ vô hạn: giữ 2 chữ số như cột quantity
        return blocks.multiply(block).divide(SIXTY, 2, RoundingMode.HALF_UP).stripTrailingZeros();
    }

    private static Line line(ServicePrice service, BigDecimal quantity, String note) {
        return Line.builder()
                .category(QuoteItemCategory.LABOR)
                .serviceId(service.id())
                .itemName(service.name())
                .unit(service.unit())
                .quantity(quantity)
                .unitPrice(service.price())
                .lineAmount(quantity.multiply(service.price()))
                .note(note)
                .build();
    }
}
