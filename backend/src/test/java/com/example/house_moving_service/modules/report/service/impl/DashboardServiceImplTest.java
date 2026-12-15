package com.example.house_moving_service.modules.report.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingStatisticsService;
import com.example.house_moving_service.modules.claim.service.ClaimLookupService;
import com.example.house_moving_service.modules.feedback.service.FeedbackLookupService;
import com.example.house_moving_service.modules.payment.service.PaymentStatisticsService;
import com.example.house_moving_service.modules.report.dto.response.DashboardResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DashboardServiceImplTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 16);
    private static final Clock CLOCK = Clock.fixed(TODAY.atTime(10, 0).atZone(ZONE).toInstant(), ZONE);

    @Mock
    private BookingStatisticsService bookingStatisticsService;
    @Mock
    private PaymentStatisticsService paymentStatisticsService;
    @Mock
    private ClaimLookupService claimLookupService;
    @Mock
    private FeedbackLookupService feedbackLookupService;

    private DashboardServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DashboardServiceImpl(bookingStatisticsService, paymentStatisticsService, claimLookupService,
                feedbackLookupService, CLOCK);
        Map<BookingStatus, Long> created = new EnumMap<>(BookingStatus.class);
        created.put(BookingStatus.COMPLETED, 3L);
        created.put(BookingStatus.CANCELLED, 1L);
        when(bookingStatisticsService.countCreatedByStatus(any(), any())).thenReturn(created);
    }

    @Test
    @DisplayName("Mặc định 30 ngày tới hôm nay, top 5, đếm đơn tạo trong khoảng")
    void defaults() {
        DashboardResponse res = service.getDashboard(null, null, null);

        assertEquals(TODAY.minusDays(29), res.from());
        assertEquals(TODAY, res.to());
        assertEquals(4, res.bookings().createdInRange());
        verify(bookingStatisticsService).topServices(TODAY.minusDays(29).atStartOfDay(), TODAY.plusDays(1).atStartOfDay(), 5);
        verify(paymentStatisticsService).summarizeRevenue(TODAY.minusDays(29), TODAY);
        verify(claimLookupService).summarize(eq(TODAY.minusDays(29).atStartOfDay()), eq(TODAY.plusDays(1).atStartOfDay()));
    }

    @Test
    @DisplayName("to trước from hoặc dài quá 366 ngày → ERR_DASHBOARD_INVALID_RANGE")
    void invalidRange() {
        assertEquals(ErrorCode.ERR_DASHBOARD_INVALID_RANGE, assertThrows(AppException.class,
                () -> service.getDashboard(TODAY, TODAY.minusDays(1), null)).getErrorCode());
        assertEquals(ErrorCode.ERR_DASHBOARD_INVALID_RANGE, assertThrows(AppException.class,
                () -> service.getDashboard(TODAY.minusDays(400), TODAY, null)).getErrorCode());
    }

    @Test
    @DisplayName("top bị chặn trong 1–20")
    void topLimit() {
        service.getDashboard(TODAY, TODAY, 100);
        verify(bookingStatisticsService).topServices(any(), any(), eq(20));
    }
}
