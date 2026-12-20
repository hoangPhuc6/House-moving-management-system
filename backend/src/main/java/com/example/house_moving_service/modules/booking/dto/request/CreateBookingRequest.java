package com.example.house_moving_service.modules.booking.dto.request;

import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Khách đặt đơn.
 * <ul>
 *   <li>Trọn gói (FULL_PACKAGE): bắt buộc {@code survey}; {@code services} là tiện ích mong muốn (PACKING, ASSEMBLY);
 *       không có giá lúc đặt, báo giá lập sau khảo sát.</li>
 *   <li>Chỉ thuê xe (TRUCK_ONLY): bắt buộc {@code vehicles}, {@code rentalHours}; {@code workers} gồm tài xế (0 = chỉ
 *       thuê xe); {@code services} là vật tư đóng gói mua kèm (bán đứt, chỉ PACKING); không có khảo sát; giá tính ngay.</li>
 * </ul>
 * {@code voucherCode} không bắt buộc: mã phải còn dùng được cho gói đã chọn, không thì không tạo đơn. Thuê xe trừ ngay
 * vào giá; trọn gói chỉ giữ mã, trừ khi lập báo giá.
 */
@Getter
@Setter
@NoArgsConstructor
// private: chỉ cho @Builder. Để public thì Jackson tạo object bằng constructor này, trường bị thiếu mất giá trị mặc định
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class CreateBookingRequest {

    @NotNull(message = "Gói dịch vụ không được để trống")
    private ServiceMode serviceMode;

    @NotNull(message = "Thời gian chuyển nhà không được để trống")
    private LocalDateTime desiredStartAt;

    @NotBlank(message = "Tên người liên hệ không được để trống")
    @Size(max = 255, message = "Tên người liên hệ không được vượt quá 255 ký tự")
    private String contactName;

    @NotBlank(message = "Số điện thoại liên hệ không được để trống")
    @Pattern(
            regexp = "^(0|\\+84)[3|5|7|8|9][0-9]{8}$",
            message = "Số điện thoại liên hệ không đúng định dạng Việt Nam"
    )
    private String contactPhone;

    @Size(max = 1000, message = "Ghi chú không được vượt quá 1000 ký tự")
    private String note;

    @NotNull(message = "Điểm đi không được để trống")
    @Valid
    private BookingLocationRequest pickup;

    @NotNull(message = "Điểm đến không được để trống")
    @Valid
    private BookingLocationRequest dropoff;

    // Trọn gói: tiện ích mong muốn (vật tư đóng gói, tháo lắp). Thuê xe: vật tư đóng gói mua kèm. Không bắt buộc.
    // Xe, nhân công, phụ phí không chọn ở đây
    @Valid
    @Builder.Default
    private List<RequestedServiceRequest> services = new ArrayList<>();

    // Trọn gói bắt buộc có; thuê xe không có
    @Valid
    private SurveyPreferenceRequest survey;

    // ---------- Chỉ thuê xe ----------

    // Các xe khách chọn, ít nhất 1 xe
    @Valid
    @Builder.Default
    private List<BookingVehicleRequest> vehicles = new ArrayList<>();

    // Số người bốc vác gồm tài xế (mỗi xe 1 tài xế, tiền lái nằm trong tiền xe); 0 hoặc trống = chỉ thuê xe
    @Min(value = 0, message = "Số người bốc vác không được âm")
    @Max(value = 100, message = "Số người bốc vác không được vượt quá 100")
    private Integer workers;

    // Số giờ thuê (tối thiểu, bước, tối đa kiểm theo cấu hình giá)
    private BigDecimal rentalHours;

    // Mã voucher khách nhập; trống = không dùng
    @Size(max = 30, message = "Mã voucher không được vượt quá 30 ký tự")
    private String voucherCode;
}
