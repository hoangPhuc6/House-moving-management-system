package com.example.house_moving_service.modules.scheduling.dto.request;

import com.example.house_moving_service.modules.scheduling.enums.VehicleIncidentKind;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Nhân viên trên chuyến báo xe gặp sự cố. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReportVehicleIncidentRequest {

    @NotNull(message = "Xe gặp sự cố không được để trống")
    private Integer vehicleId;

    @NotNull(message = "Loại sự cố không được để trống (ENGINE / TIRE / ELECTRIC / BRAKE / ACCIDENT / OTHER)")
    private VehicleIncidentKind kind;

    @NotBlank(message = "Mô tả không được để trống: xe bị gì, đang ở đâu, đồ đạc có an toàn không")
    @Size(max = 5000, message = "Mô tả tối đa 5000 ký tự")
    private String description;
}
