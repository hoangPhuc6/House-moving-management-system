package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.modules.catalog.entity.Service;
import com.example.house_moving_service.modules.catalog.entity.ServiceType;
import com.example.house_moving_service.modules.catalog.enums.ServiceTypeCode;
import com.example.house_moving_service.modules.catalog.repository.ServiceRepository;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.SystemServiceCode;
import com.example.house_moving_service.modules.pricing.service.impl.PriceBookLoaderImpl;
import com.example.house_moving_service.modules.scheduling.entity.VehiclePriceTier;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** Chép đúng từng trường từ entity sang PriceBook; không cần DB. */
@ExtendWith(MockitoExtension.class)
class PriceBookLoaderImplTest {

    @Mock
    private PricingSettingsProvider pricingSettingsProvider;
    @Mock
    private ServiceRepository serviceRepository;
    @Mock
    private VehicleTypeRepository vehicleTypeRepository;
    @Mock
    private VehiclePriceTierRepository vehiclePriceTierRepository;

    private PriceBookLoaderImpl loader;

    private final PricingSettingsSnapshot settings = PricingSettingsSnapshot.builder()
            .serviceRadiusKm(new BigDecimal("20")).depositPercent(new BigDecimal("20")).build();
    private final ServiceType labor = ServiceType.builder().id(1).code(ServiceTypeCode.LABOR).name("Nhân công").isActive(true).build();
    private final ServiceType packing = ServiceType.builder().id(2).code(ServiceTypeCode.PACKING).name("Đóng gói").isActive(true).build();
    private final ServiceType packingOff = ServiceType.builder().id(3).code(ServiceTypeCode.PACKING).name("Đóng gói cũ").isActive(false).build();
    private final VehicleType twoTon = VehicleType.builder().id(2).name("Xe tải 2 tấn").minFare(new BigDecimal("150000"))
            .outOfAreaPricePerKm(new BigDecimal("7000")).maxWorkers(4).isActive(true).build();
    private final VehicleType fiveTon = VehicleType.builder().id(3).name("Xe tải 5 tấn").minFare(new BigDecimal("250000"))
            .outOfAreaPricePerKm(new BigDecimal("12000")).maxWorkers(6).isActive(false).build();

    @BeforeEach
    void setUp() {
        loader = new PriceBookLoaderImpl(pricingSettingsProvider, serviceRepository, vehicleTypeRepository,
                vehiclePriceTierRepository);
        when(pricingSettingsProvider.get()).thenReturn(settings);
        when(serviceRepository.findAll()).thenReturn(List.of(
                Service.builder().id(1).serviceType(labor).code("LABOR").name("Nhân viên bốc xếp").unit("người")
                        .basePrice(new BigDecimal("350000")).isActive(true).build(),
                Service.builder().id(7).serviceType(packing).name("Thùng carton vừa").unit("thùng")
                        .basePrice(new BigDecimal("25000")).isActive(true).build(),
                Service.builder().id(8).serviceType(packing).name("Thùng cũ").unit("thùng")
                        .basePrice(new BigDecimal("1000")).isActive(false).build(),
                Service.builder().id(9).serviceType(packingOff).name("Thùng thuộc loại đã tắt").unit("thùng")
                        .basePrice(new BigDecimal("1000")).isActive(true).build()));
        when(vehicleTypeRepository.findAll()).thenReturn(List.of(twoTon, fiveTon));
        when(vehiclePriceTierRepository.findAll(any(Sort.class))).thenReturn(List.of(
                tier(twoTon, "0", "10", "30000"), tier(twoTon, "10", null, "20000")));
    }

    private static VehiclePriceTier tier(VehicleType type, String from, String to, String price) {
        return VehiclePriceTier.builder().vehicleType(type).fromKm(new BigDecimal(from))
                .toKm(to == null ? null : new BigDecimal(to)).pricePerKm(new BigDecimal(price)).build();
    }

    @Test
    @DisplayName("Dịch vụ: chép đủ mã, tên, đơn vị, giá, loại dịch vụ; tra được theo mã hệ thống")
    void services() {
        PriceBook book = loader.load();

        assertSame(settings, book.settings());
        PriceBook.ServicePrice laborPrice = book.service(SystemServiceCode.LABOR).orElseThrow();
        assertEquals(1, laborPrice.id());
        assertEquals("Nhân viên bốc xếp", laborPrice.name());
        assertEquals("người", laborPrice.unit());
        assertEquals(new BigDecimal("350000"), laborPrice.price());
        assertEquals(ServiceTypeCode.LABOR, laborPrice.typeCode());
        assertNull(book.service(7).orElseThrow().code());
        assertEquals(ServiceTypeCode.PACKING, book.service(7).orElseThrow().typeCode());
    }

    @Test
    @DisplayName("Dịch vụ chỉ dùng được khi cả dịch vụ và loại dịch vụ đang hoạt động; mục đã tắt vẫn có trong bảng giá")
    void serviceActive() {
        PriceBook book = loader.load();

        assertTrue(book.service(7).orElseThrow().active());
        assertFalse(book.service(8).orElseThrow().active(), "dịch vụ đã tắt");
        assertFalse(book.service(9).orElseThrow().active(), "loại dịch vụ đã tắt");
        assertEquals(4, book.servicesById().size());
    }

    @Test
    @DisplayName("Loại xe: chép đủ giá tối thiểu, giá ngoài vùng, số người, trạng thái; bậc giá gắn đúng loại, đúng thứ tự")
    void vehicleTypes() {
        PriceBook book = loader.load();

        PriceBook.VehiclePrice two = book.vehicleType(2).orElseThrow();
        assertEquals("Xe tải 2 tấn", two.name());
        assertEquals(new BigDecimal("150000"), two.minFare());
        assertEquals(new BigDecimal("7000"), two.outOfAreaPricePerKm());
        assertEquals(4, two.maxWorkers());
        assertTrue(two.active());
        assertEquals(List.of("30000", "20000"), two.tiers().stream().map(t -> t.pricePerKm().toPlainString()).toList());
        assertNull(two.tiers().get(1).toKm());

        PriceBook.VehiclePrice five = book.vehicleType(3).orElseThrow();
        assertFalse(five.active());
        assertTrue(five.tiers().isEmpty(), "loại xe chưa có bậc giá thì danh sách bậc rỗng");
    }
}
