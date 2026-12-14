package com.example.house_moving_service.modules.booking.dto.response;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class BookingSummaryResponse {

    private Integer id;
    private String bookingCode;
    private ServiceMode serviceMode;
    private BookingStatus status;

    // Giá đã chốt; null = chưa chốt
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal finalAmount;

    /**
     * Đơn chỉ thuê xe: số giờ thuê của cả đơn (xe và đội bốc vác dùng chung khoảng giờ này), tính từ lúc bắt đầu bốc ở
     * điểm đi tới lúc dỡ xong ở điểm đến, gồm cả thời gian xe chạy. Tiền xe tính theo km, không theo giờ; tiền nhân công
     * tính theo giờ. Làm lố thì quyết toán theo giờ thực tế, xong sớm vẫn tính đủ giờ thuê. Đơn trọn gói để trống.
     */
    private BigDecimal rentalHours;

    // Người liên hệ của đơn (có thể khác chủ tài khoản đặt đơn)
    private String contactName;
    private String contactPhone;

    private String pickupAddress;
    private String dropoffAddress;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime desiredStartAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;
}

