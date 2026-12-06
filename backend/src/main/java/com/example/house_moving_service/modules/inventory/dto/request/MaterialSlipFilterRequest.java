package com.example.house_moving_service.modules.inventory.dto.request;

import com.example.house_moving_service.modules.inventory.enums.MaterialSlipStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Lọc danh sách phiếu vật tư; bỏ trống thì không lọc. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MaterialSlipFilterRequest {

    private MaterialSlipStatus status;

    private Integer bookingId;
}
