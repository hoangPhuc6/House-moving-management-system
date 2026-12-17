package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.scheduling.entity.Vehicle;
import com.example.house_moving_service.modules.scheduling.helper.TripActivity;
import com.example.house_moving_service.modules.scheduling.repository.ResourceDowntimeRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleVehicleAssignmentRepository;
import com.example.house_moving_service.modules.survey.service.SurveyStaffScheduleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Kiểm tra trùng lịch dùng chung cho xếp đội, đổi lịch và thay xe / tài xế khi sự cố. Một xe / người bận trong
 * [start, end) khi: ở chuyến khác còn giữ (xem {@link TripActivity}), có lịch nghỉ giao với các ngày của khung giờ,
 * hoặc (chỉ người) có lịch khảo sát giao với khung giờ. Người gọi phải khóa tài nguyên trước ({@link ResourceLocks}).
 */
@Component
@RequiredArgsConstructor
class ResourceConflictChecker {

    private final ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;
    private final ScheduleStaffAssignmentRepository staffAssignmentRepository;
    private final ResourceDowntimeRepository downtimeRepository;
    private final SurveyStaffScheduleService surveyStaffScheduleService;

    /** Ném 8011 (trùng chuyến) hoặc 8022 (lịch nghỉ) với biển số các xe bị trùng. */
    void ensureVehiclesFree(Collection<Vehicle> vehicles, LocalDateTime start, LocalDateTime end, Integer excludeScheduleId) {
        if (vehicles.isEmpty()) {
            return;
        }
        Map<Integer, Vehicle> byId = vehicles.stream().collect(Collectors.toMap(Vehicle::getId, Function.identity(), (a, b) -> a));
        List<Integer> busy = vehicleAssignmentRepository.findConflictingVehicleIds(byId.keySet(), start, end, excludeScheduleId);
        if (!busy.isEmpty()) {
            throw new AppException(ErrorCode.ERR_MOVING_VEHICLE_CONFLICT, plates(busy, byId));
        }
        List<Integer> down = downtimeRepository.findDownVehicleIds(byId.keySet(), firstDay(start), lastDay(end));
        if (!down.isEmpty()) {
            throw new AppException(ErrorCode.ERR_MOVING_RESOURCE_DOWN, "xe " + plates(down, byId));
        }
    }

    /** Ném 8013 (trùng chuyến), 8022 (nghỉ phép) hoặc 8014 (trùng khảo sát) với họ tên các nhân viên bị trùng. */
    void ensureStaffFree(Collection<Staff> staff, LocalDateTime start, LocalDateTime end, Integer excludeScheduleId) {
        if (staff.isEmpty()) {
            return;
        }
        Map<Long, Staff> byId = staff.stream().collect(Collectors.toMap(Staff::getId, Function.identity(), (a, b) -> a));
        List<Long> busy = staffAssignmentRepository.findConflictingStaffIds(byId.keySet(), start, end, excludeScheduleId);
        if (!busy.isEmpty()) {
            throw new AppException(ErrorCode.ERR_MOVING_STAFF_CONFLICT, names(busy, byId));
        }
        List<Long> down = downtimeRepository.findDownStaffIds(byId.keySet(), firstDay(start), lastDay(end));
        if (!down.isEmpty()) {
            throw new AppException(ErrorCode.ERR_MOVING_RESOURCE_DOWN, "nhân viên " + names(down, byId));
        }
        // Lịch khảo sát tra theo users.id; hồ sơ chưa gắn tài khoản thì không thể có lịch khảo sát
        List<Long> surveying = byId.values().stream()
                .filter(s -> s.getUserId() != null && surveyStaffScheduleService.hasSurveyBetween(s.getUserId(), start, end))
                .map(Staff::getId)
                .toList();
        if (!surveying.isEmpty()) {
            throw new AppException(ErrorCode.ERR_MOVING_STAFF_SURVEY_CONFLICT, names(surveying, byId));
        }
    }

    private static LocalDate firstDay(LocalDateTime start) {
        return TripActivity.firstDay(start);
    }

    private static LocalDate lastDay(LocalDateTime end) {
        return TripActivity.lastDay(end);
    }

    private static String plates(Collection<Integer> ids, Map<Integer, Vehicle> byId) {
        return ids.stream().map(id -> byId.get(id).getLicensePlate()).sorted().collect(Collectors.joining(", "));
    }

    private static String names(Collection<Long> ids, Map<Long, Staff> byId) {
        return ids.stream().map(id -> byId.get(id).getFullName()).sorted().collect(Collectors.joining(", "));
    }
}
