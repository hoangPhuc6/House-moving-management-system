package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.modules.scheduling.dto.response.VehicleTypeCatalogResponse;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.scheduling.repository.VehicleTypeRepository;
import com.example.house_moving_service.modules.scheduling.service.VehicleTypeCatalogService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Chạy trên DB thật với dữ liệu mẫu: 3 loại xe, mỗi loại 3 bậc. */
@SpringBootTest
@Transactional
class VehicleTypeCatalogIntegrationTest {

    @Autowired
    private VehicleTypeCatalogService vehicleTypeCatalogService;

    @Autowired
    private VehicleTypeRepository vehicleTypeRepository;

    private static List<String> names(List<VehicleTypeCatalogResponse> res) {
        return res.stream().map(VehicleTypeCatalogResponse::name).toList();
    }

    @Test
    @DisplayName("Dữ liệu mẫu: 3 loại xe theo tải trọng tăng dần, mỗi loại 3 bậc; xe 2 tấn đúng đặc tả")
    void seededCatalog() {
        List<VehicleTypeCatalogResponse> res = vehicleTypeCatalogService.getActiveCatalog();

        assertEquals(List.of("Xe tải 1.25 tấn", "Xe tải 2 tấn", "Xe tải 5 tấn"), names(res));
        res.forEach(t -> assertEquals(3, t.priceTiers().size(), t.name()));

        VehicleTypeCatalogResponse twoTon = res.get(1);
        assertEquals(0, new BigDecimal("150000").compareTo(twoTon.minFare()));
        assertEquals(4, twoTon.maxWorkers());
        assertEquals(List.of("30000", "20000", "15000"), twoTon.priceTiers().stream()
                .map(t -> t.pricePerKm().stripTrailingZeros().toPlainString()).toList());
        assertNull(twoTon.priceTiers().get(2).toKm());
    }

    @Test
    @DisplayName("Loại xe ngừng hoạt động không hiện trong bảng giá cho khách")
    void inactiveTypeHidden() {
        VehicleType fiveTon = vehicleTypeRepository.findAll().stream()
                .filter(t -> t.getCapacityTons().compareTo(new BigDecimal("5.00")) == 0)
                .findFirst().orElseThrow();
        fiveTon.setIsActive(false);
        vehicleTypeRepository.saveAndFlush(fiveTon);

        assertEquals(List.of("Xe tải 1.25 tấn", "Xe tải 2 tấn"), names(vehicleTypeCatalogService.getActiveCatalog()));
    }
}
