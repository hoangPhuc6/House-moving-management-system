package com.example.house_moving_service.modules.pricing.helper;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.config.PricingProperties;
import com.example.house_moving_service.modules.pricing.dto.GeoPoint;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.request.LocationDto;
import com.example.house_moving_service.modules.pricing.dto.request.RouteDto;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Nghiệp vụ khoảng cách: giả lập Goong bằng ma trận km (không dựng JSON), Haversine tính thật (× 1,3).
 * Bãi xe 120 Cộng Hòa, bán kính phục vụ 20 km (đúng dữ liệu mẫu).
 */
class RouteDistanceHelperTest {

    private static final GeoPoint DEPOT = new GeoPoint(new BigDecimal("10.8016000"), new BigDecimal("106.6527000"));
    // Chợ Bến Thành → Sân bay Tân Sơn Nhất: Haversine × 1,3 = 8,67 km
    private static final GeoPoint PICKUP = new GeoPoint(new BigDecimal("10.7725"), new BigDecimal("106.6980"));
    private static final GeoPoint DROPOFF = new GeoPoint(new BigDecimal("10.8185"), new BigDecimal("106.6588"));
    // Thủ Dầu Một (Bình Dương), cách bãi khoảng 22 km đường chim bay
    private static final GeoPoint THU_DAU_MOT = new GeoPoint(new BigDecimal("10.9804"), new BigDecimal("106.6519"));

    private GoongDistanceMatrixClient goong;
    private RouteDistanceHelper helper;

    @BeforeEach
    void setUp() {
        PricingProperties properties = new PricingProperties();
        properties.setHaversineWindingFactor(1.3);
        PricingSettingsProvider settingsProvider = mock(PricingSettingsProvider.class);
        when(settingsProvider.get()).thenReturn(PricingSettingsSnapshot.builder()
                .depotLat(DEPOT.lat()).depotLng(DEPOT.lng()).serviceRadiusKm(new BigDecimal("20")).build());
        goong = mock(GoongDistanceMatrixClient.class);
        helper = new RouteDistanceHelper(goong, new HaversineDistance(properties), settingsProvider);
    }

    /** Goong trả ma trận 2 × 2: hàng = [bãi, điểm đi], cột = [điểm đi, điểm đến]; null = không tìm được đường. */
    private void goongReturns(String depotToPickup, String depotToDropoff, String pickupToDropoff) {
        when(goong.distances(anyList(), anyList())).thenReturn(new BigDecimal[][] {
                {km(depotToPickup), km(depotToDropoff)},
                {BigDecimal.ZERO, km(pickupToDropoff)}
        });
    }

    private static BigDecimal km(String value) {
        return value == null ? null : new BigDecimal(value);
    }

    // ---------- 3 khoảng cách của đơn ----------

    @Test
    @DisplayName("Đơn mẫu qua Goong: 14 / 6 / 24 km, vượt bán kính → ngoài vùng; gọi Goong đúng 1 lần với bãi, điểm đi → điểm đi, điểm đến")
    void sampleOrder() {
        goongReturns("6", "24", "14");

        RouteDistances d = helper.resolveRouteDistances(PICKUP, DROPOFF);

        assertThat(d.distanceKm()).isEqualByComparingTo("14");
        assertThat(d.depotToPickupKm()).isEqualByComparingTo("6");
        assertThat(d.depotToDropoffKm()).isEqualByComparingTo("24");
        assertThat(d.serviceRadiusKm()).isEqualByComparingTo("20");
        assertThat(d.outOfServiceArea()).isTrue();
        verify(goong, times(1)).distances(List.of(DEPOT, PICKUP), List.of(PICKUP, DROPOFF));
    }

    @Test
    @DisplayName("Cả hai đầu trong bán kính → không ngoài vùng")
    void insideServiceArea() {
        goongReturns("6", "15", "14");
        assertThat(helper.resolveRouteDistances(PICKUP, DROPOFF).outOfServiceArea()).isFalse();
    }

    @Test
    @DisplayName("Ngoài vùng tính như engine (làm tròn theo toán học): 20,4 km → 20 → trong vùng; 20,5 km → 21 → ngoài vùng")
    void radiusBoundary() {
        goongReturns("6", "20.4", "14");
        assertThat(helper.resolveRouteDistances(PICKUP, DROPOFF).outOfServiceArea()).isFalse();

        goongReturns("20.5", "6", "14");
        RouteDistances d = helper.resolveRouteDistances(PICKUP, DROPOFF);
        assertThat(d.depotToPickupKm()).isEqualByComparingTo("20.5");
        assertThat(d.outOfServiceArea()).isTrue();
    }

    @Test
    @DisplayName("Goong không tìm được đường cho 1 khoảng cách → riêng khoảng cách đó tính Haversine")
    void partialFallback() {
        goongReturns("6", "24", null);

        RouteDistances d = helper.resolveRouteDistances(PICKUP, DROPOFF);

        assertThat(d.depotToPickupKm()).isEqualByComparingTo("6");
        assertThat(d.depotToDropoffKm()).isEqualByComparingTo("24");
        assertThat(d.distanceKm()).isEqualByComparingTo("8.67");
    }

