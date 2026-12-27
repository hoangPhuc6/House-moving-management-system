package com.example.house_moving_service.modules.payroll.service;

import com.example.house_moving_service.modules.payroll.dto.response.PayrollDetailResponse;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollSummaryResponse;

import java.util.List;
import java.util.Optional;

/** Phiếu lương phía nhân viên: chỉ của chính mình, không gồm bảng còn nháp. */
public interface PayslipService {

    List<PayrollSummaryResponse> getMine(Long userId);

    PayrollDetailResponse getMyDetail(Integer payrollId, Long userId);

    /**
     * Tạm tính tháng đang chạy, không lưu: các chuyến đã bàn giao tới hiện tại, lương cơ bản như làm đủ ngày công. Không
     * lấy thưởng, khấu trừ, số sửa tay từ bảng nháp của Admin. Chưa có hồ sơ hoặc mức lương → empty.
     */
    Optional<PayrollDetailResponse> estimateMine(Long userId);
}
