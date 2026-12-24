package com.example.house_moving_service.modules.payroll.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.YearMonth;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GeneratePayrollRequest {

    @NotNull(message = "Chọn tháng cần lập bảng lương")
    private YearMonth month;
}