    @Test
    @DisplayName("Goong không dùng được (tắt, lỗi mạng...) → cả 3 tính Haversine; điểm ở Bình Dương vượt 20 km → ngoài vùng")
    void allHaversine() {
        when(goong.distances(anyList(), anyList())).thenReturn(null);

        RouteDistances inCity = helper.resolveRouteDistances(PICKUP, DROPOFF);
        assertThat(inCity.distanceKm()).isEqualByComparingTo("8.67");
        assertThat(inCity.depotToPickupKm()).isLessThan(new BigDecimal("20"));
        assertThat(inCity.outOfServiceArea()).isFalse();

        RouteDistances toBinhDuong = helper.resolveRouteDistances(PICKUP, THU_DAU_MOT);
        assertThat(toBinhDuong.depotToDropoffKm()).isGreaterThan(new BigDecimal("20"));
        assertThat(toBinhDuong.outOfServiceArea()).isTrue();
    }

    @Test
    @DisplayName("Thiếu tọa độ điểm đi / điểm đến → ERR_PRICE_INVALID_INPUT, không gọi Goong")
    void missingCoordinates() {
        assertThatThrownBy(() -> helper.resolveRouteDistances(new GeoPoint(null, new BigDecimal("106.7")), DROPOFF))
                .isInstanceOf(AppException.class)
                .satisfies(e -> assertThat(((AppException) e).getErrorCode()).isEqualTo(ErrorCode.ERR_PRICE_INVALID_INPUT))
                .hasMessageContaining("thiếu tọa độ điểm đi");
        assertThatThrownBy(() -> helper.resolveRouteDistances(PICKUP, null)).hasMessageContaining("thiếu tọa độ điểm đến");
        verify(goong, never()).distances(any(), any());
    }

    // ---------- Km từ bãi tới 1 điểm ----------

    @Test
    @DisplayName("Km từ bãi tới 1 điểm (kiểm bán kính khảo sát): lấy từ Goong, Goong không dùng được thì Haversine")
    void distanceFromDepot() {
        when(goong.distances(List.of(DEPOT), List.of(PICKUP))).thenReturn(new BigDecimal[][] {{new BigDecimal("6")}});
        assertThat(helper.distanceFromDepot(PICKUP)).isEqualByComparingTo("6");

        when(goong.distances(List.of(DEPOT), List.of(THU_DAU_MOT))).thenReturn(null);
        assertThat(helper.distanceFromDepot(THU_DAU_MOT)).isGreaterThan(new BigDecimal("20"));
    }

    // ---------- Hàm cũ cho API tính giá hiện tại ----------

    private static RouteDto route(BigDecimal manualKm) {
        return RouteDto.builder()
                .pickup(LocationDto.builder().address("Chợ Bến Thành").lat(PICKUP.lat()).lng(PICKUP.lng()).build())
                .dropoff(LocationDto.builder().address("Sân bay Tân Sơn Nhất").lat(DROPOFF.lat()).lng(DROPOFF.lng()).build())
                .manualDistanceKm(manualKm)
                .build();
    }

    @Test
    @DisplayName("Cũ - tầng 1: có km nhập tay thì dùng luôn, không gọi Goong")
    @SuppressWarnings("deprecation")
    void legacy_manualDistance() {
        assertThat(helper.resolveDistance(route(new BigDecimal("15.50")))).isEqualByComparingTo("15.50");
        verify(goong, never()).distances(any(), any());
    }

    @Test
    @DisplayName("Cũ - tầng 2: lấy km từ Goong")
    @SuppressWarnings("deprecation")
    void legacy_goong() {
        when(goong.distances(anyList(), anyList())).thenReturn(new BigDecimal[][] {{new BigDecimal("7.32")}});
        assertThat(helper.resolveDistance(route(null))).isEqualByComparingTo("7.32");
    }

    @Test
    @DisplayName("Cũ - tầng 3: Goong không dùng được thì Haversine × 1,3 = 8,67 km")
    @SuppressWarnings("deprecation")
    void legacy_haversine() {
        when(goong.distances(anyList(), anyList())).thenReturn(null);
        assertThat(helper.resolveDistance(route(null))).isEqualByComparingTo("8.67");
    }

    @Test
    @DisplayName("Cũ: không có tuyến hoặc thiếu tọa độ → 0")
    @SuppressWarnings("deprecation")
    void legacy_missing() {
        assertThat(helper.resolveDistance(null)).isEqualByComparingTo("0");
        RouteDto noCoords = RouteDto.builder().pickup(LocationDto.builder().address("A").build())
                .dropoff(LocationDto.builder().address("B").build()).build();
        assertThat(helper.resolveDistance(noCoords)).isEqualByComparingTo("0");
    }
}
