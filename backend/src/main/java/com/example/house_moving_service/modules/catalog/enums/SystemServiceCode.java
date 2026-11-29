package com.example.house_moving_service.modules.catalog.enums;

/**
 * Mã cố định (cột services.code) của các dịch vụ do hệ thống tự cộng khi tính giá. Gán bằng migration, không sửa qua API.
 * Dịch vụ có mã được sửa giá nhưng không tắt / xóa được.
 */
public final class SystemServiceCode {

    /** Nhân viên bốc xếp, giá 1 người đã gồm labor_included_hours giờ đầu. */
    public static final String LABOR = "LABOR";
    /** Giờ thêm bốc xếp, giá 1 người·giờ. */
    public static final String LABOR_OVERTIME = "LABOR_OVERTIME";
    /** Phí chờ khách, giá 1 giờ, trừ wait_free_minutes. */
    public static final String WAIT_FEE = "WAIT_FEE";
    /** Phụ phí lầu: đã tắt, báo giá không tính (nhân công tính theo giờ); giữ mã cho dữ liệu cũ. */
    public static final String SURCHARGE_STAIRS = "SURCHARGE_STAIRS";
    /** Phụ phí hẻm: đã tắt, báo giá không tính (nhân công tính theo giờ); giữ mã cho dữ liệu cũ. */
    public static final String SURCHARGE_DEEP_ALLEY = "SURCHARGE_DEEP_ALLEY";
    /**
     * Phụ phí mỗi km vượt số km đã gồm trong giá xe, theo mô hình giá cũ.
     *
     * @deprecated Schema mới tính xe theo bậc km (vehicle_price_tiers), không có dịch vụ này. Còn giữ vì engine giá cũ
     * và phụ phí hiện trường EXTRA_DISTANCE đang dùng; xóa khi các chỗ đó chuyển xong.
     */
    @Deprecated(forRemoval = true)
    public static final String SURCHARGE_EXTRA_KM = "SURCHARGE_EXTRA_KM";

    private SystemServiceCode() {
    }
}
