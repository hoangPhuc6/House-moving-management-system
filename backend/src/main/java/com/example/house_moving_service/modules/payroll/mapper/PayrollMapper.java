package com.example.house_moving_service.modules.payroll.mapper;

import com.example.house_moving_service.modules.payroll.dto.response.PayrollDetailResponse;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollSummaryResponse;
import com.example.house_moving_service.modules.payroll.dto.response.SalaryConfigResponse;
import com.example.house_moving_service.modules.payroll.entity.Payroll;
import com.example.house_moving_service.modules.payroll.entity.PayrollTrip;
import com.example.house_moving_service.modules.payroll.entity.StaffSalaryConfig;
import com.example.house_moving_service.modules.payroll.helper.PayrollCalculator;
import com.example.house_moving_service.modules.scheduling.dto.StaffLeave;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;

public final class PayrollMapper {

    private PayrollMapper() {
    }

    public static PayrollSummaryResponse toSummary(Payroll p) {
        return PayrollSummaryResponse.builder()
                .id(p.getId())
                .month(YearMonth.from(p.getPeriodMonth()))
                .staffId(p.getStaff().getId())
                .staffCode(p.getStaff().getStaffCode())
                .fullName(p.getStaff().getFullName())
                .role(p.getStaff().jobRole())
                .status(p.getStatus())
                .baseSalary(p.getBaseSalary())
                .standardDays(p.getStandardDays())
                .preHireDays(p.getPreHireDays())
                .unpaidDays(p.getUnpaidDays())
                .basePay(p.getBasePay())
                .includedPay(p.getIncludedPay())
                .tripCount(p.getTrips().size())
                .totalHours(p.getTrips().stream().map(PayrollTrip::getHours).filter(Objects::nonNull)
                        .reduce(BigDecimal.ZERO, BigDecimal::add))
                .hourlyRate(p.getHourlyRate())
                .tripPayTotal(p.getTripPayTotal())
                .tripExtraPay(p.getTripExtraPay())
                .driverPay(p.getDriverPay())
                .bonusTotal(p.getBonusTotal())
                .deductionTotal(p.getDeductionTotal())
                .grossPay(p.grossPay())
                .netPay(p.getNetPay())
                .needsReview(p.getTrips().stream().anyMatch(PayrollTrip::needsReview))
                .approvedAt(p.getApprovedAt())
                .paidAt(p.getPaidAt())
                .build();
    }

    public static PayrollDetailResponse toDetail(Payroll p, List<StaffLeave> leaves) {
        return new PayrollDetailResponse(toSummary(p), PayrollCalculator.maxDamage(p),
                p.getTrips().stream().map(PayrollMapper::toTrip).toList(),
                p.getAdjustments().stream().map(a -> new PayrollDetailResponse.Adjustment(a.getId(), a.getType(),
                        a.getAmount(), a.getReason(), a.getCreatedAt())).toList(),
                leaves);
    }

    public static SalaryConfigResponse toConfig(StaffSalaryConfig c) {
        return SalaryConfigResponse.builder()
                .id(c.getId())
                .effectiveMonth(YearMonth.from(c.getEffectiveMonth()))
                .baseSalary(c.getBaseSalary())
                .includedTripPay(c.getIncludedTripPay())
                .hourlyRate(c.getHourlyRate())
                .driverTripAllowance(c.getDriverTripAllowance())
                .build();
    }

    private static PayrollDetailResponse.Trip toTrip(PayrollTrip t) {
        return PayrollDetailResponse.Trip.builder()
                .id(t.getId())
                .bookingCode(t.getBookingCode())
                .handedOverAt(t.getHandedOverAt())
                .role(t.getRole())
                .replacedMidTrip(t.isReplacedMidTrip())
                .hours(t.getHours())
                .tripPay(t.getTripPay())
                .driverAllowance(t.getDriverAllowance())
                .manual(t.isManual())
                .needsReview(t.needsReview())
                .note(t.getNote())
                .build();
    }
}
