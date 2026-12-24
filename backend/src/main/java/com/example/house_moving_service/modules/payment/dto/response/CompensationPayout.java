package com.example.house_moving_service.modules.payment.dto.response;

import com.example.house_moving_service.modules.payment.enums.PaymentStatus;

import java.time.LocalDateTime;

/**
 * Tình trạng phiếu chi bồi thường của một khiếu nại.
 *
 * @param status PENDING = chờ chuyển, SUCCESS = đã chuyển, FAILED = Admin hủy phiếu
 * @param paidAt lúc xác nhận đã chuyển
 */
public record CompensationPayout(PaymentStatus status, LocalDateTime paidAt) {
}
