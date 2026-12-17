package com.example.house_moving_service.modules.quotation.dto.response;

import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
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
public class QuotationItemResponse {

    private Integer id;
    private QuoteItemCategory category;
    private Integer vehicleTypeId;
    private Integer serviceId;
    private String itemName;
    private String unit;
    private BigDecimal quantity;
    private BigDecimal unitPrice;
    private BigDecimal lineAmount;
    private Boolean isOffCatalog;
    private String note;
}
