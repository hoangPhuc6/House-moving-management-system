package com.example.house_moving_service.modules.inventory.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Số trả của một dòng phiếu: chỉ tính hàng còn dùng được, 0 ≤ returned ≤ issued. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MaterialSlipReturnLineRequest {

    @NotNull(message = "Dòng phiếu không được để trống")
    private Integer lineId;

    @NotNull(message = "Số trả không được để trống")
    private Integer returned;
}
