package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.VehiclePrice;

/** Tra bảng giá dùng chung cho các phần tính của engine; không có thì báo lỗi. */
final class PriceBookLookup {

    private PriceBookLookup() {
    }

    static VehiclePrice vehicleType(PriceBook book, Integer vehicleTypeId) {
        return book.vehicleType(vehicleTypeId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PRICE_INVALID_INPUT,
                        "không có loại xe id " + vehicleTypeId + " trong bảng giá"));
    }
}
