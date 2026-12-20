package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.modules.catalog.enums.ServiceTypeCode;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.ServicePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.Tier;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.VehiclePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.OffCatalogItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.VehicleItem;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Đơn mẫu BK-2026-0001 trong đặc tả "Mô tả cơ sở dữ liệu v3" (mục "Đơn hàng mẫu dùng xuyên suốt tài liệu"
 * và bảng quotation_items). Số liệu chép từ đặc tả, trừ phần nhân công: đặc tả tính 350.000/người đã gồm 4 giờ,
 * bảng giá hiện tại tính theo giờ (160.000/người đã gồm 2 giờ đầu, giờ thêm 80.000/người·giờ) nên 2 dòng
 * nhân công, ngoài giờ và tổng tiền khác đặc tả. Đặc tả có dòng phụ phí lầu 200.000 (điểm đi 2 lầu); phụ phí lầu, hẻm
 * đã bỏ nên báo giá không còn dòng này, số lầu chỉ ghi trong căn cứ báo giá.
 *
 * <p>Dùng chung cho các test của engine tính giá: đầu vào của đơn, đơn giá trong bảng giá mẫu,
 * và kết quả mong đợi của báo giá v1, v2.
 */
public final class SampleOrder {

    private SampleOrder() {
    }

    // ---------- Đầu vào (căn cứ báo giá trên quotations) ----------

    /** Km điểm đi → điểm đến, dùng tính bậc giá xe. */
    public static final BigDecimal DISTANCE_KM = new BigDecimal("14");
    /** Km bãi xe → điểm đi. */
    public static final BigDecimal DEPOT_TO_PICKUP_KM = new BigDecimal("6");
    /** Km bãi xe → điểm đến (bán kính 20 km nên vượt 4 km). */
    public static final BigDecimal DEPOT_TO_DROPOFF_KM = new BigDecimal("24");
    /** 1 xe tải 2 tấn. */
    public static final String VEHICLE_TYPE_NAME = "Xe tải 2 tấn";
    public static final BigDecimal VEHICLE_CAPACITY_TONS = new BigDecimal("2.00");
    public static final int VEHICLE_QUANTITY = 1;
    /** Số người bốc xếp, chưa tính tài xế. */
    public static final int WORKERS = 3;
    public static final BigDecimal ESTIMATED_HOURS = new BigDecimal("5");
    /** Số lầu khiêng bộ: điểm đi 2 (nhà phố không thang máy), điểm đến 0 (chung cư có thang máy). */
    public static final int FLOORS_FROM = 2;
    public static final int FLOORS_TO = 0;
    /** Độ dài hẻm khiêng bộ (m). */
    public static final int ALLEY_FROM_M = 0;
    public static final int ALLEY_TO_M = 0;
    /** Vật tư và dịch vụ thêm khách chọn (tên đúng như trong bảng giá mẫu). */
    public static final String CARTON_MEDIUM = "Thùng carton 60x40x40 (vừa)";
    public static final int CARTON_MEDIUM_QTY = 10;
    public static final String TAPE = "Băng keo đóng gói";
    public static final int TAPE_QTY = 2;
    public static final String ASSEMBLY_WARDROBE_BED = "Tháo lắp tủ / giường";
    public static final int ASSEMBLY_QTY = 2;

    // ---------- Bảng giá mẫu đặc tả dùng (phải khớp V2__seed.sql) ----------

