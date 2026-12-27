package com.example.house_moving_service.modules.payroll.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.dto.response.StaffRosterEntry;
import com.example.house_moving_service.modules.identity.service.StaffLookupService;
import com.example.house_moving_service.modules.identity.service.StaffRosterService;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollDetailResponse;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollSummaryResponse;
import com.example.house_moving_service.modules.payroll.entity.Payroll;
import com.example.house_moving_service.modules.payroll.entity.StaffSalaryConfig;
import com.example.house_moving_service.modules.payroll.enums.PayrollStatus;
import com.example.house_moving_service.modules.payroll.mapper.PayrollMapper;
import com.example.house_moving_service.modules.payroll.repository.PayrollRepository;
import com.example.house_moving_service.modules.payroll.repository.StaffSalaryConfigRepository;
import com.example.house_moving_service.modules.payroll.service.PayslipService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PayslipServiceImpl implements PayslipService {

    private final PayrollRepository payrollRepository;
    private final StaffSalaryConfigRepository salaryConfigRepository;
    private final StaffLookupService staffLookupService;
    private final StaffRosterService staffRosterService;
    private final PayrollBuilder payrollBuilder;
    private final Clock clock;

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

    @Override
    @Transactional(readOnly = true)
    public Optional<PayrollDetailResponse> estimateMine(Long userId) {
        YearMonth month = YearMonth.now(clock);
        return staffLookupService.findStaffId(userId).flatMap(staffRosterService::findById)
                .filter(StaffRosterEntry::active)
                .flatMap(staff -> salaryConfigRepository
                        .findFirstByStaffIdAndEffectiveMonthLessThanEqualOrderByEffectiveMonthDesc(staff.staffId(), month.atDay(1))
                        .map(config -> estimate(staff, config, month)));
    }

    private PayrollDetailResponse estimate(StaffRosterEntry staff, StaffSalaryConfig config, YearMonth month) {
        Payroll draft = Payroll.builder().staff(staffRosterService.getReference(staff.staffId()))
                .periodMonth(month.atDay(1)).build();
        payrollBuilder.rebuild(draft, config, staff.hireDate(),
                payrollBuilder.workOf(month).getOrDefault(staff.staffId(), List.of()));
        return PayrollMapper.toDetail(draft, List.of());
    }
}
