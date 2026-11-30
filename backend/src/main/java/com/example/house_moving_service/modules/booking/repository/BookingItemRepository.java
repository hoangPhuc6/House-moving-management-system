package com.example.house_moving_service.modules.booking.repository;

import com.example.house_moving_service.modules.booking.entity.BookingItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Truy cập bảng booking_items.
 *
 * @deprecated Schema mới bỏ bảng booking_items: đồ đạc ghi khi khảo sát (survey_items). Phần đặt đơn không
 * còn đọc / ghi; còn giữ vì phần báo giá (quotation_items.booking_item_id) và khảo sát đang dùng, xóa khi
 * các phần đó chuyển sang survey_items.
 */
@Deprecated
public interface BookingItemRepository extends JpaRepository<BookingItem, Integer> {

    List<BookingItem> findAllByBookingId(Integer bookingId);
}
