package com.example.house_moving_service.modules.quotation.scheduler;

import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.quotation.entity.Quotation;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.quotation.repository.QuotationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Hết hạn báo giá của một đơn trong một transaction riêng (job gọi lần lượt từng đơn). */
@Component
@Slf4j
@RequiredArgsConstructor
public class QuotationExpiryProcessor {

    private static final Set<QuotationStatus> OPEN_STATUSES = EnumSet.of(QuotationStatus.SENT, QuotationStatus.ACCEPTED);

    private final QuotationRepository quotationRepository;
    private final BookingWorkflowService bookingWorkflowService;

    /**
     * Khóa đơn, hết hạn bản SENT quá hạn; bản ACCEPTED quá hạn chỉ hết hạn khi đơn còn chờ cọc (SURVEYED_PENDING_CONFIRM).
     * Đơn chờ cọc chuyển EXPIRED khi không còn bản SENT / ACCEPTED nào và bản mới nhất đã quá valid_until. Quy tắc này
     * gồm cả trường hợp khách từ chối mà nhân viên không lập lại: bản REJECTED giữ nguyên trạng thái (lịch sử), đơn vẫn
     * hết hạn khi quá hạn của bản đó.
     *
     * @return true nếu đơn vừa chuyển EXPIRED
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public boolean expireBooking(Integer bookingId, LocalDateTime now) {
        BookingSnapshot snapshot = bookingWorkflowService.lockForUpdate(bookingId);
        boolean pendingDeposit = snapshot.status() == BookingStatus.SURVEYED_PENDING_CONFIRM;

        // Đơn đã cọc: bản ACCEPTED vẫn là báo giá có hiệu lực, không hết hạn
        Set<QuotationStatus> expirable = pendingDeposit ? OPEN_STATUSES : EnumSet.of(QuotationStatus.SENT);
        List<Quotation> overdue = quotationRepository.findOverdue(bookingId, expirable, now);
        if (!overdue.isEmpty()) {
            overdue.forEach(q -> q.setStatus(QuotationStatus.EXPIRED));
            quotationRepository.saveAll(overdue);
            log.info("Expired {} overdue quotation(s) of booking id: {}", overdue.size(), bookingId);
        }

        // Còn bản đang mở (ví dụ khách đã chấp nhận bản cũ, bản mới vẫn còn hạn) thì đơn chưa hết hạn
        if (!pendingDeposit || quotationRepository.existsByBookingIdAndStatusIn(bookingId, OPEN_STATUSES)) {
            return false;
        }
        Quotation latest = quotationRepository.findTopByBookingIdOrderByVersionDesc(bookingId).orElse(null);
        if (latest == null || latest.getValidUntil() == null || !latest.getValidUntil().isBefore(now)) {
            return false;
        }
        return bookingWorkflowService.expire(bookingId, "Quá hạn báo giá phiên bản " + latest.getVersion());
    }
}