    public static final BigDecimal SERVICE_RADIUS_KM = new BigDecimal("20");
    public static final BigDecimal DEPOSIT_PERCENT = new BigDecimal("20");
    public static final BigDecimal LABOR_INCLUDED_HOURS = new BigDecimal("2");
    public static final BigDecimal TWO_TON_MIN_FARE = new BigDecimal("150000");
    public static final BigDecimal TWO_TON_OUT_OF_AREA_PER_KM = new BigDecimal("7000");
    /** Bậc giá xe 2 tấn: 0–10 km 30.000, 10–30 km 20.000, từ 30 km 15.000. */
    public static final BigDecimal TWO_TON_TIER_1 = new BigDecimal("30000");
    public static final BigDecimal TWO_TON_TIER_2 = new BigDecimal("20000");
    public static final BigDecimal TWO_TON_TIER_3 = new BigDecimal("15000");
    public static final BigDecimal LABOR_PRICE = new BigDecimal("160000");
    public static final BigDecimal LABOR_OVERTIME_PRICE = new BigDecimal("80000");
    public static final BigDecimal STAIRS_PRICE = new BigDecimal("100000");
    public static final BigDecimal CARTON_MEDIUM_PRICE = new BigDecimal("25000");
    public static final BigDecimal TAPE_PRICE = new BigDecimal("15000");
    public static final BigDecimal ASSEMBLY_PRICE = new BigDecimal("150000");

    // ---------- Kết quả mong đợi ----------

    /** Một dòng báo giá mong đợi, đúng các cột của quotation_items. */
    public record ExpectedLine(
            String category,
            String serviceCode,
            String itemName,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal lineAmount,
            boolean isOffCatalog,
            String note
    ) {
    }

    private static ExpectedLine line(String category, String serviceCode, String itemName,
                                     String quantity, String unitPrice, String lineAmount,
                                     boolean isOffCatalog, String note) {
        return new ExpectedLine(category, serviceCode, itemName, new BigDecimal(quantity),
                new BigDecimal(unitPrice), new BigDecimal(lineAmount), isOffCatalog, note);
    }

    /**
     * Tên dịch vụ phụ phí lầu trong V2__seed.sql (dịch vụ đã tắt, engine không tính).
     * Tên dòng lấy theo dịch vụ trong bảng giá: đặc tả ghi "Thùng carton 60x40x40", bảng giá có thêm "(vừa)".
     */
    public static final String STAIRS_NAME = "Phụ phí lầu (không thang máy)";

    /** 7 dòng của báo giá v1, đúng thứ tự trong đặc tả (nhân công tính theo giờ, không có dòng phụ phí lầu). */
    public static List<ExpectedLine> v1Lines() {
        return List.of(
                line("VEHICLE", null, "Xe tải 2 tấn", "1", "380000", "380000", false,
                        "14 km: 10 × 30.000 + 4 × 20.000"),
                line("OUT_OF_AREA", null, "Phí ngoài vùng, xe tải 2 tấn", "4", "7000", "28000", false,
                        "Điểm đến cách bãi 24 km, vượt 4 km"),
                line("LABOR", "LABOR", "Nhân viên bốc xếp", "3", "160000", "480000", false,
                        "Đã gồm 2 giờ"),
                line("LABOR", "LABOR_OVERTIME", "Ngoài giờ bốc xếp", "9", "80000", "720000", false,
                        "3 người × 3 giờ (dự kiến 5h)"),
                line("MATERIAL", null, CARTON_MEDIUM, "10", "25000", "250000", false, null),
                line("MATERIAL", null, TAPE, "2", "15000", "30000", false, null),
                line("SERVICE", null, ASSEMBLY_WARDROBE_BED, "2", "150000", "300000", false,
                        "Tủ 3 cánh + giường 1m8"));
    }

    public static final BigDecimal V1_AMOUNT = new BigDecimal("2188000");
    public static final BigDecimal V1_DEPOSIT = new BigDecimal("437600");

    /** Dòng phát sinh ở hiện trường: tủ lạnh không có trong khảo sát, nhập tay ngoài bảng giá. */
    public static final ExpectedLine FRIDGE = line("SURCHARGE", null, "Thêm tủ lạnh 2 cánh", "1", "120000", "120000", true,
            "Không có trong khảo sát, khiêng 2 lầu");

