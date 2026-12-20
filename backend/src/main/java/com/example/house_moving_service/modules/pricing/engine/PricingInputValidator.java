package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.catalog.enums.ServiceTypeCode;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.ServicePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.VehiclePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.OffCatalogItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.engine.model.SystemServiceCode;

import java.math.BigDecimal;

/**
 * Kiểm tra đầu vào của engine trước khi tính, sai thì báo lỗi ngay. Kiểm tra những gì chỉ cần đầu vào và bảng giá;
 * hai điều kiện cần tổng tiền (giảm giá ≤ tổng, cọc giữ nguyên ≤ tổng sau giảm) kiểm ở {@link QuotePricingEngine}.
 *
 * <p>Lỗi về số liệu (km âm, số lượng ≤ 0...) dùng ERR_PRICE_INVALID_INPUT kèm lý do; lỗi về bảng giá và các quy tắc
 * nghiệp vụ dùng mã riêng.
 */
final class PricingInputValidator {

    private PricingInputValidator() {
    }

    static void validate(PricingInput input, PriceBook book) {
        validateVehicles(input, book);
        validateDistances(input);
        validateWorkersAndAccess(input, book);
        input.materials().forEach(item -> validateMaterial(item, book));
        input.extras().forEach(item -> validateCatalogService(item, book, "dịch vụ thêm"));
        input.offCatalog().forEach(PricingInputValidator::validateOffCatalog);
        validateMoney(input);
    }

    private static void validateVehicles(PricingInput input, PriceBook book) {
        for (VehicleItem item : input.vehicles()) {
            if (item.quantity() <= 0) {
                throw invalid("số xe của loại xe id " + item.vehicleTypeId() + " phải lớn hơn 0");
            }
            VehiclePrice type = PriceBookLookup.vehicleType(book, item.vehicleTypeId());
            if (!type.active()) {
                throw new AppException(ErrorCode.ERR_PRICE_VEHICLE_TYPE_INACTIVE, type.name());
            }
            if (type.tiers().isEmpty()) {
                throw new AppException(ErrorCode.ERR_PRICE_VEHICLE_TYPE_NO_TIERS, type.name());
            }
        }
    }

    /** Có xe thì bắt buộc đủ 3 số km (thiếu km từ bãi thì sẽ mất phí ngoài vùng); km nào có thì không được âm. */
    private static void validateDistances(PricingInput input) {
        boolean hasVehicles = !input.vehicles().isEmpty();
        checkKm(input.distanceKm(), "km điểm đi → điểm đến", hasVehicles);
        checkKm(input.depotToPickupKm(), "km bãi xe → điểm đi", hasVehicles);
        checkKm(input.depotToDropoffKm(), "km bãi xe → điểm đến", hasVehicles);
    }

    private static void checkKm(BigDecimal km, String what, boolean required) {
        if (km == null) {
            if (required) {
                throw invalid("thiếu " + what);
            }
            return;
        }
        if (km.signum() < 0) {
            throw invalid(what + " không được âm");
        }
    }

    private static void validateWorkersAndAccess(PricingInput input, PriceBook book) {
        if (input.workers() < 0) {
            throw invalid("số người không được âm");
        }
        if (input.estimatedHours() != null && input.estimatedHours().signum() <= 0) {
            throw invalid("giờ dự kiến phải lớn hơn 0");
        }
        if (input.floorsFrom() < 0 || input.floorsTo() < 0) {
            throw invalid("số lầu không được âm");
        }
        if (input.alleyFromM() < 0 || input.alleyToM() < 0) {
            throw invalid("số mét hẻm không được âm");
        }

        validateCapacity(input, book);

        // Dịch vụ hệ thống chỉ cần có khi đơn dùng tới, và phải đang hoạt động
        if (input.workers() > 0) {
            requireActiveSystemService(book, SystemServiceCode.LABOR);
            if (LaborFeeCalculator.overtimeHours(input.estimatedHours(), book.settings()).signum() > 0) {
                requireActiveSystemService(book, SystemServiceCode.LABOR_OVERTIME);
            }
        }
    }

