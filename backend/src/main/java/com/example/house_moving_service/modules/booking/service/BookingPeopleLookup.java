package com.example.house_moving_service.modules.booking.service;

import com.example.house_moving_service.modules.booking.entity.BookingAuditLog;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Tên người gắn với đơn, đọc thẳng users.full_name bằng SQL để không phụ thuộc entity tài khoản (phần tài khoản còn
 * đổi schema): tên chủ tài khoản đặt đơn và tên người thao tác trong nhật ký. Khác người liên hệ của đơn
 * (bookings.contact_name / contact_phone).
 */
@Component
@RequiredArgsConstructor
public class BookingPeopleLookup {

    private final BookingRepository bookingRepository;

    /** Tên chủ tài khoản đặt đơn (bookings.customer_id → customers.user_id → users.full_name); không có → null. */
    public String customerAccountName(Integer bookingId) {
        return bookingId == null ? null : bookingRepository.findCustomerAccountName(bookingId).orElse(null);
    }

    /** Tên các tài khoản đã thao tác trên đơn, theo users.id; một câu truy vấn cho cả danh sách. */
    public Map<Long, String> actorNames(Collection<BookingAuditLog> entries) {
        Set<Long> ids = new LinkedHashSet<>();
        if (entries != null) {
            entries.stream()
                    .map(BookingAuditLog::getActorUser)
                    .filter(Objects::nonNull)
                    .forEach(user -> ids.add(user.getId()));
        }
        Map<Long, String> names = new HashMap<>();
        if (!ids.isEmpty()) {
            bookingRepository.findUserNames(ids).forEach(row -> names.put(row.getId(), row.getFullName()));
        }
        return names;
    }
}
