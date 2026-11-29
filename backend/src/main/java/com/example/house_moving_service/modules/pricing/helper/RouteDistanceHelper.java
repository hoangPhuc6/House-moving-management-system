package com.example.house_moving_service.modules.pricing.helper;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.dto.GeoPoint;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.request.LocationDto;
import com.example.house_moving_service.modules.pricing.dto.request.RouteDto;
import com.example.house_moving_service.modules.pricing.engine.KmRounding;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Khoảng cách của đơn từ tọa độ. Lấy km đường bộ từ Goong ({@link GoongDistanceMatrixClient});
 * khoảng cách nào Goong không trả được thì ước lượng bằng {@link HaversineDistance}.
 */
@Component
@RequiredArgsConstructor
public class RouteDistanceHelper {

    private final GoongDistanceMatrixClient goongClient;
    private final HaversineDistance haversine;
    private final PricingSettingsProvider pricingSettingsProvider;

    /**
     * Ba khoảng cách của một đơn: điểm đi → điểm đến, bãi xe → điểm đi, bãi xe → điểm đến, kèm cờ ngoài vùng.
     * Tọa độ bãi xe và bán kính lấy từ cấu hình giá. Gọi Goong 1 lần cho cả 3 khoảng cách
     * (origins = bãi, điểm đi; destinations = điểm đi, điểm đến).
     *
     * <p>Ngoài vùng khi km từ bãi tới một đầu, làm tròn như engine tính giá, lớn hơn bán kính phục vụ;
     * nhờ vậy cờ này khớp với việc báo giá có dòng phí ngoài vùng hay không.
     */
    public RouteDistances resolveRouteDistances(GeoPoint pickup, GeoPoint dropoff) {
        requireCoordinates(pickup, "điểm đi");
        requireCoordinates(dropoff, "điểm đến");
        PricingSettingsSnapshot settings = pricingSettingsProvider.get();
        GeoPoint depot = depot(settings);

        BigDecimal[][] goong = goongClient.distances(List.of(depot, pickup), List.of(pickup, dropoff));
        BigDecimal depotToPickup = goongOrHaversine(goong, 0, 0, depot, pickup);
        BigDecimal depotToDropoff = goongOrHaversine(goong, 0, 1, depot, dropoff);
        BigDecimal distance = goongOrHaversine(goong, 1, 1, pickup, dropoff);

        BigDecimal radius = settings.serviceRadiusKm();
        return RouteDistances.builder()
                .distanceKm(distance)
                .depotToPickupKm(depotToPickup)
                .depotToDropoffKm(depotToDropoff)
                .serviceRadiusKm(radius)
                .outOfServiceArea(isOver(depotToPickup, radius) || isOver(depotToDropoff, radius))
                .build();
    }

    /** Km từ bãi xe tới một điểm, ví dụ để kiểm điểm đi có trong bán kính khảo sát tận nơi không. */
    public BigDecimal distanceFromDepot(GeoPoint point) {
        requireCoordinates(point, "điểm cần tính");
        GeoPoint depot = depot(pricingSettingsProvider.get());
        return goongOrHaversine(goongClient.distances(List.of(depot), List.of(point)), 0, 0, depot, point);
    }

    /**
     * Km điểm đi → điểm đến cho API tính giá cũ: ưu tiên số nhập tay, rồi Goong, cuối cùng Haversine.
     *
     * @deprecated chỉ engine tính giá cũ dùng; xóa cùng lúc bỏ engine cũ. Code mới dùng {@link #resolveRouteDistances}.
     */
    @Deprecated
    public BigDecimal resolveDistance(RouteDto route) {
        if (route == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (route.getManualDistanceKm() != null && route.getManualDistanceKm().signum() > 0) {
            return route.getManualDistanceKm().setScale(2, RoundingMode.HALF_UP);
        }
        GeoPoint pickup = toPoint(route.getPickup());
        GeoPoint dropoff = toPoint(route.getDropoff());
        if (pickup == null || dropoff == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return goongOrHaversine(goongClient.distances(List.of(pickup), List.of(dropoff)), 0, 0, pickup, dropoff);
    }

    private BigDecimal goongOrHaversine(BigDecimal[][] goong, int row, int col, GeoPoint from, GeoPoint to) {
        if (goong != null && goong[row][col] != null && goong[row][col].signum() > 0) {
            return goong[row][col].setScale(2, RoundingMode.HALF_UP);
        }
        return haversine.km(from, to);
    }

    private static boolean isOver(BigDecimal km, BigDecimal radius) {
        return KmRounding.round(km).compareTo(radius) > 0;
    }

    private static GeoPoint depot(PricingSettingsSnapshot settings) {
        return new GeoPoint(settings.depotLat(), settings.depotLng());
    }

    private static GeoPoint toPoint(LocationDto location) {
        return location == null || location.getLat() == null || location.getLng() == null
                ? null : new GeoPoint(location.getLat(), location.getLng());
    }

    private static void requireCoordinates(GeoPoint point, String what) {
        if (point == null || point.lat() == null || point.lng() == null) {
            throw new AppException(ErrorCode.ERR_PRICE_INVALID_INPUT, "thiếu tọa độ " + what);
        }
    }
}
