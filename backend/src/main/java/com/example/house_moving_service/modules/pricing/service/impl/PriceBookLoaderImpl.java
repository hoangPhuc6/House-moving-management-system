package com.example.house_moving_service.modules.pricing.service.impl;

import com.example.house_moving_service.modules.catalog.entity.Service;
import com.example.house_moving_service.modules.catalog.repository.ServiceRepository;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.ServicePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.Tier;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.VehiclePrice;
import com.example.house_moving_service.modules.pricing.service.PriceBookLoader;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import com.example.house_moving_service.modules.scheduling.entity.VehiclePriceTier;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.scheduling.repository.VehiclePriceTierRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Nạp bảng giá bằng 4 câu truy vấn, không phụ thuộc số dịch vụ hay số loại xe:
 * cấu hình giá; dịch vụ kèm loại dịch vụ; loại xe; toàn bộ bậc giá (đã sắp theo loại xe, fromKm).
 */
@org.springframework.stereotype.Service
@RequiredArgsConstructor
public class PriceBookLoaderImpl implements PriceBookLoader {

    private static final Sort TIER_ORDER = Sort.by("vehicleType.id", "fromKm");

    private final PricingSettingsProvider pricingSettingsProvider;
    private final ServiceRepository serviceRepository;
    private final VehicleTypeRepository vehicleTypeRepository;
    private final VehiclePriceTierRepository vehiclePriceTierRepository;

    @Override
    @Transactional(readOnly = true)
    public PriceBook load() {
        List<ServicePrice> services = serviceRepository.findAll().stream()
                .map(PriceBookLoaderImpl::toServicePrice)
                .toList();

        // Nhóm bậc theo loại xe; danh sách đã sắp theo fromKm nên trong mỗi nhóm vẫn đúng thứ tự
        Map<Integer, List<Tier>> tiersByType = vehiclePriceTierRepository.findAll(TIER_ORDER).stream()
                .collect(Collectors.groupingBy(t -> t.getVehicleType().getId(),
                        Collectors.mapping(PriceBookLoaderImpl::toTier, Collectors.toList())));
        List<VehiclePrice> vehicleTypes = vehicleTypeRepository.findAll().stream()
                .map(type -> toVehiclePrice(type, tiersByType.getOrDefault(type.getId(), List.of())))
                .toList();

        return PriceBook.of(pricingSettingsProvider.get(), services, vehicleTypes);
    }

    /** Dịch vụ dùng được khi chính nó và loại dịch vụ của nó cùng đang hoạt động. */
    static ServicePrice toServicePrice(Service service) {
        boolean active = Boolean.TRUE.equals(service.getIsActive())
                && Boolean.TRUE.equals(service.getServiceType().getIsActive());
        return ServicePrice.builder()
                .id(service.getId())
                .code(service.getCode())
                .name(service.getName())
                .unit(service.getUnit())
                .price(service.getBasePrice())
                .typeCode(service.getServiceType().getCode())
                .active(active)
                .build();
    }

    static VehiclePrice toVehiclePrice(VehicleType type, List<Tier> tiers) {
        return VehiclePrice.builder()
                .id(type.getId())
                .name(type.getName())
                .minFare(type.getMinFare())
                .outOfAreaPricePerKm(type.getOutOfAreaPricePerKm())
                .maxWorkers(type.getMaxWorkers())
                .active(Boolean.TRUE.equals(type.getIsActive()))
                .tiers(tiers)
                .build();
    }

    private static Tier toTier(VehiclePriceTier tier) {
        return Tier.builder().fromKm(tier.getFromKm()).toKm(tier.getToKm()).pricePerKm(tier.getPricePerKm()).build();
    }
}
