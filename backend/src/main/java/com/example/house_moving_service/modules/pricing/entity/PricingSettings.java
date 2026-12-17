package com.example.house_moving_service.modules.pricing.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Cấu hình quy tắc giá, chỉ có 1 dòng (id = 1) do migration tạo sẵn.
 * Không tạo hay xóa qua API, chỉ đọc và sửa.
 */
@Entity
@Table(name = "pricing_settings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PricingSettings {

    /** Id của dòng cấu hình duy nhất. */
    public static final int SINGLETON_ID = 1;

    // Không tự sinh: luôn là 1
    @Id
    private Integer id;

    @Column(name = "depot_address", nullable = false, length = 500)
    private String depotAddress;

    @Column(name = "depot_lat", nullable = false, precision = 10, scale = 7)
    private BigDecimal depotLat;

    @Column(name = "depot_lng", nullable = false, precision = 10, scale = 7)
    private BigDecimal depotLng;

    // Ngoài bán kính vẫn nhận đơn, tự cộng phí ngoài vùng theo km vượt
    @Column(name = "service_radius_km", nullable = false, precision = 6, scale = 2)
    private BigDecimal serviceRadiusKm;

    // Cọc = % tổng báo giá
    @Column(name = "deposit_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal depositPercent;

    // Giá nhân công / người / chuyến đã gồm số giờ này
    @Column(name = "labor_included_hours", nullable = false, precision = 4, scale = 1)
    private BigDecimal laborIncludedHours;

    // Ngoài giờ làm tròn lên theo block (phút)
    @Column(name = "overtime_block_minutes", nullable = false)
    private Integer overtimeBlockMinutes;

    @Column(name = "wait_free_minutes", nullable = false)
    private Integer waitFreeMinutes;

    // Còn ít hơn số giờ này trước giờ đi: khóa dời lịch, hủy mất cọc
    @Column(name = "reschedule_lock_hours", nullable = false)
    private Integer rescheduleLockHours;

    // Hủy do khách khai sai: % cọc bị giữ lại
    @Column(name = "customer_fault_forfeit_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal customerFaultForfeitPercent;

    // Quá hạn chưa chốt và cọc thì báo giá hết hạn
    @Column(name = "quote_valid_hours", nullable = false)
    private Integer quoteValidHours;

    // Khiếu nại được trong số giờ này kể từ lúc bàn giao
    @Column(name = "claim_window_hours", nullable = false)
    private Integer claimWindowHours;

    // Ngoài bán kính (bãi xe tới điểm đi) chỉ cho khảo sát qua ảnh / gọi video
    @Column(name = "free_survey_radius_km", nullable = false, precision = 6, scale = 2)
    private BigDecimal freeSurveyRadiusKm;

    // Lưu id người sửa, không nối entity User để không phụ thuộc vào module tài khoản
    @Column(name = "updated_by")
    private Integer updatedBy;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
