package com.example.house_moving_service.modules.pricing.service;

import java.math.BigDecimal;
import java.util.List;

/**
 * Bộ giả định cho giá ước lượng trên trang chủ, đặt ở một chỗ để dễ sửa. Không nhận từ frontend.
 * Xe và dịch vụ tìm theo tên trong bảng giá (V2__seed.sql); Admin đổi tên thì sửa ở đây.
 *
 * <p>Giá của từng gói mẫu tính với {@link #PACKAGE_KM} km, trong bán kính phục vụ (chưa tính phí ngoài vùng).
 */
public final class SampleEstimatePresets {

    /** Quãng đường dùng để tính giá các gói mẫu. */
    public static final BigDecimal PACKAGE_KM = BigDecimal.TEN;
    /** Quãng đường tối đa nhận ở ô "Tạm tính theo quãng đường". */
    public static final BigDecimal MAX_KM = new BigDecimal("300");

    public static final String TRUCK_1_25_TON = "Xe tải 1.25 tấn";
    public static final String TRUCK_2_TON = "Xe tải 2 tấn";
    public static final String TRUCK_5_TON = "Xe tải 5 tấn";
    public static final String CARTON_MEDIUM = "Thùng carton 60x40x40 (vừa)";
    public static final String ASSEMBLY = "Tháo lắp tủ / giường";

    /**
     * Một bộ giả định: 1 xe, số người bốc xếp (chưa tính tài xế), số giờ, số thùng carton vừa, số món tháo lắp.
     */
    public record Preset(
            String code,
            String name,
            String description,
            String vehicleName,
            int workers,
            BigDecimal hours,
            int cartons,
            int assemblies
    ) {
    }

    /** Ô "Tạm tính theo quãng đường": km do khách nhập. */
    public static final Preset BY_DISTANCE = new Preset("BY_DISTANCE", "Tạm tính theo quãng đường",
            "Nhà 1–2 phòng ngủ", TRUCK_2_TON, 3, new BigDecimal("3"), 10, 0);

    /** Ba gói mẫu trong "Bảng giá tham khảo". */
    public static final List<Preset> PACKAGES = List.of(
            new Preset("SMALL_APARTMENT", "Căn hộ nhỏ", "Studio, 1 phòng ngủ",
                    TRUCK_1_25_TON, 2, new BigDecimal("2"), 10, 0),
            new Preset("FAMILY", "Gia đình", "2–3 phòng ngủ, nhà phố",
                    TRUCK_2_TON, 4, new BigDecimal("4"), 20, 2),
            new Preset("OFFICE", "Văn phòng", "Doanh nghiệp, cửa hàng",
                    TRUCK_5_TON, 6, new BigDecimal("5"), 0, 0));

    private SampleEstimatePresets() {
    }
}
