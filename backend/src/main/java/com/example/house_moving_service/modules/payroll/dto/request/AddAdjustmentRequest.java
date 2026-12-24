package com.example.house_moving_service.modules.payroll.dto.request;

import com.example.house_moving_service.modules.payroll.enums.AdjustmentType;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AddAdjustmentRequest {

    @NotNull(message = "Chọn loại khoản cộng / trừ")
    private AdjustmentType type;

    @NotNull(message = "Nhập số tiền")
    @Positive(message = "Số tiền phải lớn hơn 0")
    @Digits(integer = 9, fraction = 0, message = "Số tiền là số nguyên, tối đa 9 chữ số")
    private BigDecimal amount;

    @NotBlank(message = "Ghi lý do")
    @Size(max = 500, message = "Lý do tối đa 500 ký tự")
    private String reason;
}
