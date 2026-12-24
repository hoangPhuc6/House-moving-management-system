package com.example.house_moving_service.modules.payroll.dto.response;

import com.example.house_moving_service.modules.payroll.enums.AdjustmentType;
import com.example.house_moving_service.modules.scheduling.dto.StaffLeave;
import com.example.house_moving_service.modules.scheduling.enums.StaffAssignmentRole;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Chi tiết bảng lương: từng chuyến, từng khoản cộng / trừ, lịch nghỉ trong tháng để đối chiếu ngày nghỉ không lương. */
public record PayrollDetailResponse(
        PayrollSummaryResponse summary,
        BigDecimal maxDamage,
        List<Trip> trips,
        List<Adjustment> adjustments,
        List<StaffLeave> leaves
) {

    @Builder
    public record Trip(
            Integer id,
            String bookingCode,
            LocalDateTime handedOverAt,
            StaffAssignmentRole role,
            boolean replacedMidTrip,
            BigDecimal hours,
            BigDecimal tripPay,
            BigDecimal driverAllowance,
            boolean manual,
            boolean needsReview,
            String note
    ) {
    }

    public record Adjustment(Integer id, AdjustmentType type, BigDecimal amount, String reason, LocalDateTime createdAt) {
    }
}
