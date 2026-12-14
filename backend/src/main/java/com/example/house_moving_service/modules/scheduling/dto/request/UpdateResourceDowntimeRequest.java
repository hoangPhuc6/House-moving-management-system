package com.example.house_moving_service.modules.scheduling.dto.request;

import com.example.house_moving_service.modules.scheduling.enums.DowntimeReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/** Sửa lịch nghỉ (PUT): đổi lý do, khoảng ngày, ghi chú. Đối tượng (xe / nhân viên) giữ nguyên, muốn đổi thì xóa tạo lại. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateResourceDowntimeRequest {

    @NotNull(message = "Lý do không được để trống")
    private DowntimeReason reason;

    @NotNull(message = "Ngày bắt đầu không được để trống")
    private LocalDate fromDate;

    @NotNull(message = "Ngày kết thúc không được để trống")
    private LocalDate toDate;

    @Size(max = 2000, message = "Ghi chú tối đa 2000 ký tự")
    private String note;
}
