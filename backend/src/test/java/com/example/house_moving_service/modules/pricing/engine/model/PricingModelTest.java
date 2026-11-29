package com.example.house_moving_service.modules.pricing.engine.model;

import com.example.house_moving_service.modules.catalog.enums.ServiceTypeCode;
import com.example.house_moving_service.modules.pricing.engine.SampleOrder;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.ServicePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PricingModelTest {

    @Test
    @DisplayName("PricingInput: danh sách để trống thành rỗng, giảm giá để trống thành 0, cọc giữ nguyên để trống")
    void input_defaults() {
        PricingInput input = PricingInput.builder().distanceKm(BigDecimal.TEN).workers(2).build();

        assertTrue(input.vehicles().isEmpty());
        assertTrue(input.materials().isEmpty());
        assertTrue(input.extras().isEmpty());
        assertTrue(input.offCatalog().isEmpty());
        assertEquals(BigDecimal.ZERO, input.discountAmount());
        assertNull(input.lockedDeposit());
        assertEquals(0, input.floorsFrom());
    }

    @Test
    @DisplayName("PricingInput: không sửa được danh sách sau khi tạo, kể cả sửa danh sách gốc")
    void input_immutable() {
        List<VehicleItem> vehicles = new ArrayList<>(List.of(new VehicleItem(2, 1)));
        PricingInput input = PricingInput.builder().vehicles(vehicles).build();

        vehicles.add(new VehicleItem(3, 1));
        assertEquals(1, input.vehicles().size());
        assertThrows(UnsupportedOperationException.class, () -> input.vehicles().add(new VehicleItem(3, 1)));
    }

    @Test
    @DisplayName("PriceBook: tra dịch vụ theo id và theo mã hệ thống; dịch vụ thường không có mã")
    void priceBook_lookup() {
        PriceBook book = SampleOrder.priceBook();

        assertEquals("Nhân viên bốc xếp", book.service(SystemServiceCode.LABOR).orElseThrow().name());
        assertEquals(new BigDecimal("100000"), book.service(SystemServiceCode.SURCHARGE_STAIRS).orElseThrow().price());
        assertEquals(ServiceTypeCode.PACKING, book.service(SampleOrder.CARTON_MEDIUM_ID).orElseThrow().typeCode());
        assertNull(book.service(SampleOrder.CARTON_MEDIUM_ID).orElseThrow().code());
        assertEquals(5, book.servicesByCode().size(), "chỉ 5 dịch vụ hệ thống có mã");
        assertTrue(book.service(999).isEmpty());
        assertTrue(book.vehicleType(999).isEmpty());
    }

    @Test
    @DisplayName("PriceBook: loại xe kèm bậc giá theo thứ tự; dịch vụ đã tắt vẫn có trong bảng để báo lỗi rõ")
    void priceBook_vehicleAndInactive() {
        PriceBook.VehiclePrice twoTon = SampleOrder.priceBook().vehicleType(SampleOrder.TWO_TON_ID).orElseThrow();
        assertEquals(3, twoTon.tiers().size());
        assertNull(twoTon.tiers().get(2).toKm());

        PriceBook book = PriceBook.of(SampleOrder.priceBook().settings(),
                List.of(ServicePrice.builder()
                        .id(50)
                        .name("Dịch vụ đã tắt")
                        .unit("lần")
                        .price(BigDecimal.ONE)
                        .typeCode(ServiceTypeCode.ASSEMBLY)
                        .active(false)
                        .build()),
                List.of());
        assertTrue(book.service(50).isPresent());
        assertTrue(!book.service(50).orElseThrow().active());
    }

    @Test
    @DisplayName("Đơn mẫu dựng được bằng các kiểu mới: v1 có đủ đầu vào, v2 thêm khoản ngoài bảng giá và giữ cọc")
    void sampleOrderFits() {
        PricingInput v1 = SampleOrder.v1Input();
        assertEquals(new BigDecimal("14"), v1.distanceKm());
        assertEquals(List.of(new VehicleItem(SampleOrder.TWO_TON_ID, 1)), v1.vehicles());
        assertEquals(3, v1.workers());
        assertEquals(2, v1.floorsFrom());
        assertEquals(2, v1.materials().size());
        assertEquals("Tủ 3 cánh + giường 1m8", v1.extras().get(0).note());
        assertTrue(v1.offCatalog().isEmpty());
        assertNull(v1.lockedDeposit());

        PricingInput v2 = SampleOrder.v2Input();
        assertEquals(1, v2.offCatalog().size());
        assertEquals(QuoteItemCategory.SURCHARGE, v2.offCatalog().get(0).category());
        assertEquals(new BigDecimal("495600"), v2.lockedDeposit());
        assertEquals(v1.materials(), v2.materials());

        // Mọi dịch vụ và loại xe đầu vào trỏ tới đều có trong bảng giá
        PriceBook book = SampleOrder.priceBook();
        v1.materials().stream().map(ServiceItem::serviceId).forEach(id -> assertTrue(book.service(id).isPresent(), "dịch vụ " + id));
        v1.extras().stream().map(ServiceItem::serviceId).forEach(id -> assertTrue(book.service(id).isPresent(), "dịch vụ " + id));
        v1.vehicles().forEach(v -> assertTrue(book.vehicleType(v.vehicleTypeId()).isPresent()));
    }

    @Test
    @DisplayName("PricingResult: có đủ cột của quotation_items; danh sách dòng không sửa được")
    void result_shape() {
        PricingResult.Line line = PricingResult.Line.builder()
                .category(QuoteItemCategory.VEHICLE).vehicleTypeId(2).itemName("Xe tải 2 tấn").unit("xe")
                .quantity(BigDecimal.ONE).unitPrice(new BigDecimal("380000")).lineAmount(new BigDecimal("380000"))
                .note("14 km: 10 × 30.000 + 4 × 20.000").build();
        PricingResult.Basis basis = PricingResult.Basis.builder()
                .distanceKm(new BigDecimal("14")).depotToPickupKm(new BigDecimal("6")).depotToDropoffKm(new BigDecimal("24"))
                .serviceRadiusKm(new BigDecimal("20")).workers(3).estimatedHours(new BigDecimal("5"))
                .floorsFrom(2).floorsTo(0).alleyFromM(0).alleyToM(0).build();
        List<PricingResult.Line> lines = new ArrayList<>(List.of(line));
        PricingResult result = PricingResult.builder()
                .lines(lines).amount(new BigDecimal("380000")).discountAmount(BigDecimal.ZERO)
                .finalAmount(new BigDecimal("380000")).depositRequired(new BigDecimal("76000")).basis(basis).build();

        lines.clear();
        assertEquals(1, result.lines().size());
        assertThrows(UnsupportedOperationException.class, () -> result.lines().add(line));
        assertEquals(new BigDecimal("20"), result.basis().serviceRadiusKm());
        // Builder không truyền thì boolean mặc định false, Integer mặc định null
        assertFalse(line.isOffCatalog());
        assertNull(line.serviceId());
    }
}
