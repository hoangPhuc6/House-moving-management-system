package com.example.house_moving_service.modules.payroll.service.impl;

import com.example.house_moving_service.modules.payroll.entity.Payroll;
import com.example.house_moving_service.modules.payroll.entity.PayrollTrip;
import com.example.house_moving_service.modules.payroll.entity.StaffSalaryConfig;
import com.example.house_moving_service.modules.payroll.helper.PayrollCalculator;
import com.example.house_moving_service.modules.payroll.helper.WorkingDays;
import com.example.house_moving_service.modules.scheduling.dto.TripWork;
import com.example.house_moving_service.modules.scheduling.service.StaffWorkLookupService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Nạp mức lương, ngày công và các chuyến vào bảng lương nháp rồi tính lại. Dùng chung khi lập và khi đổi mức lương. */
@Component
@RequiredArgsConstructor
class PayrollBuilder {

    private final StaffWorkLookupService staffWorkLookupService;

    /** Công của mọi nhân viên trong tháng, theo staff.id. */
    Map<Long, List<TripWork>> workOf(YearMonth month) {
        return staffWorkLookupService.findTripWork(month.atDay(1).atStartOfDay(), month.plusMonths(1).atDay(1).atStartOfDay())
                .stream().collect(Collectors.groupingBy(TripWork::staffId));
    }

    void rebuild(Payroll payroll, StaffSalaryConfig config, LocalDate hireDate, List<TripWork> work) {
        YearMonth month = YearMonth.from(payroll.getPeriodMonth());
        payroll.setBaseSalary(config.getBaseSalary());
        payroll.setIncludedTripPay(config.getIncludedTripPay());
        payroll.setHourlyRate(config.getHourlyRate());
        payroll.setStandardDays(WorkingDays.inMonth(month));
        payroll.setPreHireDays(WorkingDays.beforeHire(month, hireDate));
        syncTrips(payroll, config, work);
        PayrollCalculator.total(payroll);
    }

    /** Cập nhật dòng cũ tại chỗ thay vì xóa rồi chèn lại, để giữ số Admin đã sửa tay và không vướng unique. */
    private static void syncTrips(Payroll payroll, StaffSalaryConfig config, List<TripWork> work) {
        Map<Integer, PayrollTrip> existing = payroll.getTrips().stream()
                .collect(Collectors.toMap(PayrollTrip::getMovingScheduleId, Function.identity()));
        Set<Integer> current = work.stream().map(TripWork::scheduleId).collect(Collectors.toSet());
        payroll.getTrips().removeIf(t -> !current.contains(t.getMovingScheduleId()));
        for (TripWork item : work) {
            PayrollTrip trip = existing.get(item.scheduleId());
            if (trip == null) {
                trip = PayrollTrip.builder().payroll(payroll).movingScheduleId(item.scheduleId()).build();
                payroll.getTrips().add(trip);
            }
            trip.setBookingCode(item.bookingCode());
            trip.setHandedOverAt(item.handedOverAt());
            trip.setRole(item.role());
            trip.setReplacedMidTrip(item.replacedMidTrip());
            if (!trip.isManual()) {
                // Giờ của cả chuyến không đúng với người bị thay giữa chừng: để trống chờ Admin nhập
                trip.setHours(item.replacedMidTrip() ? null : item.hours());
                trip.setDriverAllowance(PayrollCalculator.driverAllowance(trip, config));
            }
        }
    }
}
