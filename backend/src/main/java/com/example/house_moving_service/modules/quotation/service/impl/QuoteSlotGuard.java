package com.example.house_moving_service.modules.quotation.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.service.TripCapacityGateway;
import com.example.house_moving_service.modules.quotation.dto.response.TripNeeds;
import com.example.house_moving_service.modules.quotation.entity.Quotation;
import com.example.house_moving_service.modules.quotation.mapper.QuotationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/** Gửi báo giá hay nhận cọc đều là hứa có xe đúng giờ: kiểm khung giờ còn đủ xe và người trước khi hứa. */
@Component
@RequiredArgsConstructor
class QuoteSlotGuard {

    private final TripCapacityGateway tripCapacityGateway;
    private final QuotationMapper quotationMapper;

    /** Người lập báo giá thấy rõ thiếu gì để đổi giờ hoặc đổi xe → 4010. */
    void ensureFree(Integer bookingId, LocalDateTime startAt, TripNeeds needs) {
        List<String> shortages = shortages(bookingId, startAt, needs);
        if (!shortages.isEmpty()) {
            throw new AppException(ErrorCode.ERR_BOOKING_CAPACITY_SHORTAGE, String.join("; ", shortages));
        }
    }

    /** Khung giờ của báo giá này đã bị đơn khác lấy trước trong lúc khách cân nhắc. */
    List<String> shortagesOf(Quotation quotation) {
        return shortages(quotation.getBooking().getId(), quotation.getBooking().getDesiredStartAt(),
                TripNeeds.of(quotationMapper.toEffective(quotation)));
    }

    private List<String> shortages(Integer bookingId, LocalDateTime startAt, TripNeeds needs) {
        // Giờ đã qua thì phần hạn báo giá tự chặn
        if (startAt == null || needs.hours() == null || needs.hours().signum() <= 0) {
            return List.of();
        }
        return tripCapacityGateway.findShortages(startAt, needs.endFrom(startAt), needs.vehicles(), needs.workers(), bookingId);
    }
}
