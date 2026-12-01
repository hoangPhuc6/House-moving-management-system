package com.example.house_moving_service.modules.quotation.scheduler;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.quotation.repository.QuotationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Định kỳ hết hạn báo giá quá valid_until: bản SENT, và bản ACCEPTED mà khách chưa cọc. Đơn chưa cọc không còn bản
 * SENT / ACCEPTED nào và bản mới nhất đã quá hạn (kể cả bản khách đã từ chối mà chưa lập lại) thì chuyển EXPIRED
 * (BookingWorkflowService.expire).
 *
 * <p>Mỗi đơn một transaction nhỏ ({@link QuotationExpiryProcessor}): lỗi 1 đơn không kéo cả lượt. Chạy nhiều instance
 * vẫn an toàn vì mỗi đơn được khóa dòng rồi mới kiểm lại; chạy lại nhiều lần kết quả như một lần.
 * Bản lập sau khi đã cọc (phát sinh, quyết toán) có valid_until = null nên job không đụng.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class QuotationExpiryJob {

    /** Với đơn chờ cọc, bản ACCEPTED hoặc REJECTED quá hạn cũng làm đơn cần xét hết hạn. */
    static final Set<QuotationStatus> PENDING_DEPOSIT_STATUSES =
            EnumSet.of(QuotationStatus.ACCEPTED, QuotationStatus.REJECTED);

    private final QuotationRepository quotationRepository;
    private final QuotationExpiryProcessor processor;
    private final Clock clock;

    @Scheduled(cron = "${app.pricing.quote-expiry-cron:0 */10 * * * *}")
    public void expireOverdueQuotations() {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Integer> bookingIds = quotationRepository.findBookingIdsWithOverdueQuotations(now, QuotationStatus.SENT,
                PENDING_DEPOSIT_STATUSES, BookingStatus.SURVEYED_PENDING_CONFIRM);
        int expiredBookings = 0;
        for (Integer bookingId : bookingIds) {
            try {
                if (processor.expireBooking(bookingId, now)) {
                    expiredBookings++;
                }
            } catch (RuntimeException ex) {
                log.warn("Failed to expire quotations of booking id: {}, will retry next run", bookingId, ex);
            }
        }
        if (!bookingIds.isEmpty()) {
            log.info("Quotation expiry run: {} booking(s) with overdue quotations, {} booking(s) expired",
                    bookingIds.size(), expiredBookings);
        }
    }
}
