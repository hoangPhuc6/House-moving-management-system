package com.example.house_moving_service.modules.quotation.scheduler;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.quotation.repository.QuotationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuotationExpiryJobTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDateTime NOW = LocalDateTime.of(2030, 3, 1, 9, 0);

    @Mock private QuotationRepository quotationRepository;
    @Mock private QuotationExpiryProcessor processor;

    @Test
    @DisplayName("Mỗi đơn xử lý riêng: lỗi ở 1 đơn không chặn các đơn sau; mốc giờ lấy từ Clock")
    void oneBookingFails_OthersStillProcessed() {
        QuotationExpiryJob job = new QuotationExpiryJob(quotationRepository, processor,
                Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE));
        when(quotationRepository.findBookingIdsWithOverdueQuotations(NOW, QuotationStatus.SENT,
                EnumSet.of(QuotationStatus.ACCEPTED, QuotationStatus.REJECTED), BookingStatus.SURVEYED_PENDING_CONFIRM))
                .thenReturn(List.of(1, 2, 3));
        when(processor.expireBooking(2, NOW)).thenThrow(new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, 2));

        job.expireOverdueQuotations();

        verify(processor).expireBooking(1, NOW);
        verify(processor).expireBooking(2, NOW);
        verify(processor).expireBooking(3, NOW);
    }
}