    /**
     * Số người không vượt tổng sức chở của các xe đã chọn (đơn có xe). Loại xe nào không có số người tối đa
     * thì không giới hạn được, bỏ qua kiểm tra này.
     */
    private static void validateCapacity(PricingInput input, PriceBook book) {
        if (input.vehicles().isEmpty()) {
            return;
        }
        int capacity = 0;
        for (VehicleItem item : input.vehicles()) {
            Integer maxWorkers = PriceBookLookup.vehicleType(book, item.vehicleTypeId()).maxWorkers();
            if (maxWorkers == null) {
                return;
            }
            capacity += maxWorkers * item.quantity();
        }
        if (input.workers() > capacity) {
            throw new AppException(ErrorCode.ERR_PRICE_WORKERS_EXCEED_CAPACITY, input.workers(), capacity);
        }
    }

    private static void requireActiveSystemService(PriceBook book, SystemServiceCode code) {
        ServicePrice service = PriceBookLookup.systemService(book, code);
        if (!service.active()) {
            throw new AppException(ErrorCode.ERR_PRICE_SERVICE_INACTIVE, service.name());
        }
    }

    /** Vật tư phải là dịch vụ loại PACKING; loại dòng vẫn lấy theo loại dịch vụ. */
    private static void validateMaterial(ServiceItem item, PriceBook book) {
        ServicePrice service = validateCatalogService(item, book, "vật tư");
        if (service.typeCode() != ServiceTypeCode.PACKING) {
            throw new AppException(ErrorCode.ERR_PRICE_MATERIAL_NOT_PACKING, service.name());
        }
    }

    /**
     * Dịch vụ hệ thống (có code: LABOR, LABOR_OVERTIME, WAIT_FEE...) engine tự tính theo số người, số giờ, đồng hồ chờ.
     * Thêm tay thì khách bị tính hai lần và bỏ qua được lý do đổi giờ.
     */
    private static ServicePrice validateCatalogService(ServiceItem item, PriceBook book, String what) {
        ServicePrice service = PriceBookLookup.service(book, item.serviceId());
        if (service.code() != null) {
            throw new AppException(ErrorCode.ERR_PRICE_SYSTEM_SERVICE_NOT_ALLOWED, service.name());
        }
        if (!service.active()) {
            throw new AppException(ErrorCode.ERR_PRICE_SERVICE_INACTIVE, service.name());
        }
        if (item.quantity() == null || item.quantity().signum() <= 0) {
            throw invalid("số lượng " + what + " \"" + service.name() + "\" phải lớn hơn 0");
        }
        return service;
    }

    /** Tên, ghi chú, loại dòng do ServiceItemCalculator kiểm; ở đây kiểm số lượng và đơn giá. */
    private static void validateOffCatalog(OffCatalogItem item) {
        String name = item.name() == null ? "" : item.name().trim();
        if (item.quantity() == null || item.quantity().signum() <= 0) {
            throw new AppException(ErrorCode.ERR_PRICE_OFF_CATALOG_INVALID, "số lượng \"" + name + "\" phải lớn hơn 0");
        }
        if (item.unitPrice() == null || item.unitPrice().signum() <= 0) {
            throw new AppException(ErrorCode.ERR_PRICE_OFF_CATALOG_INVALID, "đơn giá \"" + name + "\" phải lớn hơn 0");
        }
    }

    private static void validateMoney(PricingInput input) {
        if (input.discountAmount().signum() < 0) {
            throw new AppException(ErrorCode.ERR_PRICE_DISCOUNT_INVALID, "số tiền giảm không được âm");
        }
        if (input.lockedDeposit() != null && input.lockedDeposit().signum() < 0) {
            throw new AppException(ErrorCode.ERR_PRICE_DEPOSIT_INVALID, "số cọc không được âm");
        }
    }

    private static AppException invalid(String reason) {
        return new AppException(ErrorCode.ERR_PRICE_INVALID_INPUT, reason);
    }
}
