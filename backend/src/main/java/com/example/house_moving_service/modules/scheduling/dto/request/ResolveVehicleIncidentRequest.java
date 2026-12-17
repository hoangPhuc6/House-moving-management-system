package com.example.house_moving_service.modules.scheduling.dto.request;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * Điều phối xử lý sự cố xe. Mọi trường không bắt buộc:
 * replacementVehicleId: xe thay cho chuyến (xe hỏng bị gỡ khỏi chuyến, tài xế chuyển sang lái xe mới);
 * replacementDriverUserId: users.id tài xế thay (người cũ bị gỡ, Leader chuyển theo nếu người cũ là Leader);
 * repairUntil: xe hỏng nghỉ tới hết ngày này (tạo lịch nghỉ REPAIR từ hôm nay).
 * Không truyền gì = xe sửa tại chỗ, chuyến chạy tiếp.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResolveVehicleIncidentRequest {

    private Integer replacementVehicleId;

    private Long replacementDriverUserId;

    private LocalDate repairUntil;

    @Size(max = 2000, message = "Ghi chú tối đa 2000 ký tự")
    private String note;
}
