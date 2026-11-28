package com.example.house_moving_service.modules.scheduling.repository;

import com.example.house_moving_service.modules.scheduling.dto.request.ReplaceVehiclePriceTiersRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.VehiclePriceTierItemRequest;
import com.example.house_moving_service.modules.scheduling.entity.VehiclePriceTier;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.scheduling.service.VehiclePriceTierService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Chạy trên DB thật: kiểm tra dữ liệu mẫu và việc ghi đè cả bộ không vướng unique index (vehicle_type_id, from_km). */
@SpringBootTest
@Transactional
class VehiclePriceTierRepositoryTest {

    @Autowired
    private VehiclePriceTierRepository vehiclePriceTierRepository;

    @Autowired
    private VehicleTypeRepository vehicleTypeRepository;

    @Autowired
    private VehiclePriceTierService vehiclePriceTierService;

    private VehicleType seededTwoTonTruck() {
        return vehicleTypeRepository.findAll().stream()
                .filter(t -> t.getCapacityTons().compareTo(new BigDecimal("2.00")) == 0)
                .findFirst().orElseThrow();
    }

    private static VehiclePriceTierItemRequest tier(String fromKm, String toKm, String price) {
        return VehiclePriceTierItemRequest.builder()
                .fromKm(new BigDecimal(fromKm))
                .toKm(toKm == null ? null : new BigDecimal(toKm))
                .pricePerKm(new BigDecimal(price))
                .build();
    }

    @Test
    @DisplayName("Dữ liệu mẫu: xe 2 tấn có 3 bậc 0–10, 10–30, từ 30 km, đúng đặc tả")
    void seededTiers() {
        List<VehiclePriceTier> tiers = vehiclePriceTierRepository
                .findAllByVehicleTypeIdOrderByFromKmAsc(seededTwoTonTruck().getId());

        assertEquals(3, tiers.size());
        assertEquals(0, new BigDecimal("30000").compareTo(tiers.get(0).getPricePerKm()));
        assertEquals(0, new BigDecimal("10").compareTo(tiers.get(1).getFromKm()));
        assertNull(tiers.get(2).getToKm());
    }

    @Test
    @DisplayName("replaceAll trên DB: bộ mới có fromKm trùng bộ cũ (0, 10) vẫn lưu được, bộ cũ bị thay hẳn")
    void replaceAll_reusesSameFromKm() {
        Integer typeId = seededTwoTonTruck().getId();

        vehiclePriceTierService.replaceAll(typeId, ReplaceVehiclePriceTiersRequest.builder()
                .tiers(List.of(tier("0", "10", "32000"), tier("10", null, "18000"))).build());

        List<VehiclePriceTier> tiers = vehiclePriceTierRepository.findAllByVehicleTypeIdOrderByFromKmAsc(typeId);
        assertEquals(2, tiers.size());
        assertEquals(0, new BigDecimal("32000").compareTo(tiers.get(0).getPricePerKm()));
        assertEquals(0, new BigDecimal("18000").compareTo(tiers.get(1).getPricePerKm()));
        assertNull(tiers.get(1).getToKm());
    }
}