    /** Báo giá v2 = toàn bộ 7 dòng của v1 + dòng tủ lạnh. */
    public static List<ExpectedLine> v2Lines() {
        List<ExpectedLine> lines = new ArrayList<>(v1Lines());
        lines.add(FRIDGE);
        return List.copyOf(lines);
    }

    public static final BigDecimal V2_AMOUNT = new BigDecimal("2308000");
    /** v2 gửi sau khi khách đã cọc nên giữ nguyên số cọc của v1. */
    public static final BigDecimal V2_DEPOSIT = V1_DEPOSIT;

    // ---------- Đầu vào và bảng giá dựng bằng kiểu của engine ----------

    /** Id dùng trong bảng giá mẫu dựng tay (không phải id trong DB). */
    public static final int TWO_TON_ID = 2;
    public static final int LABOR_ID = 1;
    public static final int LABOR_OVERTIME_ID = 2;
    public static final int WAIT_FEE_ID = 3;
    public static final int STAIRS_ID = 4;
    public static final int DEEP_ALLEY_ID = 5;
    public static final int CARTON_MEDIUM_ID = 7;
    public static final int TAPE_ID = 9;
    public static final int ASSEMBLY_ID = 11;

    /** Bảng giá mẫu khớp V2__seed.sql: phụ phí lầu, hẻm có trong bảng giá nhưng đã tắt. */
    public static PriceBook priceBook() {
        PricingSettingsSnapshot settings = PricingSettingsSnapshot.builder()
                .depotAddress("120 Cộng Hòa, Phường Tân Bình, TP. Hồ Chí Minh")
                .depotLat(new BigDecimal("10.8016000")).depotLng(new BigDecimal("106.6527000"))
                .serviceRadiusKm(SERVICE_RADIUS_KM).depositPercent(DEPOSIT_PERCENT)
                .laborIncludedHours(LABOR_INCLUDED_HOURS).overtimeBlockMinutes(30).waitFreeMinutes(30)
                .rescheduleLockHours(12).customerFaultForfeitPercent(new BigDecimal("50"))
                .quoteValidHours(24).claimWindowHours(48).freeSurveyRadiusKm(BigDecimal.TEN)
                .build();
        List<ServicePrice> services = List.of(
                ServicePrice.builder()
                        .id(LABOR_ID)
                        .code("LABOR")
                        .name("Nhân viên bốc xếp")
                        .unit("người")
                        .price(LABOR_PRICE)
                        .typeCode(ServiceTypeCode.LABOR)
                        .active(true)
                        .build(),
                ServicePrice.builder()
                        .id(LABOR_OVERTIME_ID)
                        .code("LABOR_OVERTIME")
                        .name("Ngoài giờ bốc xếp")
                        .unit("người·giờ")
                        .price(LABOR_OVERTIME_PRICE)
                        .typeCode(ServiceTypeCode.LABOR)
                        .active(true)
                        .build(),
                ServicePrice.builder()
                        .id(WAIT_FEE_ID)
                        .code("WAIT_FEE")
                        .name("Phí chờ khách")
                        .unit("giờ")
                        .price(new BigDecimal("150000"))
                        .typeCode(ServiceTypeCode.SURCHARGE)
                        .active(true)
                        .build(),
                ServicePrice.builder()
                        .id(STAIRS_ID)
                        .code("SURCHARGE_STAIRS")
                        .name(STAIRS_NAME)
                        .unit("lầu")
                        .price(STAIRS_PRICE)
                        .typeCode(ServiceTypeCode.SURCHARGE)
                        .active(false)
                        .build(),
                ServicePrice.builder()
                        .id(DEEP_ALLEY_ID)
                        .code("SURCHARGE_DEEP_ALLEY")
                        .name("Phụ phí hẻm (trung chuyển)")
                        .unit("đoạn 50m")
                        .price(new BigDecimal("80000"))
                        .typeCode(ServiceTypeCode.SURCHARGE)
                        .active(false)
                        .build(),
                ServicePrice.builder()
                        .id(CARTON_MEDIUM_ID)
                        .name(CARTON_MEDIUM)
                        .unit("thùng")
                        .price(CARTON_MEDIUM_PRICE)
                        .typeCode(ServiceTypeCode.PACKING)
                        .active(true)
                        .build(),
                ServicePrice.builder()
                        .id(TAPE_ID)
                        .name(TAPE)
                        .unit("cuộn")
                        .price(TAPE_PRICE)
                        .typeCode(ServiceTypeCode.PACKING)
                        .active(true)
                        .build(),
                ServicePrice.builder()
                        .id(ASSEMBLY_ID)
                        .name(ASSEMBLY_WARDROBE_BED)
                        .unit("món")
                        .price(ASSEMBLY_PRICE)
                        .typeCode(ServiceTypeCode.ASSEMBLY)
                        .active(true)
                        .build());
        VehiclePrice twoTon = VehiclePrice.builder()
                .id(TWO_TON_ID)
                .name(VEHICLE_TYPE_NAME)
                .minFare(TWO_TON_MIN_FARE)
                .outOfAreaPricePerKm(TWO_TON_OUT_OF_AREA_PER_KM)
                .maxWorkers(4)
                .active(true)
                .tiers(List.of(
                Tier.builder().fromKm(BigDecimal.ZERO).toKm(BigDecimal.TEN).pricePerKm(TWO_TON_TIER_1).build(),
                Tier.builder().fromKm(BigDecimal.TEN).toKm(new BigDecimal("30")).pricePerKm(TWO_TON_TIER_2).build(),
                Tier.builder().fromKm(new BigDecimal("30")).pricePerKm(TWO_TON_TIER_3).build()))
                .build();
        return PriceBook.of(settings, services, List.of(twoTon));
    }

