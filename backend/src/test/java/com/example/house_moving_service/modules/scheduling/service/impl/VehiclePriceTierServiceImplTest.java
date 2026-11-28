package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.scheduling.dto.request.ReplaceVehiclePriceTiersRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.VehiclePriceTierItemRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.VehiclePriceTierResponse;
import com.example.house_moving_service.modules.scheduling.entity.VehiclePriceTier;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.scheduling.mapper.VehiclePriceTierMapperImpl;
import com.example.house_moving_service.modules.scheduling.repository.VehiclePriceTierRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VehiclePriceTierServiceImplTest {

    @Mock
    private VehiclePriceTierRepository vehiclePriceTierRepository;
    @Mock
    private VehicleTypeRepository vehicleTypeRepository;

    private VehiclePriceTierServiceImpl service;

    private final VehicleType truck = VehicleType.builder().id(2).name("Xe tải 2 tấn").isActive(true).build();

    @BeforeEach
    void setUp() {
        service = new VehiclePriceTierServiceImpl(vehiclePriceTierRepository, vehicleTypeRepository,
                new VehiclePriceTierMapperImpl());
    }

    private static VehiclePriceTierItemRequest tier(String fromKm, String toKm, String price) {
        return VehiclePriceTierItemRequest.builder()
                .fromKm(new BigDecimal(fromKm))
                .toKm(toKm == null ? null : new BigDecimal(toKm))
                .pricePerKm(new BigDecimal(price))
                .build();
    }

    private static ReplaceVehiclePriceTiersRequest request(VehiclePriceTierItemRequest... tiers) {
        return ReplaceVehiclePriceTiersRequest.builder().tiers(Arrays.asList(tiers)).build();
    }

    /** Gọi replaceAll với bộ bậc sai, kiểm tra báo đúng lỗi và không xóa hay lưu gì. */
    private void assertRejected(ReplaceVehiclePriceTiersRequest request, String expectedReason) {
        when(vehicleTypeRepository.findById(2)).thenReturn(Optional.of(truck));

        AppException ex = assertThrows(AppException.class, () -> service.replaceAll(2, request));

        assertEquals(ErrorCode.ERR_VEHICLE_PRICE_TIER_INVALID, ex.getErrorCode());
        assertTrue(ex.getMessage().contains(expectedReason),
                () -> "Câu báo lỗi \"" + ex.getMessage() + "\" không chứa \"" + expectedReason + "\"");
        verify(vehiclePriceTierRepository, never()).deleteAllByVehicleTypeId(anyInt());
        verify(vehiclePriceTierRepository, never()).saveAll(anyList());
    }

    @Test
    @DisplayName("replaceAll: bộ bậc hợp lệ → xóa bậc cũ rồi mới lưu bậc mới, trả về đúng thứ tự")
    void replaceAll_validSet() {
        when(vehicleTypeRepository.findById(2)).thenReturn(Optional.of(truck));
        when(vehiclePriceTierRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        List<VehiclePriceTierResponse> res = service.replaceAll(2, request(
                tier("0", "10", "30000"),
                tier("10", "30", "20000"),
                tier("30", null, "15000")));

        InOrder order = inOrder(vehiclePriceTierRepository);
        order.verify(vehiclePriceTierRepository).deleteAllByVehicleTypeId(2);
        order.verify(vehiclePriceTierRepository).saveAll(anyList());

        assertEquals(3, res.size());
        assertEquals(new BigDecimal("0"), res.get(0).fromKm());
        assertEquals(new BigDecimal("10"), res.get(0).toKm());
        assertEquals(new BigDecimal("30000"), res.get(0).pricePerKm());
        assertEquals(new BigDecimal("30"), res.get(2).fromKm());
        assertNull(res.get(2).toKm());
    }

    @Test
    @DisplayName("replaceAll: gửi lộn thứ tự vẫn hợp lệ, lưu theo fromKm tăng dần và gắn đúng loại xe")
    @SuppressWarnings("unchecked")
    void replaceAll_unsortedInput() {
        when(vehicleTypeRepository.findById(2)).thenReturn(Optional.of(truck));
        when(vehiclePriceTierRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        service.replaceAll(2, request(
                tier("30", null, "15000"),
                tier("0", "10", "30000"),
                tier("10", "30", "20000")));

        org.mockito.ArgumentCaptor<List<VehiclePriceTier>> captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(vehiclePriceTierRepository).saveAll(captor.capture());
        List<VehiclePriceTier> saved = captor.getValue();
        assertEquals(List.of("0", "10", "30"), saved.stream().map(t -> t.getFromKm().toPlainString()).toList());
        saved.forEach(t -> assertSame(truck, t.getVehicleType()));
    }

    @Test
    @DisplayName("replaceAll: chỉ một bậc từ 0 km trở lên → hợp lệ")
    void replaceAll_singleOpenTier() {
        when(vehicleTypeRepository.findById(2)).thenReturn(Optional.of(truck));
        when(vehiclePriceTierRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        assertEquals(1, service.replaceAll(2, request(tier("0", null, "25000"))).size());
    }

    @Test
    @DisplayName("Quy tắc: bậc đầu phải bắt đầu từ 0 km")
    void rule_firstTierStartsAtZero() {
        assertRejected(request(tier("5", "10", "30000"), tier("10", null, "20000")),
                "bậc đầu tiên phải bắt đầu từ 0 km");
    }

    @Test
    @DisplayName("Quy tắc: bậc sau phải bắt đầu đúng ở toKm của bậc trước (bị hở)")
    void rule_tiersMustBeContiguous_gap() {
        assertRejected(request(tier("0", "10", "30000"), tier("12", null, "20000")),
                "bậc trước kết thúc ở 10 km, bậc sau bắt đầu từ 12 km");
    }

    @Test
    @DisplayName("Quy tắc: bậc sau phải bắt đầu đúng ở toKm của bậc trước (bị chồng)")
    void rule_tiersMustBeContiguous_overlap() {
        assertRejected(request(tier("0", "10", "30000"), tier("8", null, "20000")),
                "bậc trước kết thúc ở 10 km, bậc sau bắt đầu từ 8 km");
    }

    @Test
    @DisplayName("Quy tắc: chỉ bậc cuối được để trống toKm")
    void rule_onlyLastTierOpen_middleNull() {
        assertRejected(request(tier("0", null, "30000"), tier("10", null, "20000")),
                "chỉ bậc cuối được để trống km kết thúc");
    }

    @Test
    @DisplayName("Quy tắc: bậc cuối phải để trống toKm")
    void rule_lastTierMustBeOpen() {
        assertRejected(request(tier("0", "10", "30000"), tier("10", "30", "20000")),
                "bậc cuối phải để trống km kết thúc");
    }

    @Test
    @DisplayName("Quy tắc: không trùng fromKm")
    void rule_noDuplicateFromKm() {
        assertRejected(request(tier("0", "10", "30000"), tier("0", null, "20000")),
                "có hai bậc cùng bắt đầu từ 0 km");
    }

    @Test
    @DisplayName("Quy tắc: toKm phải lớn hơn fromKm")
    void rule_toKmGreaterThanFromKm() {
        assertRejected(request(tier("0", "0", "30000"), tier("10", null, "20000")),
                "km kết thúc phải lớn hơn km bắt đầu");
    }

    @Test
    @DisplayName("replaceAll: loại xe không tồn tại → ERR_VEHICLE_TYPE_NOT_FOUND, không xóa gì")
    void replaceAll_typeNotFound() {
        when(vehicleTypeRepository.findById(9)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class,
                () -> service.replaceAll(9, request(tier("0", null, "25000"))));

        assertEquals(ErrorCode.ERR_VEHICLE_TYPE_NOT_FOUND, ex.getErrorCode());
        verify(vehiclePriceTierRepository, never()).deleteAllByVehicleTypeId(anyInt());
    }

    @Test
    @DisplayName("getAll: trả bậc theo thứ tự repository đã sắp")
    void getAll_success() {
        when(vehicleTypeRepository.findById(2)).thenReturn(Optional.of(truck));
        when(vehiclePriceTierRepository.findAllByVehicleTypeIdOrderByFromKmAsc(2)).thenReturn(List.of(
                VehiclePriceTier.builder().id(4).vehicleType(truck).fromKm(new BigDecimal("0.00"))
                        .toKm(new BigDecimal("10.00")).pricePerKm(new BigDecimal("30000.00")).build(),
                VehiclePriceTier.builder().id(5).vehicleType(truck).fromKm(new BigDecimal("10.00"))
                        .pricePerKm(new BigDecimal("20000.00")).build()));

        List<VehiclePriceTierResponse> res = service.getAll(2);

        assertEquals(List.of(4, 5), res.stream().map(VehiclePriceTierResponse::id).toList());
        assertNull(res.get(1).toKm());
    }

    @Test
    @DisplayName("getAll: loại xe không tồn tại → ERR_VEHICLE_TYPE_NOT_FOUND")
    void getAll_typeNotFound() {
        when(vehicleTypeRepository.findById(9)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> service.getAll(9));

        assertEquals(ErrorCode.ERR_VEHICLE_TYPE_NOT_FOUND, ex.getErrorCode());
        verify(vehiclePriceTierRepository, never()).findAllByVehicleTypeIdOrderByFromKmAsc(any());
    }
}
