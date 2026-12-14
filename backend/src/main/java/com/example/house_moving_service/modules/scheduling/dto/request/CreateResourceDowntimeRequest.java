package com.example.house_moving_service.modules.scheduling.dto.request;

import com.example.house_moving_service.modules.scheduling.enums.DowntimeReason;
import com.example.house_moving_service.modules.scheduling.enums.DowntimeTarget;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * Tạo lịch nghỉ: target = VEHICLE thì truyền vehicleId (lý do MAINTENANCE / REPAIR / INSPECTION / OTHER);
 * target = STAFF thì truyền staffUserId = users.id của nhân viên (lý do LEAVE / SICK / OTHER).
 * Khoảng ngày [fromDate, toDate] tính cả hai đầu. Kiểm tra chéo các trường ở service.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateResourceDowntimeRequest {

    @NotNull(message = "Đối tượng nghỉ không được để trống (VEHICLE / STAFF)")
    private DowntimeTarget target;

    private Integer vehicleId;

    private Long staffUserId;

    @NotNull(message = "Lý do không được để trống")
    private DowntimeReason reason;

    @NotNull(message = "Ngày bắt đầu không được để trống")
    private LocalDate fromDate;

    @NotNull(message = "Ngày kết thúc không được để trống")
    private LocalDate toDate;

    @Size(max = 2000, message = "Ghi chú tối đa 2000 ký tự")
    private String note;
}
