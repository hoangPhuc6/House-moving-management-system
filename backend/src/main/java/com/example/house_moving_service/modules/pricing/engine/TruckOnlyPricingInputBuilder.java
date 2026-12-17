package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.TruckOnlyOrder;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;

import java.math.BigDecimal;

/**
 * Dựng đầu vào engine cho đơn chỉ thuê xe (TRUCK_ONLY). Hàm thuần: không đọc DB, không gọi bản đồ.
 *
 * <p>Khách thuê theo giờ: giờ dự kiến = số giờ khách chọn lúc đặt, nên báo giá có đủ tiền nhân công
 * và giờ thêm ngay khi đặt. Giờ làm tính từ lúc bắt đầu bốc ở điểm đi tới lúc dỡ xong ở điểm đến,
 * gồm cả thời gian xe chạy giữa 2 điểm. Đơn thuê xe không có vật tư, dịch vụ thêm; số lầu chỉ ghi căn cứ.
 *
 * <p>Mỗi xe bắt buộc có 1 tài xế, tiền lái đã nằm trong tiền xe. Số người bốc vác khách chọn gồm cả tài xế
 * (chọn 1 người thì tài xế làm luôn, chọn nhiều hơn số tài xế thì gọi thêm người) và là số người tính tiền
 * nhân công; không chọn (0) thì không có dòng nhân công.
 *
 * <p>Đặt đơn (booking) và API tính giá dùng chung {@link #validateRentalHours} để cùng một quy tắc.
 */
public final class TruckOnlyPricingInputBuilder {

    /** Số giờ thuê tăng theo bước 0,5 giờ. */
    static final BigDecimal RENTAL_HOURS_STEP = new BigDecimal("0.5");
    /** Thuê tối đa 24 giờ cho một đơn. */
    static final BigDecimal MAX_RENTAL_HOURS = new BigDecimal("24");

    private TruckOnlyPricingInputBuilder() {
    }

    /**
     * Số giờ thuê hợp lệ: bắt buộc có, không ít hơn số giờ đã gồm trong giá nhân công (giờ tối thiểu),
     * bước 0,5 giờ, tối đa 24 giờ. Sai thì báo {@link ErrorCode#ERR_PRICE_RENTAL_HOURS_INVALID}.
     */
    public static void validateRentalHours(BigDecimal rentalHours, PricingSettingsSnapshot settings) {
        if (rentalHours == null) {
            throw invalidHours("đơn thuê xe phải chọn số giờ thuê");
        }
        BigDecimal minimum = settings.laborIncludedHours();
        if (rentalHours.compareTo(minimum) < 0) {
            throw invalidHours("thuê tối thiểu " + NoteFormat.number(minimum) + " giờ, đang chọn "
                    + NoteFormat.number(rentalHours) + " giờ");
        }
        if (rentalHours.compareTo(MAX_RENTAL_HOURS) > 0) {
            throw invalidHours("thuê tối đa " + NoteFormat.number(MAX_RENTAL_HOURS) + " giờ, đang chọn "
                    + NoteFormat.number(rentalHours) + " giờ");
        }
        if (rentalHours.remainder(RENTAL_HOURS_STEP).signum() != 0) {
            throw invalidHours("số giờ thuê theo bước 0,5 giờ, đang chọn " + NoteFormat.number(rentalHours) + " giờ");
        }
    }

    /**
     * Dựng {@link PricingInput} từ đơn thuê xe và km của chuyến. Kiểm số giờ thuê, có ít nhất 1 xe, số người bốc vác
     * không âm (0 = không thuê bốc vác); các kiểm tra còn lại (loại xe, sức chở, km...) do engine làm khi tính.
     */
    public static PricingInput build(TruckOnlyOrder order, RouteDistances route, PricingSettingsSnapshot settings) {
        validateRentalHours(order.rentalHours(), settings);
        if (order.vehicles() == null || order.vehicles().isEmpty()) {
            throw new AppException(ErrorCode.ERR_PRICE_INVALID_INPUT, "đơn thuê xe phải có ít nhất 1 xe");
        }
        if (order.workers() != null && order.workers() < 0) {
            throw new AppException(ErrorCode.ERR_PRICE_INVALID_INPUT, "số người bốc vác không được âm");
        }
        return PricingInput.builder()
                .distanceKm(route.distanceKm())
                .depotToPickupKm(route.depotToPickupKm())
                .depotToDropoffKm(route.depotToDropoffKm())
                .vehicles(order.vehicles())
                .workers(order.workers())
                .estimatedHours(order.rentalHours())
                .floorsFrom(order.floorsFrom())
                .floorsTo(order.floorsTo())
                // Vật tư mua kèm: engine kiểm phải là vật tư đóng gói (PACKING)
                .materials(order.materials())
                .build();
    }

    private static AppException invalidHours(String reason) {
        return new AppException(ErrorCode.ERR_PRICE_RENTAL_HOURS_INVALID, reason);
    }
}
