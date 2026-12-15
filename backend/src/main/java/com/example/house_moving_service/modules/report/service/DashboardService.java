package com.example.house_moving_service.modules.report.service;

import com.example.house_moving_service.modules.report.dto.response.DashboardResponse;

import java.time.LocalDate;

/** Tổng hợp số liệu từ các module (chỉ qua service tra cứu của chúng) cho dashboard Admin. */
public interface DashboardService {

    /**
     * from / to null → 30 ngày gần nhất tính tới hôm nay. to trước from, hoặc khoảng dài quá 366 ngày →
     * ERR_DASHBOARD_INVALID_RANGE. topLimit mặc định 5, tối đa 20.
     */
    DashboardResponse getDashboard(LocalDate from, LocalDate to, Integer topLimit);
}
