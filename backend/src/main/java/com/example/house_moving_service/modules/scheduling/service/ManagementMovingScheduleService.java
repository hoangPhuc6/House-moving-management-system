package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.modules.scheduling.dto.request.AssignStaffRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.AssignVehiclesRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateMovingScheduleRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.RescheduleMovingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.ManagementMovingScheduleResponse;

/**
 * Điều phối xếp lịch (schema v4, mỗi đơn 1 chuyến): lập lịch, xếp xe, xếp người (DRIVER / LOADER, Leader), đổi giờ.
 * Mọi thay đổi xe / người / giờ có kiểm tra trùng chuyến khác, lịch nghỉ và lịch khảo sát. Sau mỗi lần xếp, đội được
 * so với báo giá đang hiệu lực: đủ thì đơn QUOTED_PENDING_SCHEDULE → ASSIGNED, thiếu lại thì ASSIGNED → QUOTED_PENDING_SCHEDULE.
 * Chỉ sửa được khi đơn QUOTED_PENDING_SCHEDULE / ASSIGNED và đội chưa bắt đầu (field_stage NOT_STARTED); thay xe hay
 * tài xế lúc đang chạy đi qua xử lý sự cố xe.
 */
public interface ManagementMovingScheduleService {

    /** Đơn phải QUOTED_PENDING_SCHEDULE, có báo giá ACCEPTED và chưa có chuyến. Không đổi trạng thái đơn. */
    ManagementMovingScheduleResponse create(Integer bookingId, CreateMovingScheduleRequest request, Long actorUserId);

    ManagementMovingScheduleResponse getDetail(Integer scheduleId);

    /** Chuyến của đơn; đơn chưa có chuyến → null, đơn không tồn tại → lỗi. */
    ManagementMovingScheduleResponse getByBooking(Integer bookingId);

    /** Ghi đè danh sách xe; tài xế của xe bị bỏ cũng bị gỡ khỏi chuyến. */
    ManagementMovingScheduleResponse assignVehicles(Integer scheduleId, AssignVehiclesRequest request, Long actorUserId);

    /** Ghi đè danh sách người: DRIVER kèm xe của chuyến (mỗi xe 1 tài xế), LOADER; đúng 1 Leader. */
    ManagementMovingScheduleResponse assignStaff(Integer scheduleId, AssignStaffRequest request, Long actorUserId);

    /** Đổi giờ; xe và người đang xếp phải còn rảnh ở giờ mới. */
    ManagementMovingScheduleResponse reschedule(Integer scheduleId, RescheduleMovingRequest request, Long actorUserId);
}
