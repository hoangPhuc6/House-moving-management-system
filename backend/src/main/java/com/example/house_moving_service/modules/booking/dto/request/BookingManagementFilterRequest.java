package com.example.house_moving_service.modules.booking.dto.request;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingManagementFilterRequest {

    private BookingStatus status;

    // Gói: trọn gói / chỉ thuê xe
    private ServiceMode serviceMode;

    // Mã đơn, tìm gần đúng, không phân biệt hoa thường
    private String bookingCode;

    // SĐT người liên hệ của đơn (bookings.contact_phone), không phải SĐT chủ tài khoản; tìm gần đúng
    private String customerPhone;

    // Tên người liên hệ của đơn (bookings.contact_name), không phải tên chủ tài khoản; tìm gần đúng
    private String customerName;

    // Khoảng ngày tạo đơn
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime fromDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime toDate;

    // Khoảng giờ đi (desired_start_at), ví dụ các đơn chạy ngày mai
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime startFrom;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime startTo;
}

