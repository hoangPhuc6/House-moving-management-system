package com.example.house_moving_service.modules.claim.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Điều phối đề xuất số tiền đền (0 = công nhận khiếu nại nhưng không đền tiền) kèm căn cứ, chuyển Admin duyệt. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProposeClaimRequest {

    @NotNull(message = "Số tiền đền không được để trống")
    @DecimalMin(value = "0", message = "Số tiền đền không được âm")
    @Digits(integer = 10, fraction = 2, message = "Số tiền đền tối đa 10 chữ số phần nguyên, 2 chữ số thập phân")
    private BigDecimal agreedAmount;

    @NotBlank(message = "Căn cứ đề xuất không được để trống")
    @Size(max = 5000, message = "Căn cứ đề xuất tối đa 5000 ký tự")
    private String handlingNote;
}
