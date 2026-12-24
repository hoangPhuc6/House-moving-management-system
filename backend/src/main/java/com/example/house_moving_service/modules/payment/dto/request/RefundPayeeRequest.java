package com.example.house_moving_service.modules.payment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Tài khoản ngân hàng khách nhận tiền hoàn. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RefundPayeeRequest {

    @NotBlank(message = "Chọn ngân hàng")
    @Size(max = 100, message = "Tên ngân hàng tối đa 100 ký tự")
    private String bank;

    @NotBlank(message = "Nhập số tài khoản")
    @Pattern(regexp = "^[0-9A-Za-z]{4,30}$", message = "Số tài khoản chỉ gồm chữ và số, 4 đến 30 ký tự")
    private String accountNumber;

    @NotBlank(message = "Nhập tên chủ tài khoản")
    @Size(max = 255, message = "Tên chủ tài khoản tối đa 255 ký tự")
    private String accountName;
}
