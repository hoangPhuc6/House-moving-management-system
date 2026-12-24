package com.example.house_moving_service.modules.payroll.helper;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;

/** Ngày công chuẩn: mọi ngày trừ Chủ nhật. */
public final class WorkingDays {

    private WorkingDays() {
    }

    public static int inMonth(YearMonth month) {
        return between(month.atDay(1), month.plusMonths(1).atDay(1));
    }

    /** Ngày công của tháng nằm trước ngày vào làm; chưa ghi ngày vào làm thì 0. */
    public static int beforeHire(YearMonth month, LocalDate hireDate) {
        if (hireDate == null || !hireDate.isAfter(month.atDay(1))) {
            return 0;
        }
        LocalDate monthEnd = month.plusMonths(1).atDay(1);
        return between(month.atDay(1), hireDate.isBefore(monthEnd) ? hireDate : monthEnd);
    }

    private static int between(LocalDate from, LocalDate toExclusive) {
        return (int) from.datesUntil(toExclusive).filter(d -> d.getDayOfWeek() != DayOfWeek.SUNDAY).count();
    }
}
