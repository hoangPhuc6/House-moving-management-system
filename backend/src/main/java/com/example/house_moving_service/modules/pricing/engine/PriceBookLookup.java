package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.ServicePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.VehiclePrice;
import com.example.house_moving_service.modules.pricing.engine.model.SystemServiceCode;

/** Tra bảng giá dùng chung cho các phần tính của engine; không có thì báo lỗi. */
final class PriceBookLookup {

    private PriceBookLookup() {
    }

    static VehiclePrice vehicleType(PriceBook book, Integer vehicleTypeId) {
        return book.vehicleType(vehicleTypeId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PRICE_VEHICLE_TYPE_UNKNOWN, vehicleTypeId));
    }

    static ServicePrice service(PriceBook book, Integer serviceId) {
        return book.service(serviceId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PRICE_SERVICE_UNKNOWN, serviceId));
    }

    /** Dịch vụ hệ thống engine tự cộng; thiếu là lỗi dữ liệu bảng giá (engine cũ chỉ ghi log rồi bỏ qua). */
    static ServicePrice systemService(PriceBook book, SystemServiceCode code) {
        return book.service(code)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PRICE_SYSTEM_SERVICE_MISSING, code.name()));
    }
}
