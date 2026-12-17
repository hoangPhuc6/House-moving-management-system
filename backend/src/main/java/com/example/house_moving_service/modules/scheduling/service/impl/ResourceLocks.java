package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Objects;

/**
 * Khóa tư vấn theo xe / nhân viên trong transaction đang mở, để "kiểm tra trùng rồi mới ghi" (xếp đội, đổi lịch, lịch
 * nghỉ, thay xe khi sự cố) chạy tuần tự trên cùng một tài nguyên. Luôn khóa xe trước rồi tới người, mỗi loại theo ID
 * tăng dần, để hai giao dịch không chờ nhau vòng tròn (deadlock).
 */
@Component
@RequiredArgsConstructor
class ResourceLocks {

    static final int VEHICLE_NAMESPACE = 8201;
    static final int STAFF_NAMESPACE = 8202;

    private final MovingScheduleRepository movingScheduleRepository;

    void lockVehicles(Collection<Integer> vehicleIds) {
        vehicleIds.stream().filter(Objects::nonNull).distinct().sorted()
                .forEach(id -> movingScheduleRepository.acquireTransactionLock(VEHICLE_NAMESPACE, id));
    }

    /** staffIds là staff.id. */
    void lockStaff(Collection<Long> staffIds) {
        staffIds.stream().filter(Objects::nonNull).distinct().sorted()
                .forEach(id -> movingScheduleRepository.acquireTransactionLock(STAFF_NAMESPACE, Math.toIntExact(id)));
    }
}
