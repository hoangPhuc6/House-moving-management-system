package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.catalog.enums.ServiceTypeCode;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.ServicePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.OffCatalogItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult.Line;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Vật tư, dịch vụ thêm và khoản ngoài bảng giá. Hàm thuần: không đọc DB.
 *
 * <ul>
 *   <li>Vật tư và dịch vụ thêm: dịch vụ trong bảng giá, số lượng × giá. Loại dòng lấy theo loại dịch vụ
 *       (PACKING → MATERIAL, ASSEMBLY → SERVICE, SURCHARGE → SURCHARGE, LABOR → LABOR).</li>
 *   <li>Khoản ngoài bảng giá: người lập tự nhập tên, loại dòng, đơn vị, số lượng, đơn giá;
 *       isOffCatalog = true, bắt buộc có note để giải thích.</li>
 * </ul>
 * Thứ tự dòng: vật tư, dịch vụ thêm, khoản ngoài bảng giá; trong mỗi nhóm giữ thứ tự đầu vào.
 */
public final class ServiceItemCalculator {

    private ServiceItemCalculator() {
    }

    public static List<Line> lines(PricingInput input, PriceBook book) {
        List<Line> lines = new ArrayList<>();
        input.materials().forEach(item -> lines.add(catalogLine(item, book)));
        input.extras().forEach(item -> lines.add(catalogLine(item, book)));
        input.offCatalog().forEach(item -> lines.add(offCatalogLine(item)));
        return lines;
    }

    /** Loại dòng báo giá của một dịch vụ, theo loại dịch vụ của nó. */
    public static QuoteItemCategory categoryOf(ServiceTypeCode typeCode) {
        return switch (typeCode) {
            case PACKING -> QuoteItemCategory.MATERIAL;
            case ASSEMBLY -> QuoteItemCategory.SERVICE;
            case SURCHARGE -> QuoteItemCategory.SURCHARGE;
            case LABOR -> QuoteItemCategory.LABOR;
        };
    }

    private static Line catalogLine(ServiceItem item, PriceBook book) {
        ServicePrice service = PriceBookLookup.service(book, item.serviceId());
        return Line.builder()
                .category(categoryOf(service.typeCode()))
                .serviceId(service.id())
                .itemName(service.name())
                .unit(service.unit())
                .quantity(item.quantity())
                .unitPrice(service.price())
                .lineAmount(item.quantity().multiply(service.price()))
                .note(blankToNull(item.note()))
                .build();
    }

    private static Line offCatalogLine(OffCatalogItem item) {
        if (item.name() == null || item.name().isBlank()) {
            throw invalid("khoản ngoài bảng giá phải có tên");
        }
        String name = item.name().trim();
        if (blankToNull(item.note()) == null) {
            throw invalid("khoản ngoài bảng giá \"" + name + "\" phải có ghi chú giải thích");
        }
        if (item.category() == null) {
            throw invalid("khoản ngoài bảng giá \"" + name + "\" phải chọn loại dòng");
        }
        // Dòng xe và phí ngoài vùng luôn gắn loại xe và do engine tự tính, không nhập tay
        if (item.category() == QuoteItemCategory.VEHICLE || item.category() == QuoteItemCategory.OUT_OF_AREA) {
            throw invalid("khoản ngoài bảng giá \"" + name + "\" không được thuộc loại " + item.category());
        }
        return Line.builder()
                .category(item.category())
                .itemName(name)
                .unit(blankToNull(item.unit()))
                .quantity(item.quantity())
                .unitPrice(item.unitPrice())
                .lineAmount(item.quantity().multiply(item.unitPrice()))
                .isOffCatalog(true)
                .note(item.note().trim())
                .build();
    }

    private static AppException invalid(String reason) {
        return new AppException(ErrorCode.ERR_PRICE_OFF_CATALOG_INVALID, reason);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
