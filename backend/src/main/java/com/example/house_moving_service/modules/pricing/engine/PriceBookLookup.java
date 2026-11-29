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
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PRICE_INVALID_INPUT,
                        "không có loại xe id " + vehicleTypeId + " trong bảng giá"));
    }

    static ServicePrice service(PriceBook book, Integer serviceId) {
        return book.service(serviceId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PRICE_INVALID_INPUT,
                        "không có dịch vụ id " + serviceId + " trong bảng giá"));
    }

    /** Dịch vụ hệ thống engine tự cộng; thiếu là lỗi dữ liệu bảng giá (engine cũ chỉ ghi log rồi bỏ qua). */
    static ServicePrice systemService(PriceBook book, SystemServiceCode code) {
        return book.service(code)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PRICE_INVALID_INPUT,
                        "bảng giá thiếu dịch vụ hệ thống " + code.name()));
    }
}
