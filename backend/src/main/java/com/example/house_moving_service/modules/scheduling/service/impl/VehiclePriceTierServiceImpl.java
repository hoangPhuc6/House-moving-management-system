package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.scheduling.dto.request.ReplaceVehiclePriceTiersRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.VehiclePriceTierItemRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.VehiclePriceTierResponse;
import com.example.house_moving_service.modules.scheduling.entity.VehiclePriceTier;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.scheduling.mapper.VehiclePriceTierMapper;
import com.example.house_moving_service.modules.scheduling.repository.VehiclePriceTierRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleTypeRepository;
import com.example.house_moving_service.modules.scheduling.service.VehiclePriceTierService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class VehiclePriceTierServiceImpl implements VehiclePriceTierService {

    private final VehiclePriceTierRepository vehiclePriceTierRepository;
    private final VehicleTypeRepository vehicleTypeRepository;
    private final VehiclePriceTierMapper vehiclePriceTierMapper;

    @Override
    @Transactional(readOnly = true)
    public List<VehiclePriceTierResponse> getAll(Integer vehicleTypeId) {
        findTypeOrThrow(vehicleTypeId);
        return vehiclePriceTierMapper.toResponses(
                vehiclePriceTierRepository.findAllByVehicleTypeIdOrderByFromKmAsc(vehicleTypeId));
    }

    @Override
    @Transactional
    public List<VehiclePriceTierResponse> replaceAll(Integer vehicleTypeId, ReplaceVehiclePriceTiersRequest request) {
        VehicleType type = findTypeOrThrow(vehicleTypeId);

        // Admin gửi lộn thứ tự vẫn được, sắp theo fromKm rồi mới kiểm tra nối liền
        List<VehiclePriceTierItemRequest> items = request.getTiers().stream()
                .sorted(Comparator.comparing(VehiclePriceTierItemRequest::getFromKm))
                .toList();
        validate(items);

        int removed = vehiclePriceTierRepository.deleteAllByVehicleTypeId(vehicleTypeId);
        List<VehiclePriceTier> saved = vehiclePriceTierRepository.saveAll(items.stream()
                .map(item -> VehiclePriceTier.builder()
                        .vehicleType(type)
                        .fromKm(item.getFromKm())
                        .toKm(item.getToKm())
                        .pricePerKm(item.getPricePerKm())
                        .build())
                .toList());

        log.info("Vehicle type id={} price tiers replaced: {} removed, {} saved", vehicleTypeId, removed, saved.size());
        return vehiclePriceTierMapper.toResponses(saved);
    }

    /**
     * Kiểm tra bộ bậc đã sắp theo fromKm:
     * không trùng fromKm; bậc đầu fromKm = 0; bậc sau fromKm = toKm bậc trước;
     * chỉ bậc cuối có toKm = null; toKm phải lớn hơn fromKm.
     * Đơn giá > 0 đã kiểm tra ở request.
     */
    private static void validate(List<VehiclePriceTierItemRequest> items) {
        for (int i = 1; i < items.size(); i++) {
            if (items.get(i).getFromKm().compareTo(items.get(i - 1).getFromKm()) == 0) {
                throw invalid("có hai bậc cùng bắt đầu từ " + km(items.get(i).getFromKm()) + " km");
            }
        }

        if (items.get(0).getFromKm().signum() != 0) {
            throw invalid("bậc đầu tiên phải bắt đầu từ 0 km");
        }

        int last = items.size() - 1;
        for (int i = 0; i < last; i++) {
            VehiclePriceTierItemRequest current = items.get(i);
            VehiclePriceTierItemRequest next = items.get(i + 1);
            if (current.getToKm() == null) {
                throw invalid("chỉ bậc cuối được để trống km kết thúc (bậc từ "
                        + km(current.getFromKm()) + " km đang để trống)");
            }
            checkRange(current);
            if (next.getFromKm().compareTo(current.getToKm()) != 0) {
                throw invalid("bậc sau phải bắt đầu đúng ở km kết thúc của bậc trước (bậc trước kết thúc ở "
                        + km(current.getToKm()) + " km, bậc sau bắt đầu từ " + km(next.getFromKm()) + " km)");
            }
        }

        if (items.get(last).getToKm() != null) {
            throw invalid("bậc cuối phải để trống km kết thúc (nghĩa là từ "
                    + km(items.get(last).getFromKm()) + " km trở lên)");
        }
    }

    private static void checkRange(VehiclePriceTierItemRequest tier) {
        if (tier.getToKm().compareTo(tier.getFromKm()) <= 0) {
            throw invalid("km kết thúc phải lớn hơn km bắt đầu (bậc từ " + km(tier.getFromKm())
                    + " đến " + km(tier.getToKm()) + " km)");
        }
    }

    private static AppException invalid(String reason) {
        return new AppException(ErrorCode.ERR_VEHICLE_PRICE_TIER_INVALID, reason);
    }

    // 10.00 -> "10" cho câu báo lỗi dễ đọc
    private static String km(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private VehicleType findTypeOrThrow(Integer id) {
        return vehicleTypeRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_VEHICLE_TYPE_NOT_FOUND, id));
    }
}
