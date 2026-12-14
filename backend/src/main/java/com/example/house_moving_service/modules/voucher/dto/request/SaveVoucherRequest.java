package com.example.house_moving_service.modules.voucher.dto.request;

import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.voucher.enums.DiscountType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Thân request tạo / sửa voucher (sửa là ghi đè toàn bộ). Bật / tắt dùng API riêng, không đi qua request này.
 * Ràng buộc giữa các trường (kiểu giảm với mức giảm, ngày bắt đầu với ngày kết thúc...) kiểm ở service.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SaveVoucherRequest {

    // Lưu chữ in hoa; chỉ gồm A-Z, 0-9, '-', '_' (kiểm ở service sau khi chuẩn hóa)
    @NotBlank(message = "Mã voucher không được để trống")
    @Size(max = 30, message = "Mã voucher không được vượt quá 30 ký tự")
    private String code;

    @NotBlank(message = "Tên voucher không được để trống")
    @Size(max = 255, message = "Tên voucher không được vượt quá 255 ký tự")
    private String name;

    private String description;

    @NotNull(message = "Kiểu giảm (discountType) không được để trống")
    private DiscountType discountType;

    // PERCENTAGE: 1–100; FIXED_AMOUNT: số tiền giảm
    @NotNull(message = "Mức giảm (discountValue) không được để trống")
    @DecimalMin(value = "0.0", inclusive = false, message = "Mức giảm phải lớn hơn 0")
    @Digits(integer = 10, fraction = 2, message = "Mức giảm không hợp lệ (tối đa 2 chữ số thập phân)")
    private BigDecimal discountValue;

    // Chỉ dùng cho PERCENTAGE; để trống = không giới hạn
    @DecimalMin(value = "0.0", inclusive = false, message = "Trần giảm phải lớn hơn 0")
    @Digits(integer = 10, fraction = 2, message = "Trần giảm không hợp lệ (tối đa 2 chữ số thập phân)")
    private BigDecimal maxDiscountAmount;

    // Để trống = 0
    @DecimalMin(value = "0.0", message = "Giá trị đơn tối thiểu không được âm")
    @Digits(integer = 10, fraction = 2, message = "Giá trị đơn tối thiểu không hợp lệ (tối đa 2 chữ số thập phân)")
    private BigDecimal minOrderValue;

    // Để trống = áp cả hai gói
    private ServiceMode serviceMode;

    @NotNull(message = "Ngày bắt đầu (startsAt) không được để trống")
    private LocalDateTime startsAt;

    @NotNull(message = "Ngày kết thúc (endsAt) không được để trống")
    private LocalDateTime endsAt;

    // Để trống = không giới hạn
    @Min(value = 1, message = "Giới hạn tổng lượt phải từ 1 trở lên")
    private Integer usageLimitTotal;

    // Để trống = 1
    @Min(value = 1, message = "Giới hạn lượt mỗi khách phải từ 1 trở lên")
    private Integer usageLimitPerCustomer;
}
