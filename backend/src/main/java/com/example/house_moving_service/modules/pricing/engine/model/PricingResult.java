package com.example.house_moving_service.modules.pricing.engine.model;

import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

/**
 * Kết quả engine tính: các dòng báo giá, tổng tiền, cọc và căn cứ báo giá.
 * Các trường khớp cột của quotations và quotation_items để bên lưu báo giá chép thẳng.
 *
 * @param lines           các dòng báo giá, theo thứ tự hiển thị
 * @param amount          tổng trước giảm = tổng lineAmount
 * @param discountAmount  số tiền giảm
 * @param finalAmount     tổng sau giảm
 * @param depositRequired tiền cọc: số cọc giữ nguyên nếu có, ngược lại finalAmount × % cọc
 * @param basis           căn cứ báo giá (số đã làm tròn), lưu vào quotations
 */
@Builder
public record PricingResult(
        List<Line> lines,
        BigDecimal amount,
        BigDecimal discountAmount,
        BigDecimal finalAmount,
        BigDecimal depositRequired,
        Basis basis
) {

    public PricingResult {
        lines = List.copyOf(lines);
    }

    /**
     * Một dòng báo giá, khớp quotation_items.
     *
     * @param vehicleTypeId bắt buộc với dòng VEHICLE và OUT_OF_AREA, null với dòng khác
     * @param serviceId     dịch vụ trong bảng giá; null với dòng xe và khoản ngoài bảng giá
     * @param quantity      thập phân được (người·giờ, ví dụ 4.5)
     * @param lineAmount    = quantity × unitPrice
     * @param isOffCatalog  khoản nhập tay ngoài bảng giá (luôn có note)
     * @param note          diễn giải cách tính, ví dụ "14 km: 10 × 30.000 + 4 × 20.000"
     */
    @Builder
    public record Line(
            QuoteItemCategory category,
            Integer vehicleTypeId,
            Integer serviceId,
            String itemName,
            String unit,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal lineAmount,
            boolean isOffCatalog,
            String note
    ) {
    }

    /**
     * Căn cứ báo giá: số liệu dùng để tính, lưu vào nhóm cột tương ứng của quotations để đối chiếu
     * khi có phát sinh. Các số km là số đã làm tròn (xem {@code KmRounding}).
     *
     * @param serviceRadiusKm bán kính phục vụ lúc tính (chụp lại, bảng giá đổi sau không ảnh hưởng)
     */
    @Builder
    public record Basis(
            BigDecimal distanceKm,
            BigDecimal depotToPickupKm,
            BigDecimal depotToDropoffKm,
            BigDecimal serviceRadiusKm,
            int workers,
            BigDecimal estimatedHours,
            int floorsFrom,
            int floorsTo,
            int alleyFromM,
            int alleyToM
    ) {
    }
}
