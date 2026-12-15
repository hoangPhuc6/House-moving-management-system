package com.example.house_moving_service.modules.payment.service;

import com.example.house_moving_service.modules.payment.dto.response.ReceivableSummary;
import com.example.house_moving_service.modules.payment.dto.response.RevenueSummary;

import java.time.LocalDate;

/** Số liệu thanh toán chỉ đọc cho dashboard (M11). */
public interface PaymentStatisticsService {

    /** Doanh thu theo ngày trong [from, to] (tính cả hai đầu). */
    RevenueSummary summarizeRevenue(LocalDate from, LocalDate to);

    /** Công nợ tại thời điểm gọi. */
    ReceivableSummary summarizeReceivables();
}
