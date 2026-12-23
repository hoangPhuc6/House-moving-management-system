package com.example.house_moving_service.modules.report.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingStatisticsService;
import com.example.house_moving_service.modules.claim.service.ClaimLookupService;
import com.example.house_moving_service.modules.feedback.service.FeedbackLookupService;
import com.example.house_moving_service.modules.payment.service.PaymentStatisticsService;
import com.example.house_moving_service.modules.report.dto.response.DashboardResponse;
import com.example.house_moving_service.modules.report.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    static final int DEFAULT_DAYS = 30;
    static final int MAX_DAYS = 366;
    static final int DEFAULT_TOP = 5;
    static final int MAX_TOP = 20;

    private final BookingStatisticsService bookingStatisticsService;
    private final PaymentStatisticsService paymentStatisticsService;
    private final ClaimLookupService claimLookupService;
    private final FeedbackLookupService feedbackLookupService;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public DashboardResponse getDashboard(LocalDate from, LocalDate to, Integer topLimit) {
        LocalDate end = to != null ? to : LocalDate.now(clock);
        LocalDate start = from != null ? from : end.minusDays(DEFAULT_DAYS - 1L);
        if (start.getYear() < 2000 || end.getYear() > 9999) {
            throw new AppException(ErrorCode.ERR_DASHBOARD_INVALID_RANGE, "năm không hợp lệ");
        }
        if (end.isBefore(start)) {
            throw new AppException(ErrorCode.ERR_DASHBOARD_INVALID_RANGE, "to phải từ from trở đi");
        }
        if (ChronoUnit.DAYS.between(start, end) + 1 > MAX_DAYS) {
            throw new AppException(ErrorCode.ERR_DASHBOARD_INVALID_RANGE, "tối đa " + MAX_DAYS + " ngày");
        }
        int limit = topLimit == null ? DEFAULT_TOP : Math.max(1, Math.min(topLimit, MAX_TOP));
        // [start 00:00, end + 1 ngày 00:00)
        LocalDateTime rangeStart = start.atStartOfDay();
        LocalDateTime rangeEnd = end.plusDays(1).atStartOfDay();

        Map<BookingStatus, Long> created = bookingStatisticsService.countCreatedByStatus(rangeStart, rangeEnd);
        return DashboardResponse.builder()
                .from(start)
                .to(end)
                .bookings(DashboardResponse.Bookings.builder()
                        .currentByStatus(bookingStatisticsService.countByStatus())
                        .createdInRange(created.values().stream().mapToLong(Long::longValue).sum())
                        .createdByStatus(created)
                        .build())
                .revenue(paymentStatisticsService.summarizeRevenue(start, end))
                .receivables(paymentStatisticsService.summarizeReceivables())
                .topServices(bookingStatisticsService.topServices(rangeStart, rangeEnd, limit))
                .feedback(feedbackLookupService.summarize(rangeStart, rangeEnd))
                .claims(claimLookupService.summarize(rangeStart, rangeEnd))
                .build();
    }
}
