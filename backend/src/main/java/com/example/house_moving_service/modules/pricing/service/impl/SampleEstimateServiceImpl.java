package com.example.house_moving_service.modules.pricing.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.dto.response.SampleEstimatesResponse;
import com.example.house_moving_service.modules.pricing.dto.response.SampleEstimatesResponse.SampleEstimate;
import com.example.house_moving_service.modules.pricing.engine.NoteFormat;
import com.example.house_moving_service.modules.pricing.engine.QuotePricingEngine;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.ServicePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.VehiclePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.service.PriceBookLoader;
import com.example.house_moving_service.modules.pricing.service.SampleEstimatePresets;
import com.example.house_moving_service.modules.pricing.service.SampleEstimatePresets.Preset;
import com.example.house_moving_service.modules.pricing.service.SampleEstimateService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Nạp bảng giá một lần, dựng đầu vào engine cho từng bộ giả định rồi tính. Chỉ đọc DB, không ghi.
 * Giả định trong bán kính phục vụ (km từ bãi = 0), nên chưa có phí ngoài vùng.
 * Bảng giá thiếu xe hoặc dịch vụ của bộ giả định thì bỏ bộ đó và ghi log, để trang chủ vẫn chạy.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SampleEstimateServiceImpl implements SampleEstimateService {

    private final PriceBookLoader priceBookLoader;

    @Override
    public SampleEstimatesResponse estimate(BigDecimal km) {
        if (km == null || km.signum() <= 0 || km.compareTo(SampleEstimatePresets.MAX_KM) > 0) {
            throw new AppException(ErrorCode.ERR_PRICE_INVALID_INPUT,
                    "quãng đường phải lớn hơn 0 và không quá " + NoteFormat.number(SampleEstimatePresets.MAX_KM) + " km");
        }
        PriceBook book = priceBookLoader.load();

        List<SampleEstimate> packages = new ArrayList<>();
        for (Preset preset : SampleEstimatePresets.PACKAGES) {
            estimate(preset, SampleEstimatePresets.PACKAGE_KM, book).ifPresent(packages::add);
        }
        return SampleEstimatesResponse.builder()
                .km(km)
                .byDistance(estimate(SampleEstimatePresets.BY_DISTANCE, km, book).orElse(null))
                .packageKm(SampleEstimatePresets.PACKAGE_KM)
                .packages(packages)
                .build();
    }

    private Optional<SampleEstimate> estimate(Preset preset, BigDecimal km, PriceBook book) {
        Optional<VehiclePrice> vehicle = book.vehicleTypesById().values().stream()
                .filter(v -> v.active() && v.name().equals(preset.vehicleName())).findFirst();
        Optional<ServicePrice> carton = preset.cartons() == 0 ? Optional.empty() : activeService(book, SampleEstimatePresets.CARTON_MEDIUM);
        Optional<ServicePrice> assembly = preset.assemblies() == 0 ? Optional.empty() : activeService(book, SampleEstimatePresets.ASSEMBLY);
        if (vehicle.isEmpty() || (preset.cartons() > 0 && carton.isEmpty()) || (preset.assemblies() > 0 && assembly.isEmpty())) {
            log.warn("Bỏ giá ước lượng \"{}\": bảng giá thiếu xe hoặc dịch vụ của bộ giả định", preset.name());
            return Optional.empty();
        }

        List<String> assumptions = new ArrayList<>();
        assumptions.add(NoteFormat.number(km) + " km, trong bán kính phục vụ (chưa tính phí ngoài vùng)");
        assumptions.add("1 " + vehicle.get().name());
        assumptions.add(preset.workers() + " người bốc xếp, chưa tính tài xế");
        assumptions.add(NoteFormat.number(preset.hours()) + " giờ làm");
        PricingInput.PricingInputBuilder input = PricingInput.builder()
                .distanceKm(km)
                .depotToPickupKm(BigDecimal.ZERO)
                .depotToDropoffKm(BigDecimal.ZERO)
                .vehicles(List.of(new VehicleItem(vehicle.get().id(), 1)))
                .workers(preset.workers())
                .estimatedHours(preset.hours());
        if (carton.isPresent()) {
            input.materials(List.of(new ServiceItem(carton.get().id(), BigDecimal.valueOf(preset.cartons()))));
            assumptions.add(preset.cartons() + " " + carton.get().name());
        }
        if (assembly.isPresent()) {
            input.extras(List.of(new ServiceItem(assembly.get().id(), BigDecimal.valueOf(preset.assemblies()))));
            assumptions.add(preset.assemblies() + " món " + assembly.get().name().toLowerCase());
        }

        PricingResult result = QuotePricingEngine.price(input.build(), book);
        return Optional.of(SampleEstimate.builder()
                .code(preset.code())
                .name(preset.name())
                .description(preset.description())
                .assumptions(assumptions)
                .finalAmount(result.finalAmount())
                .lines(result.lines())
                .build());
    }

    private static Optional<ServicePrice> activeService(PriceBook book, String name) {
        return book.servicesById().values().stream().filter(s -> s.active() && s.name().equals(name)).findFirst();
    }
}
