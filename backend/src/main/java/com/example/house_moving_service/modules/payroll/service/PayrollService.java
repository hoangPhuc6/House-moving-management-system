package com.example.house_moving_service.modules.payroll.service;

import com.example.house_moving_service.modules.payroll.dto.request.AddAdjustmentRequest;
import com.example.house_moving_service.modules.payroll.dto.request.UpdatePayrollTripRequest;
import com.example.house_moving_service.modules.payroll.dto.request.UpdateUnpaidDaysRequest;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollDetailResponse;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollMonthResponse;

import java.time.YearMonth;

/** Bảng lương tháng, phía Admin. */
public interface PayrollService {

    PayrollMonthResponse getMonth(YearMonth month);

    /** Lập bảng lương cho mọi nhân viên có mức lương; bảng nháp đã có thì tính lại, bảng đã duyệt / đã trả giữ nguyên. */
    PayrollMonthResponse generate(YearMonth month, Long actorUserId);

    PayrollDetailResponse getDetail(Integer payrollId);

    PayrollDetailResponse updateUnpaidDays(Integer payrollId, UpdateUnpaidDaysRequest request);

    PayrollDetailResponse updateTrip(Integer payrollId, Integer tripId, UpdatePayrollTripRequest request);

    PayrollDetailResponse addAdjustment(Integer payrollId, AddAdjustmentRequest request, Long actorUserId);

    PayrollDetailResponse removeAdjustment(Integer payrollId, Integer adjustmentId);

    /** DRAFT → APPROVED: khóa số. Chỉ khi tháng đã hết và số liệu còn khớp với các chuyến. */
    PayrollDetailResponse approve(Integer payrollId, Long actorUserId);

    /** APPROVED → DRAFT để sửa; đã trả thì không mở lại được. */
    PayrollDetailResponse reopen(Integer payrollId, Long actorUserId);

    /** APPROVED → PAID. */
    PayrollDetailResponse markPaid(Integer payrollId, Long actorUserId);
}
