package com.example.house_moving_service.modules.payroll.service;

import com.example.house_moving_service.modules.payroll.dto.response.PayrollDetailResponse;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollSummaryResponse;

import java.util.List;

/** Phiếu lương phía nhân viên: chỉ của chính mình, không gồm bảng còn nháp. */
public interface PayslipService {

    List<PayrollSummaryResponse> getMine(Long userId);

    PayrollDetailResponse getMyDetail(Integer payrollId, Long userId);
}
