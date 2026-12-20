package com.example.house_moving_service.modules.scheduling.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Admin tạo loại xe (vd: Xe tải 1.25 tấn). */
@Getter
@Setter
@NoArgsConstructor
// private: chỉ cho @Builder. Để public thì Jackson tạo object bằng constructor này, trường bị thiếu mất giá trị mặc định
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class CreateVehicleTypeRequest {

    @NotBlank(message = "Tên loại xe không được để trống")
    @Size(max = 100, message = "Tên loại xe tối đa 100 ký tự")
    private String name;

    @Size(max = 5000, message = "Mô tả tối đa 5000 ký tự")
    private String description;

    @NotNull(message = "Tải trọng (tấn) không được để trống")
    @DecimalMin(value = "0", inclusive = false, message = "Tải trọng phải lớn hơn 0")
    @Digits(integer = 3, fraction = 2, message = "Tải trọng không hợp lệ (tối đa 3 chữ số phần nguyên, 2 chữ số thập phân)")
    private BigDecimal capacityTons;

    @NotNull(message = "Giá tối thiểu một xe không được để trống")
    @DecimalMin(value = "0", message = "Giá tối thiểu một xe không được âm")
    @Digits(integer = 10, fraction = 2, message = "Giá tối thiểu không hợp lệ (tối đa 10 chữ số phần nguyên, 2 chữ số thập phân)")
    private BigDecimal minFare;

    @NotNull(message = "Giá mỗi km ngoài bán kính phục vụ không được để trống")
    @DecimalMin(value = "0", message = "Giá mỗi km ngoài bán kính phục vụ không được âm")
    @Digits(integer = 10, fraction = 2, message = "Giá mỗi km ngoài bán kính không hợp lệ (tối đa 10 chữ số phần nguyên, 2 chữ số thập phân)")
    private BigDecimal outOfAreaPricePerKm;

    @NotNull(message = "Số người tối đa xe chở được không được để trống")
    @Min(value = 1, message = "Số người tối đa xe chở được phải từ 1 trở lên")
    private Integer maxWorkers;

    // Không truyền thì mặc định đang hoạt động
    @Builder.Default
    private Boolean isActive = true;
}
