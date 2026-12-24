package com.example.house_moving_service.modules.payment.dto.response;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Tổng đã thu của một đơn (P-09), chỉ tính phiếu SUCCESS. netCollected = depositPaid + finalPaid − refunded. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingCollectionResponse {

    private Integer bookingId;

    private String bookingCode;

    private BookingStatus bookingStatus;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal depositPaid;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal finalPaid;

    /** depositPaid + finalPaid. */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal totalPaid;

    /** Đã hoàn cho khách (phiếu REFUND SUCCESS). */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal refunded;

    /** Bồi thường khiếu nại đã chuyển, tính riêng với tiền hoàn. */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal compensated;

    /** totalPaid − refunded. */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigDecimal netCollected;
}
