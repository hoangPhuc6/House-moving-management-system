package com.example.house_moving_service.modules.booking.dto.request;

import com.example.house_moving_service.modules.booking.enums.ReviewDecision;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Điều phối duyệt / từ chối đơn chỉ thuê xe. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReviewBookingRequest {

    @NotNull(message = "Phải chọn duyệt hoặc từ chối")
    private ReviewDecision decision;

    // Bắt buộc khi từ chối (khách xem được); khi duyệt là ghi chú thêm, không bắt buộc
    @Size(max = 500, message = "Lý do không được vượt quá 500 ký tự")
    private String reason;
}
