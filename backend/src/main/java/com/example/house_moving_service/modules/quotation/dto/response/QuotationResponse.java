package com.example.house_moving_service.modules.quotation.dto.response;

import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuotationResponse {

    private Integer id;
    private Integer bookingId;
    private String bookingCode;
    private Integer version;
    private QuotationStatus status;
    /** Lần khảo sát làm căn cứ; null với đơn thuê xe và bản phát sinh / quyết toán. */
    private Integer surveyId;
    private BigDecimal amount;
    private BigDecimal discountAmount;
    private BigDecimal finalAmount;
    private BigDecimal depositRequired;
    private BigDecimal estimatedHours;
    private QuotationBasisResponse basis;
    private String note;
    /** Hạn chốt và cọc; null = không hết hạn. */
    private LocalDateTime validUntil;
    /** null = hệ thống lập (đơn thuê xe). */
    private Long createdById;
    private String createdByName;
    private LocalDateTime acceptedAt;
    private LocalDateTime createdAt;
    private List<QuotationItemResponse> items;
}
