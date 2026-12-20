package com.example.house_moving_service.modules.booking.dto.request;

import com.example.house_moving_service.modules.booking.enums.HouseType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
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

/** Một điểm của đơn (điểm đi hoặc điểm đến): địa chỉ 2 cấp, tọa độ, loại nhà, tầng. */
@Getter
@Setter
@NoArgsConstructor
// private: chỉ cho @Builder. Để public thì Jackson tạo object bằng constructor này, trường bị thiếu mất giá trị mặc định
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class BookingLocationRequest {

    @NotBlank(message = "Tỉnh / thành phố không được để trống")
    @Size(max = 100, message = "Tỉnh / thành phố không được vượt quá 100 ký tự")
    private String province;

    @NotBlank(message = "Phường / xã không được để trống")
    @Size(max = 100, message = "Phường / xã không được vượt quá 100 ký tự")
    private String ward;

    @NotBlank(message = "Số nhà, tên đường không được để trống")
    @Size(max = 255, message = "Số nhà, tên đường không được vượt quá 255 ký tự")
    private String street;

    // Địa chỉ đầy đủ để hiển thị
    @NotBlank(message = "Địa chỉ đầy đủ không được để trống")
    @Size(max = 500, message = "Địa chỉ đầy đủ không được vượt quá 500 ký tự")
    private String address;

    // Tọa độ bắt buộc: dùng tính km từ bãi xe (phí ngoài vùng, bán kính khảo sát tận nơi)
    @NotNull(message = "Vĩ độ không được để trống")
    @DecimalMin(value = "-90", message = "Vĩ độ phải từ -90 đến 90")
    @DecimalMax(value = "90", message = "Vĩ độ phải từ -90 đến 90")
    private BigDecimal lat;

    @NotNull(message = "Kinh độ không được để trống")
    @DecimalMin(value = "-180", message = "Kinh độ phải từ -180 đến 180")
    @DecimalMax(value = "180", message = "Kinh độ phải từ -180 đến 180")
    private BigDecimal lng;

    @NotNull(message = "Loại nhà không được để trống")
    private HouseType houseType;

    // Tầng khách khai, 0 = tầng trệt
    @Min(value = 0, message = "Tầng không được âm")
    @Max(value = 200, message = "Tầng không được vượt quá 200")
    @Builder.Default
    private int floor = 0;

    @Size(max = 1000, message = "Ghi chú địa điểm không được vượt quá 1000 ký tự")
    private String note;
}
