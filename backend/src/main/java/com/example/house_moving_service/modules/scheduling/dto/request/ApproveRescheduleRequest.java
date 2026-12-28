package com.example.house_moving_service.modules.scheduling.dto.request;

/**
 * Điều phối duyệt yêu cầu đổi lịch.
 *
 * @param staffId chỉ dùng cho lịch khảo sát: đổi sang người khảo sát này (users.id); trống = giữ người đang phân
 */
public record ApproveRescheduleRequest(Long staffId) {
}
