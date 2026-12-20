package com.example.house_moving_service.modules.quotation.dto.response;

import lombok.Builder;

import java.math.BigDecimal;

/** Căn cứ báo giá: km đã làm tròn, bán kính phục vụ lúc lập, số người bốc xếp (chưa tính tài xế), số lầu, số mét hẻm. */
@Builder
public record QuotationBasisResponse(
        BigDecimal distanceKm,
        BigDecimal depotToPickupKm,
        BigDecimal depotToDropoffKm,
        BigDecimal serviceRadiusKm,
        Integer workers,
        Integer floorsFrom,
        Integer floorsTo,
        Integer alleyFromM,
        Integer alleyToM
) {
}
