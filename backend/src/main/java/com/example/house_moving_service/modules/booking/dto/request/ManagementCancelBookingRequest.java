package com.example.house_moving_service.modules.booking.dto.request;

import com.example.house_moving_service.modules.booking.enums.CancelCause;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Điều phối / Admin hủy đơn: lý do và nguyên nhân (để hệ thống suy ra loại hủy). */
@Getter
@Setter
@NoArgsConstructor
// private: chỉ cho @Builder. Để public thì Jackson tạo object bằng constructor này, trường bị thiếu mất giá trị mặc định
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class ManagementCancelBookingRequest {

    @NotBlank(message = "Vui lòng nhập lý do hủy đơn")
    @Size(max = 500, message = "Lý do hủy đơn không được vượt quá 500 ký tự")
    private String reason;

    // Không gửi thì coi là hủy theo yêu cầu khách
    @Builder.Default
    private CancelCause cause = CancelCause.CUSTOMER_REQUEST;
}
