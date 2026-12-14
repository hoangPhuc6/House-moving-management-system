package com.example.house_moving_service.modules.scheduling.dto.request;

import com.example.house_moving_service.modules.scheduling.enums.VehicleStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


/** Admin thêm xe vào đội xe. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateVehicleRequest {

    // Biển số được chuẩn hóa (bỏ khoảng trắng thừa, viết hoa) trước khi lưu, vd: 51C-123.45
    @NotBlank(message = "Biển số xe không được để trống")
    @Size(max = 30, message = "Biển số xe tối đa 30 ký tự")
    @Pattern(regexp = "^[0-9A-Za-z][0-9A-Za-z.\\- ]{3,29}$",
            message = "Biển số xe chỉ gồm chữ, số, dấu chấm, gạch ngang và khoảng trắng")
    private String licensePlate;

    @NotNull(message = "Loại xe không được để trống")
    private Integer vehicleTypeId;

    // Không truyền thì ACTIVE. Bảo dưỡng / sửa chữa ghi bằng lịch nghỉ (resource-downtimes), không phải trạng thái
    private VehicleStatus status;

    @Size(max = 5000, message = "Ghi chú tối đa 5000 ký tự")
    private String note;
}
