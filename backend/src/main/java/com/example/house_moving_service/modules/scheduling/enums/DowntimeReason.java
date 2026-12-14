package com.example.house_moving_service.modules.scheduling.enums;

import java.util.EnumSet;
import java.util.Set;

/** Lý do nghỉ (resource_downtimes.reason). Ba lý do đầu dành cho xe, LEAVE / SICK cho nhân viên, OTHER dùng chung. */
public enum DowntimeReason {
    MAINTENANCE,
    REPAIR,
    INSPECTION,
    LEAVE,
    SICK,
    OTHER;

    public static final Set<DowntimeReason> VEHICLE_REASONS = EnumSet.of(MAINTENANCE, REPAIR, INSPECTION, OTHER);
    public static final Set<DowntimeReason> STAFF_REASONS = EnumSet.of(LEAVE, SICK, OTHER);

    public boolean appliesTo(DowntimeTarget target) {
        return target == DowntimeTarget.VEHICLE ? VEHICLE_REASONS.contains(this) : STAFF_REASONS.contains(this);
    }
}
