package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.modules.scheduling.dto.response.VehicleTypeCatalogResponse;
import com.example.house_moving_service.modules.scheduling.entity.VehiclePriceTier;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.scheduling.mapper.VehicleTypeCatalogMapper;
import com.example.house_moving_service.modules.scheduling.repository.VehiclePriceTierRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleTypeRepository;
import com.example.house_moving_service.modules.scheduling.service.VehicleTypeCatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class VehicleTypeCatalogServiceImpl implements VehicleTypeCatalogService {

    // Xe nhỏ trước, khách chọn từ nhỏ đến lớn
    private static final Sort BY_CAPACITY = Sort.by(Sort.Direction.ASC, "capacityTons");

    private final VehicleTypeRepository vehicleTypeRepository;
    private final VehiclePriceTierRepository vehiclePriceTierRepository;
    private final VehicleTypeCatalogMapper vehicleTypeCatalogMapper;

    @Override
    @Transactional(readOnly = true)
    public List<VehicleTypeCatalogResponse> getActiveCatalog() {
        List<VehicleType> types = vehicleTypeRepository.findAllByIsActive(true, BY_CAPACITY);
        if (types.isEmpty()) {
            return List.of();
        }

        // Lấy bậc của tất cả loại xe trong 1 câu, đã sắp theo fromKm nên nhóm lại vẫn giữ thứ tự
        Map<Integer, List<VehiclePriceTier>> tiersByType = vehiclePriceTierRepository
                .findAllByVehicleTypeIdInOrderByFromKmAsc(types.stream().map(VehicleType::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(t -> t.getVehicleType().getId()));

        return types.stream()
                .filter(type -> tiersByType.containsKey(type.getId()))
                .map(type -> vehicleTypeCatalogMapper.toResponse(type, tiersByType.get(type.getId())))
                .toList();
    }
}