    /** Đầu vào báo giá v1 (sau buổi video call, khách chưa cọc). */
    public static PricingInput v1Input() {
        return baseInput().build();
    }

    /** Đầu vào báo giá v2: thêm khoản tủ lạnh ngoài bảng giá, giữ số cọc đã đóng của v1. */
    public static PricingInput v2Input() {
        return baseInput()
                .offCatalog(List.of(OffCatalogItem.builder()
                        .name(FRIDGE.itemName())
                        .category(QuoteItemCategory.SURCHARGE)
                        .unit("món")
                        .quantity(FRIDGE.quantity())
                        .unitPrice(FRIDGE.unitPrice())
                        .note(FRIDGE.note())
                        .build()))
                .lockedDeposit(V1_DEPOSIT)
                .build();
    }

    private static PricingInput.PricingInputBuilder baseInput() {
        return PricingInput.builder()
                .distanceKm(DISTANCE_KM)
                .depotToPickupKm(DEPOT_TO_PICKUP_KM)
                .depotToDropoffKm(DEPOT_TO_DROPOFF_KM)
                .vehicles(List.of(new VehicleItem(TWO_TON_ID, VEHICLE_QUANTITY)))
                .workers(WORKERS)
                .estimatedHours(ESTIMATED_HOURS)
                .floorsFrom(FLOORS_FROM).floorsTo(FLOORS_TO)
                .alleyFromM(ALLEY_FROM_M).alleyToM(ALLEY_TO_M)
                .materials(List.of(
                        new ServiceItem(CARTON_MEDIUM_ID, new BigDecimal(CARTON_MEDIUM_QTY)),
                        new ServiceItem(TAPE_ID, new BigDecimal(TAPE_QTY))))
                .extras(List.of(new ServiceItem(ASSEMBLY_ID, new BigDecimal(ASSEMBLY_QTY), "Tủ 3 cánh + giường 1m8")));
    }

    /** Cọc = tổng × % cọc, làm tròn theo đồng. */
    public static BigDecimal deposit(BigDecimal amount) {
        return amount.multiply(DEPOSIT_PERCENT).divide(new BigDecimal("100"), 0, RoundingMode.HALF_UP);
    }
}
