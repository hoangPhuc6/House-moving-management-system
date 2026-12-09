package com.example.house_moving_service.modules.scheduling.enums;

import java.util.EnumSet;
import java.util.Set;

/**
 * Bước hiện trường của chuyến (cột moving_schedules.field_stage, schema v4). Trạng thái chuyến = bookings.status +
 * field_stage. Entity MovingSchedule chưa map cột này nên đọc / ghi bằng native SQL (MovingScheduleRepository).
 */
public enum FieldStage {
    NOT_STARTED,
    MATERIALS_PICKED,
    WORKING,
    MOVING,
    ARRIVED,
    HANDED_OVER;

    /** Đội còn ở điểm đi, chưa bắt đầu làm: Leader lập được bản phát sinh tại điểm đi. */
    public static final Set<FieldStage> AT_PICKUP_BEFORE_WORK = EnumSet.of(NOT_STARTED, MATERIALS_PICKED);

    /** Bấm bắt đầu chờ khách được: chờ ở điểm đi (chưa bắt đầu làm) hoặc ở điểm đến (đã tới, chưa bàn giao). */
    public static final Set<FieldStage> WAITABLE = EnumSet.of(NOT_STARTED, MATERIALS_PICKED, ARRIVED);
}
