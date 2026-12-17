package com.example.house_moving_service.modules.booking.dto.response;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.enums.CancelMode;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class BookingDetailResponse {

    private Integer id;
    private String bookingCode;
    private Long customerId;
    private String customerName;
    private String contactName;
    private String contactPhone;
    private ServiceMode serviceMode;
    private BookingStatus status;

    // Giá đã chốt (final_amount của báo giá ACCEPTED cuối cùng); null = chưa chốt
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal finalAmount;

    /**
     * Đơn chỉ thuê xe: số giờ thuê của cả đơn (xe và đội bốc vác dùng chung khoảng giờ này), tính từ lúc bắt đầu bốc ở
     * điểm đi tới lúc dỡ xong ở điểm đến, gồm cả thời gian xe chạy. Tiền xe tính theo km, không theo giờ; tiền nhân công
     * tính theo giờ. Làm lố thì quyết toán theo giờ thực tế, xong sớm vẫn tính đủ giờ thuê. Đơn trọn gói để trống.
     */
    private BigDecimal rentalHours;

    private CancelMode cancelMode;
    private String cancelReason;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime cancelledAt;

    private String note;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime desiredStartAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime updatedAt;

    private BookingRouteResponse route;

    @Builder.Default
    private List<BookingServiceResponse> services = new ArrayList<>();

    // Đơn thuê xe: các xe khách chọn
    @Builder.Default
    private List<BookingVehicleResponse> vehicles = new ArrayList<>();

    // Đơn thuê xe vừa đặt: giá tính ngay lúc đặt (không lưu; báo giá chính thức lập khi Điều phối duyệt)
    private PricingResult priceEstimate;

    // Nhật ký đơn (dòng thời gian), theo thứ tự ghi. API của khách chỉ trả các dòng khách nên thấy (xem
    // BookingMapper.toCustomerTimeline); API quản lý trả toàn bộ
    @Builder.Default
    private List<BookingAuditLogResponse> auditLogs = new ArrayList<>();
}

