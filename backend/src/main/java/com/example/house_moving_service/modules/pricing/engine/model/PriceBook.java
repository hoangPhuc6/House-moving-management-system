package com.example.house_moving_service.modules.pricing.engine.model;

import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.catalog.enums.ServiceTypeCode;

import lombok.Builder;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Bảng giá engine dùng để tính: cấu hình giá, dịch vụ, loại xe kèm bậc giá.
 * Bên gọi đọc từ DB rồi dựng (bằng {@link #of}); engine chỉ tra cứu, không đọc DB.
 *
 * <p>Gồm cả dịch vụ và loại xe đã tắt, để engine báo lỗi rõ "đã ngừng hoạt động"
 * thay vì "không tìm thấy".
 */
public record PriceBook(
        PricingSettingsSnapshot settings,
        Map<Integer, ServicePrice> servicesById,
        Map<String, ServicePrice> servicesByCode,
        Map<Integer, VehiclePrice> vehicleTypesById
) {

    public PriceBook {
        servicesById = Map.copyOf(servicesById);
        servicesByCode = Map.copyOf(servicesByCode);
        vehicleTypesById = Map.copyOf(vehicleTypesById);
    }

    /** Dựng bảng giá từ danh sách; dịch vụ có code thì tra được thêm theo code. */
    public static PriceBook of(PricingSettingsSnapshot settings,
                               Collection<ServicePrice> services,
                               Collection<VehiclePrice> vehicleTypes) {
        return new PriceBook(
                settings,
                services.stream().collect(Collectors.toMap(ServicePrice::id, Function.identity())),
                services.stream().filter(s -> s.code() != null)
                        .collect(Collectors.toMap(ServicePrice::code, Function.identity())),
                vehicleTypes.stream().collect(Collectors.toMap(VehiclePrice::id, Function.identity())));
    }

    public Optional<ServicePrice> service(Integer id) {
        return id == null ? Optional.empty() : Optional.ofNullable(servicesById.get(id));
    }

    public Optional<ServicePrice> service(SystemServiceCode code) {
        return Optional.ofNullable(servicesByCode.get(code.name()));
    }

    public Optional<VehiclePrice> vehicleType(Integer id) {
        return id == null ? Optional.empty() : Optional.ofNullable(vehicleTypesById.get(id));
    }

    /**
     * Giá một dịch vụ.
     *
     * @param typeCode loại dịch vụ; engine dùng để chọn loại dòng báo giá (PACKING → MATERIAL...)
     * @param code     mã dịch vụ hệ thống; null với dịch vụ thường
     */
    @Builder
    public record ServicePrice(
            Integer id,
            String code,
            String name,
            String unit,
            BigDecimal price,
            ServiceTypeCode typeCode,
            boolean active
    ) {
    }

    /** Giá một loại xe, kèm bậc giá đã sắp theo fromKm. */
    @Builder
    public record VehiclePrice(
            Integer id,
            String name,
            BigDecimal minFare,
            BigDecimal outOfAreaPricePerKm,
            Integer maxWorkers,
            boolean active,
            List<Tier> tiers
    ) {

        public VehiclePrice {
            tiers = tiers == null ? List.of() : List.copyOf(tiers);
        }
    }

    /** Một bậc giá; toKm = null là bậc cuối (từ fromKm trở lên). */
    @Builder
    public record Tier(BigDecimal fromKm, BigDecimal toKm, BigDecimal pricePerKm) {
    }
}
