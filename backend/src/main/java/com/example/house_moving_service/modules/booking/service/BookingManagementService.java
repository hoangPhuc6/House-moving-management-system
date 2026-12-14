package com.example.house_moving_service.modules.booking.service;

import com.example.house_moving_service.modules.booking.dto.request.BookingManagementFilterRequest;
import com.example.house_moving_service.modules.booking.dto.request.ManagementCancelBookingRequest;
import com.example.house_moving_service.modules.booking.dto.request.ReviewBookingRequest;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingDetailResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSummaryResponse;
import org.springframework.data.domain.Pageable;

public interface BookingManagementService {

    /**
     * Xem chi tiết bất kỳ đơn hàng nào trong hệ thống (dành cho Admin & Dispatcher, không check IDOR).
     */
    BookingDetailResponse getBookingDetailByManagement(Integer bookingId);

    /**
     * Tìm kiếm và lọc danh sách đơn hàng toàn hệ thống theo nhiều tiêu chí động.
     */
    PageResponse<BookingSummaryResponse> searchAllBookings(BookingManagementFilterRequest filter, Pageable pageable);

    /**
     * Điều phối / Admin hủy đơn, được hủy tới hết IN_TRANSIT. Loại hủy (cancel_mode) suy từ nguyên nhân và việc đã cọc:
     * chưa cọc → trống; theo yêu cầu khách → như khách tự hủy; khách khai sai → REFUND_PARTIAL; công ty hủy → REFUND_FULL.
     * Khách khai sai (CUSTOMER_FAULT) chỉ khi lần khảo sát đã chốt là PHOTO / VIDEO_CALL (khách tự khai); khảo sát
     * ON_SITE hoặc đơn không có khảo sát đã chốt (thuê xe) → ERR_BOOKING_CUSTOMER_FAULT_NOT_ALLOWED.
     */
    BookingDetailResponse cancelBookingByManagement(Integer bookingId, ManagementCancelBookingRequest request, Long staffUserId);

    /**
     * Điều phối duyệt / từ chối đơn chỉ thuê xe đang PENDING_REVIEW.
     * Duyệt → SURVEYED_PENDING_CONFIRM (hệ thống lập báo giá gửi khách); từ chối → CANCELLED kèm lý do (bắt buộc).
     */
    BookingDetailResponse reviewTruckOnlyBooking(Integer bookingId, ReviewBookingRequest request, Long staffUserId);
}

