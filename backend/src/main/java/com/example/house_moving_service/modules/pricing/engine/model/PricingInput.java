package com.example.house_moving_service.modules.pricing.engine.model;

import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

/**
 * Đầu vào của engine tính giá: số liệu đã chốt cho một báo giá, chưa có giá.
 * Giá lấy từ {@link PriceBook} truyền riêng.
 *
 * <p>Engine không gọi bản đồ, không đọc DB: số km do bên gọi đưa vào (người khảo sát chốt, hoặc
 * tính từ bản đồ). Engine làm tròn mọi số km nó nhận về số nguyên theo {@code KmRounding} (từ ,5 trở lên thì lên).
 *
 * <p>Danh sách để null thì coi như rỗng; discountAmount, số người, số lầu, số mét hẻm để null thì coi như 0
 * (để JSON gửi lên không bắt buộc ghi đủ các trường bằng 0).
 * Kiểm tra giá trị (km âm, số lượng ≤ 0...) do engine làm, không làm ở đây.
 *
 * @param distanceKm        km điểm đi → điểm đến, tính tiền xe theo bậc
 * @param depotToPickupKm   km bãi xe → điểm đi, tính phí ngoài vùng
 * @param depotToDropoffKm  km bãi xe → điểm đến, tính phí ngoài vùng
 * @param vehicles          loại xe và số xe mỗi loại
 * @param workers           số người bốc xếp, chưa tính tài xế
 * @param estimatedHours    số giờ dự kiến; vượt giờ đã gồm trong giá nhân công thì tính ngoài giờ
 * @param floorsFrom        số lầu phải khiêng bộ ở điểm đi (có thang máy thì 0); chỉ ghi căn cứ, không tính tiền
 * @param floorsTo          số lầu phải khiêng bộ ở điểm đến
 * @param alleyFromM        số mét hẻm phải khiêng bộ ở điểm đi; chỉ ghi căn cứ, không tính tiền
 * @param alleyToM          số mét hẻm phải khiêng bộ ở điểm đến
 * @param materials         vật tư khách mua (dịch vụ trong bảng giá)
 * @param extras            dịch vụ thêm trong bảng giá (tháo lắp...), có ghi chú
 * @param offCatalog        khoản ngoài bảng giá, người lập tự nhập tên và giá
 * @param discountAmount    số tiền giảm; 0 ≤ giảm ≤ tổng
 * @param lockedDeposit     số cọc giữ nguyên (báo giá gửi sau khi khách đã cọc); null = tính theo % cọc
 */
@Builder(toBuilder = true)
public record PricingInput(
        BigDecimal distanceKm,
        BigDecimal depotToPickupKm,
        BigDecimal depotToDropoffKm,
        List<VehicleItem> vehicles,
        Integer workers,
        BigDecimal estimatedHours,
        Integer floorsFrom,
        Integer floorsTo,
        Integer alleyFromM,
        Integer alleyToM,
        List<ServiceItem> materials,
        List<ServiceItem> extras,
        List<OffCatalogItem> offCatalog,
        BigDecimal discountAmount,
        BigDecimal lockedDeposit
) {

    public PricingInput {
        vehicles = vehicles == null ? List.of() : List.copyOf(vehicles);
        materials = materials == null ? List.of() : List.copyOf(materials);
        extras = extras == null ? List.of() : List.copyOf(extras);
        offCatalog = offCatalog == null ? List.of() : List.copyOf(offCatalog);
        discountAmount = discountAmount == null ? BigDecimal.ZERO : discountAmount;
        workers = workers == null ? 0 : workers;
        floorsFrom = floorsFrom == null ? 0 : floorsFrom;
        floorsTo = floorsTo == null ? 0 : floorsTo;
        alleyFromM = alleyFromM == null ? 0 : alleyFromM;
        alleyToM = alleyToM == null ? 0 : alleyToM;
    }

    /** Một loại xe và số xe của loại đó. */
    public record VehicleItem(Integer vehicleTypeId, int quantity) {
    }

    /** Một dịch vụ trong bảng giá; note để trống được. */
    public record ServiceItem(Integer serviceId, BigDecimal quantity, String note) {

        public ServiceItem(Integer serviceId, BigDecimal quantity) {
            this(serviceId, quantity, null);
        }
    }

    /** Khoản ngoài bảng giá. Bắt buộc có note để giải thích (engine kiểm tra). */
    @Builder
    public record OffCatalogItem(
            String name,
            QuoteItemCategory category,
            String unit,
            BigDecimal quantity,
            BigDecimal unitPrice,
            String note
    ) {
    }
}
