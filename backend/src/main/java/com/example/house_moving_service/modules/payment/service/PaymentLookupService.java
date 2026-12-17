package com.example.house_moving_service.modules.payment.service;

import com.example.house_moving_service.modules.payment.dto.response.BookingCollection;

import java.util.Collection;
import java.util.Map;

/**
 * Tra cứu tiền đã thu cho module khác (M11 khiếu nại: trần đền bù, hoàn tiền), tách khỏi các service API của payment.
 * Chỉ tính phiếu SUCCESS. Không kiểm đơn có tồn tại: đơn không có phiếu nào trả số 0.
 */
public interface PaymentLookupService {

    /** Đã thu của một đơn; bookingId null thì ném ERR_INVALID_INPUT. */
    BookingCollection getCollection(Integer bookingId);

    /** Đã thu của nhiều đơn trong một truy vấn; mỗi id đầu vào (khác null) đều có một mục trong kết quả. */
    Map<Integer, BookingCollection> getCollections(Collection<Integer> bookingIds);
}
