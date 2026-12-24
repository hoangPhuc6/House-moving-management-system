package com.example.house_moving_service.modules.payment.dto.response;

/** Tài khoản nhận tiền hoàn của khách. */
public record RefundPayeeResponse(String bank, String accountNumber, String accountName) {
}
