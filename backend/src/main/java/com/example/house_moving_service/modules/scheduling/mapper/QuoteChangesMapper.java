package com.example.house_moving_service.modules.scheduling.mapper;

import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateRevisionRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateSettlementRequest;

import java.math.BigDecimal;
import java.util.List;

/**
 * Đổi request của Leader (bản phát sinh tại điểm đi, bản quyết toán sau khi giao) sang QuoteChanges của engine.
 * Trường null → danh sách rỗng / không đổi; chuỗi trống → null.
 */
public final class QuoteChangesMapper {

    private QuoteChangesMapper() {
    }

    /** Bản phát sinh: giờ ước lại, số người, dòng đổi số lượng, vật tư, dịch vụ, khoản ngoài bảng giá. */
    public static QuoteChanges fromRevision(CreateRevisionRequest request) {
        return QuoteChanges.builder()
                .hours(request.getEstimatedHours())
                .hoursReason(trimToNull(request.getHoursReason()))
                .workers(request.getWorkers())
                .quantityChanges(toQuantityChanges(request.getQuantityChanges()))
                .materials(toServiceItems(request.getMaterials()))
                .extras(toServiceItems(request.getExtras()))
                .offCatalog(toOffCatalog(request.getOffCatalog()))
                .build();
    }

    /**
     * Bản quyết toán: giờ làm thực tế (Leader nhập), giờ hệ thống ghi (recordedHours, từ actual_start_at), vật tư thực
     * dùng qua materialUsage (theo dịch vụ) hoặc quantityChanges (theo dòng). Không đổi số người.
     */
    public static QuoteChanges fromSettlement(CreateSettlementRequest request, BigDecimal recordedHours) {
        return QuoteChanges.builder()
                .hours(request.getHours())
                .recordedHours(recordedHours)
                .hoursReason(trimToNull(request.getHoursReason()))
                .quantityChanges(toQuantityChanges(request.getQuantityChanges()))
                .materialUsage(toServiceItems(request.getMaterialUsage()))
                .materials(toServiceItems(request.getMaterials()))
                .extras(toServiceItems(request.getExtras()))
                .offCatalog(toOffCatalog(request.getOffCatalog()))
                .build();
    }

    private static List<QuoteChanges.QuantityChange> toQuantityChanges(
            List<CreateRevisionRequest.QuantityChangeLine> lines) {
        return lines == null ? List.of() : lines.stream()
                .map(c -> new QuoteChanges.QuantityChange(c.getLineIndex(), c.getQuantity()))
                .toList();
    }

    private static List<PricingInput.ServiceItem> toServiceItems(List<CreateRevisionRequest.ServiceLine> lines) {
        return lines == null ? List.of() : lines.stream()
                .map(s -> new PricingInput.ServiceItem(s.getServiceId(), s.getQuantity(), trimToNull(s.getNote())))
                .toList();
    }

    private static List<PricingInput.OffCatalogItem> toOffCatalog(List<CreateRevisionRequest.OffCatalogLine> lines) {
        return lines == null ? List.of() : lines.stream()
                .map(o -> PricingInput.OffCatalogItem.builder()
                        .name(o.getName())
                        .category(o.getCategory())
                        .unit(o.getUnit())
                        .quantity(o.getQuantity())
                        .unitPrice(o.getUnitPrice())
                        .note(o.getNote())
                        .build())
                .toList();
    }

    public static String trimToNull(String value) {
        return value != null && !value.isBlank() ? value.trim() : null;
    }
}
