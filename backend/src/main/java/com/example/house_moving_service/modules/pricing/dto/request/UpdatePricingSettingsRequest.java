package com.example.house_moving_service.modules.pricing.dto.request;

import jakarta.validation.constraints.DecimalMax;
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

/**
 * Admin sửa cấu hình giá: ghi đè toàn bộ (PUT), trường nào cũng bắt buộc.
 * Giới hạn số chữ số khớp với kiểu cột trong DB.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdatePricingSettingsRequest {

    @NotBlank(message = "Địa chỉ bãi xe không được để trống")
    @Size(max = 500, message = "Địa chỉ bãi xe tối đa 500 ký tự")
    private String depotAddress;

    @NotNull(message = "Vĩ độ bãi xe không được để trống")
    @DecimalMin(value = "-90", message = "Vĩ độ phải từ -90 đến 90")
    @DecimalMax(value = "90", message = "Vĩ độ phải từ -90 đến 90")
    @Digits(integer = 3, fraction = 7, message = "Vĩ độ tối đa 7 chữ số thập phân")
    private BigDecimal depotLat;

    @NotNull(message = "Kinh độ bãi xe không được để trống")
    @DecimalMin(value = "-180", message = "Kinh độ phải từ -180 đến 180")
    @DecimalMax(value = "180", message = "Kinh độ phải từ -180 đến 180")
    @Digits(integer = 3, fraction = 7, message = "Kinh độ tối đa 7 chữ số thập phân")
    private BigDecimal depotLng;

    @NotNull(message = "Bán kính phục vụ không được để trống")
    @DecimalMin(value = "0", inclusive = false, message = "Bán kính phục vụ phải lớn hơn 0")
    @Digits(integer = 4, fraction = 2, message = "Bán kính phục vụ không hợp lệ (tối đa 4 chữ số phần nguyên, 2 chữ số thập phân)")
    private BigDecimal serviceRadiusKm;

    @NotNull(message = "Phần trăm cọc không được để trống")
    @DecimalMin(value = "0", message = "Phần trăm cọc phải từ 0 đến 100")
    @DecimalMax(value = "100", message = "Phần trăm cọc phải từ 0 đến 100")
    @Digits(integer = 3, fraction = 2, message = "Phần trăm cọc tối đa 2 chữ số thập phân")
    private BigDecimal depositPercent;

    @NotNull(message = "Số giờ nhân công đã gồm trong giá không được để trống")
    @DecimalMin(value = "0", inclusive = false, message = "Số giờ nhân công đã gồm trong giá phải lớn hơn 0")
    @Digits(integer = 3, fraction = 1, message = "Số giờ nhân công không hợp lệ (tối đa 3 chữ số phần nguyên, 1 chữ số thập phân)")
    private BigDecimal laborIncludedHours;

    @NotNull(message = "Số phút mỗi block ngoài giờ không được để trống")
    @Min(value = 1, message = "Số phút mỗi block ngoài giờ phải lớn hơn 0")
    private Integer overtimeBlockMinutes;

    @NotNull(message = "Số phút chờ miễn phí không được để trống")
    @Min(value = 1, message = "Số phút chờ miễn phí phải lớn hơn 0")
    private Integer waitFreeMinutes;

    @NotNull(message = "Số giờ khóa dời lịch không được để trống")
    @Min(value = 1, message = "Số giờ khóa dời lịch phải lớn hơn 0")
    private Integer rescheduleLockHours;

    @NotNull(message = "Phần trăm cọc bị giữ khi khách khai sai không được để trống")
    @DecimalMin(value = "0", message = "Phần trăm cọc bị giữ phải từ 0 đến 100")
    @DecimalMax(value = "100", message = "Phần trăm cọc bị giữ phải từ 0 đến 100")
    @Digits(integer = 3, fraction = 2, message = "Phần trăm cọc bị giữ tối đa 2 chữ số thập phân")
    private BigDecimal customerFaultForfeitPercent;

    @NotNull(message = "Số giờ báo giá còn hiệu lực không được để trống")
    @Min(value = 1, message = "Số giờ báo giá còn hiệu lực phải lớn hơn 0")
    private Integer quoteValidHours;

    @NotNull(message = "Số giờ được khiếu nại không được để trống")
    @Min(value = 1, message = "Số giờ được khiếu nại phải lớn hơn 0")
    private Integer claimWindowHours;

    @NotNull(message = "Bán kính khảo sát tận nơi không được để trống")
    @DecimalMin(value = "0", inclusive = false, message = "Bán kính khảo sát tận nơi phải lớn hơn 0")
    @Digits(integer = 4, fraction = 2, message = "Bán kính khảo sát không hợp lệ (tối đa 4 chữ số phần nguyên, 2 chữ số thập phân)")
    private BigDecimal freeSurveyRadiusKm;
}
