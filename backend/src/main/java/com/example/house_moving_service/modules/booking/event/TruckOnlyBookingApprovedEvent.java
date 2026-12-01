package com.example.house_moving_service.modules.booking.event;

import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.TruckOnlyOrder;

/**
 * Phát ra trong transaction Điều phối duyệt đơn thuê xe, sau khi đơn đã chuyển SURVEYED_PENDING_CONFIRM. Phần báo giá
 * lắng nghe để lập báo giá hệ thống (TruckOnlyApprovedQuotationListener) mà booking không phải phụ thuộc ngược vào
 * module báo giá. Chạy chung transaction nên lỗi tính giá làm thao tác duyệt rollback.
 *
 * @param order dữ liệu đơn lúc đặt (xe, số người, giờ thuê, lầu, vật tư mua kèm) để giá khớp giá khách đã xem
 * @param route km đã ghi ở booking_routes
 */
public record TruckOnlyBookingApprovedEvent(Integer bookingId, Long actorUserId, TruckOnlyOrder order,
                                            RouteDistances route) {
}
