package com.example.house_moving_service.modules.payroll.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollDetailResponse;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollSummaryResponse;
import com.example.house_moving_service.modules.payroll.enums.PayrollStatus;
import com.example.house_moving_service.modules.payroll.mapper.PayrollMapper;
import com.example.house_moving_service.modules.payroll.repository.PayrollRepository;
import com.example.house_moving_service.modules.payroll.service.PayslipService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PayslipServiceImpl implements PayslipService {

    private final PayrollRepository payrollRepository;

    @Override
    @Transactional(readOnly = true)
    public List<PayrollSummaryResponse> getMine(Long userId) {
        return payrollRepository.findAllByStaffUserIdAndStatusNotOrderByPeriodMonthDesc(userId, PayrollStatus.DRAFT)
                .stream().map(PayrollMapper::toSummary).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PayrollDetailResponse getMyDetail(Integer payrollId, Long userId) {
        // Của người khác hoặc còn nháp đều báo không tìm thấy, để không lộ bảng lương có tồn tại
        return payrollRepository.findByIdAndStaffUserIdAndStatusNot(payrollId, userId, PayrollStatus.DRAFT)
                .map(p -> PayrollMapper.toDetail(p, List.of()))
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PAYROLL_NOT_FOUND, payrollId));
    }
}
