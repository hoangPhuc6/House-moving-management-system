package com.example.house_moving_service.modules.pricing.engine.model;

import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.OffCatalogItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

/**
 * Thay đổi so với bản báo giá trước, để lập bản sửa tại điểm đi hoặc bản quyết toán.
 * Chỉ dùng khi thay đổi làm đổi số tiền khách phải trả; trường nào để null hoặc rỗng là không đổi.
 *
 * @param hours           giờ mới: giờ làm thực tế lúc quyết toán, hoặc giờ ước lại tại điểm đi (khách khai sai)
 * @param recordedHours   giờ hệ thống ghi từ 2 mốc của chuyến (bắt đầu bốc ở điểm đi, dỡ xong ở điểm đến); null nếu chưa có
 * @param hoursReason     lý do; bắt buộc khi giờ mới không lấy từ hệ thống hoặc khác giờ hệ thống ghi
 * @param workers         số người mới, gồm tài xế (khách khai sai cần thêm người)
 * @param quantityChanges đổi số lượng dòng cũ (vật tư, dịch vụ, khoản ngoài bảng giá); số mới = 0 thì bỏ dòng
 * @param materialUsage   vật tư thực dùng theo dịch vụ: dùng ít hơn báo giá thì giảm dòng vật tư, dùng nhiều hơn thì giữ
 *                        nguyên (phần thêm phải khai ở materials để khách thấy)
 * @param materials       vật tư thêm
 * @param extras          dịch vụ thêm
 * @param offCatalog      khoản ngoài bảng giá thêm (ví dụ thêm chuyến, thêm xe), bắt buộc ghi chú
 */
@Builder
public record QuoteChanges(
        BigDecimal hours,
        BigDecimal recordedHours,
        String hoursReason,
        Integer workers,
        List<QuantityChange> quantityChanges,
        List<ServiceItem> materialUsage,
        List<ServiceItem> materials,
        List<ServiceItem> extras,
        List<OffCatalogItem> offCatalog
) {

    public QuoteChanges {
        quantityChanges = quantityChanges == null ? List.of() : List.copyOf(quantityChanges);
        materialUsage = materialUsage == null ? List.of() : List.copyOf(materialUsage);
        materials = materials == null ? List.of() : List.copyOf(materials);
        extras = extras == null ? List.of() : List.copyOf(extras);
        offCatalog = offCatalog == null ? List.of() : List.copyOf(offCatalog);
    }

    /**
     * Số lượng mới của một dòng trên bản trước.
     *
     * @param lineIndex vị trí dòng trong {@code previous.lines()}, đếm từ 0
     * @param quantity  số lượng mới; 0 = bỏ dòng
     */
    public record QuantityChange(int lineIndex, BigDecimal quantity) {
    }
}
