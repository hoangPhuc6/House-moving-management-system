package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.modules.scheduling.dto.response.VehicleTypeCatalogResponse;
import com.example.house_moving_service.modules.scheduling.entity.VehiclePriceTier;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.scheduling.mapper.VehiclePriceTierMapperImpl;
import com.example.house_moving_service.modules.scheduling.mapper.VehicleTypeCatalogMapperImpl;
import com.example.house_moving_service.modules.scheduling.repository.VehiclePriceTierRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VehicleTypeCatalogServiceImplTest {

    @Mock
    private VehicleTypeRepository vehicleTypeRepository;
    @Mock
    private VehiclePriceTierRepository vehiclePriceTierRepository;

    private VehicleTypeCatalogServiceImpl service;

    private final VehicleType small = VehicleType.builder().id(1).name("Xe tải 1.25 tấn")
            .capacityTons(new BigDecimal("1.25")).minFare(new BigDecimal("100000.00"))
            .outOfAreaPricePerKm(new BigDecimal("5000.00")).maxWorkers(2).isActive(true).build();
    private final VehicleType medium = VehicleType.builder().id(2).name("Xe tải 2 tấn")
            .capacityTons(new BigDecimal("2.00")).minFare(new BigDecimal("150000.00"))
            .outOfAreaPricePerKm(new BigDecimal("7000.00")).maxWorkers(4).isActive(true).build();

    @BeforeEach
    void setUp() {
        service = new VehicleTypeCatalogServiceImpl(vehicleTypeRepository, vehiclePriceTierRepository,
                new VehicleTypeCatalogMapperImpl(new VehiclePriceTierMapperImpl()));
    }

    private static VehiclePriceTier tier(VehicleType type, String from, String to, String price) {
        return VehiclePriceTier.builder().vehicleType(type)
                .fromKm(new BigDecimal(from)).toKm(to == null ? null : new BigDecimal(to))
                .pricePerKm(new BigDecimal(price)).build();
    }

    @Test
    @DisplayName("getActiveCatalog: chỉ lấy loại đang hoạt động, sắp theo tải trọng, mỗi loại đúng bậc của mình")
    void groupsTiersPerType() {
        when(vehicleTypeRepository.findAllByIsActive(eq(true), any(Sort.class))).thenReturn(List.of(small, medium));
        when(vehiclePriceTierRepository.findAllByVehicleTypeIdInOrderByFromKmAsc(List.of(1, 2))).thenReturn(List.of(
                tier(small, "0", "10", "22000"), tier(medium, "0", "10", "30000"),
                tier(small, "10", null, "15000"), tier(medium, "10", null, "20000")));

        List<VehicleTypeCatalogResponse> res = service.getActiveCatalog();

        verify(vehicleTypeRepository).findAllByIsActive(true, Sort.by(Sort.Direction.ASC, "capacityTons"));
        assertEquals(List.of(1, 2), res.stream().map(VehicleTypeCatalogResponse::id).toList());

        VehicleTypeCatalogResponse first = res.get(0);
        assertEquals("Xe tải 1.25 tấn", first.name());
        assertEquals(new BigDecimal("1.25"), first.capacityTons());
        assertEquals(new BigDecimal("100000.00"), first.minFare());
        assertEquals(new BigDecimal("5000.00"), first.outOfAreaPricePerKm());
        assertEquals(2, first.maxWorkers());
        assertEquals(List.of("22000", "15000"),
                first.priceTiers().stream().map(t -> t.pricePerKm().toPlainString()).toList());
        assertNull(first.priceTiers().get(1).toKm());

        assertEquals(List.of("30000", "20000"),
                res.get(1).priceTiers().stream().map(t -> t.pricePerKm().toPlainString()).toList());
    }

    @Test
    @DisplayName("getActiveCatalog: loại xe chưa có bậc giá bị bỏ qua (chưa tính được tiền)")
    void skipsTypeWithoutTiers() {
        when(vehicleTypeRepository.findAllByIsActive(eq(true), any(Sort.class))).thenReturn(List.of(small, medium));
        when(vehiclePriceTierRepository.findAllByVehicleTypeIdInOrderByFromKmAsc(List.of(1, 2)))
                .thenReturn(List.of(tier(medium, "0", null, "30000")));

        List<VehicleTypeCatalogResponse> res = service.getActiveCatalog();

        assertEquals(List.of(2), res.stream().map(VehicleTypeCatalogResponse::id).toList());
    }

    @Test
    @DisplayName("getActiveCatalog: không có loại xe nào đang hoạt động → danh sách rỗng, không truy vấn bậc giá")
    void noActiveTypes() {
        when(vehicleTypeRepository.findAllByIsActive(eq(true), any(Sort.class))).thenReturn(List.of());

        assertTrue(service.getActiveCatalog().isEmpty());
        verify(vehiclePriceTierRepository, never()).findAllByVehicleTypeIdInOrderByFromKmAsc(anyCollection());
    }
}
