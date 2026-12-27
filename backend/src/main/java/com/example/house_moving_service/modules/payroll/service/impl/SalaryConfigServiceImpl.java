package com.example.house_moving_service.modules.payroll.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.dto.response.StaffRosterEntry;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.identity.service.StaffRosterService;
import com.example.house_moving_service.modules.payroll.dto.request.SaveSalaryConfigRequest;
import com.example.house_moving_service.modules.payroll.dto.response.SalaryConfigResponse;
import com.example.house_moving_service.modules.payroll.dto.response.StaffSalaryResponse;
import com.example.house_moving_service.modules.payroll.entity.Payroll;
import com.example.house_moving_service.modules.payroll.entity.StaffSalaryConfig;
import com.example.house_moving_service.modules.payroll.enums.PayrollStatus;
import com.example.house_moving_service.modules.payroll.mapper.PayrollMapper;
import com.example.house_moving_service.modules.payroll.repository.PayrollRepository;
import com.example.house_moving_service.modules.payroll.repository.StaffSalaryConfigRepository;
import com.example.house_moving_service.modules.payroll.service.SalaryConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class SalaryConfigServiceImpl implements SalaryConfigService {

    private final StaffSalaryConfigRepository salaryConfigRepository;
    private final PayrollRepository payrollRepository;
    private final StaffRosterService staffRosterService;
    private final PayrollBuilder payrollBuilder;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<StaffSalaryResponse> findAll() {
        LocalDate thisMonth = YearMonth.now(clock).atDay(1);
        Map<Long, List<StaffSalaryConfig>> byStaff = salaryConfigRepository.findAllByOrderByEffectiveMonthDesc().stream()
                .collect(Collectors.groupingBy(c -> c.getStaff().getId()));
        return staffRosterService.findAll().stream()
                .filter(s -> s.active() || byStaff.containsKey(s.staffId()))
                .map(s -> {
                    List<StaffSalaryConfig> configs = byStaff.getOrDefault(s.staffId(), List.of());
                    SalaryConfigResponse current = configs.stream()
                            .filter(c -> !c.getEffectiveMonth().isAfter(thisMonth)).findFirst()
                            .map(PayrollMapper::toConfig).orElse(null);
                    return new StaffSalaryResponse(s.staffId(), s.staffCode(), s.fullName(), s.active(), s.role(), current,
                            configs.stream().map(PayrollMapper::toConfig).toList());
                })
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SalaryConfigResponse save(Long staffId, SaveSalaryConfigRequest request, Long actorUserId) {
        StaffRosterEntry staff = staffRosterService.findById(staffId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PAYROLL_INVALID, "không có nhân viên với ID " + staffId));
        payrollRepository.lockPayrolls();
        LocalDate month = request.getEffectiveMonth().atDay(1);
        payrollRepository.findFirstByStaffIdAndStatusNotAndPeriodMonthGreaterThanEqualOrderByPeriodMonthDesc(
                staffId, PayrollStatus.DRAFT, month).ifPresent(p -> {
                    LocalDate locked = p.getPeriodMonth();
                    throw new AppException(ErrorCode.ERR_SALARY_CONFIG_LOCKED,
                            locked.getMonthValue() + "/" + locked.getYear());
                });

        StaffSalaryConfig config = salaryConfigRepository.findByStaffIdAndEffectiveMonth(staffId, month)
                .orElseGet(() -> StaffSalaryConfig.builder().staff(staffRosterService.getReference(staffId))
                        .effectiveMonth(month).build());
        config.setBaseSalary(request.getBaseSalary());
        // Điều phối hưởng lương tháng cố định, không đi chuyến nên không có tiền công giờ và phụ cấp lái xe
        boolean monthlyOnly = staff.role() == RoleCode.COORDINATOR;
        config.setIncludedTripPay(monthlyOnly ? BigDecimal.ZERO : request.getIncludedTripPay());
        config.setHourlyRate(monthlyOnly ? BigDecimal.ZERO : request.getHourlyRate());
        config.setDriverTripAllowance(monthlyOnly ? BigDecimal.ZERO : request.getDriverTripAllowance());
        config.setCreatedBy(actorUserId);
        config = salaryConfigRepository.saveAndFlush(config);
        rebuildDrafts(staff, month);
        log.info("Admin user id: {} set salary of staff id: {} from {}", actorUserId, staffId, request.getEffectiveMonth());
        return PayrollMapper.toConfig(config);
    }

    private void rebuildDrafts(StaffRosterEntry staff, LocalDate fromMonth) {
        for (Payroll payroll : payrollRepository.findAllByStaffIdAndStatusAndPeriodMonthGreaterThanEqual(
                staff.staffId(), PayrollStatus.DRAFT, fromMonth)) {
            StaffSalaryConfig config = salaryConfigRepository
                    .findFirstByStaffIdAndEffectiveMonthLessThanEqualOrderByEffectiveMonthDesc(
                            staff.staffId(), payroll.getPeriodMonth()).orElseThrow();
            payrollBuilder.rebuild(payroll, config, staff.hireDate(),
                    payrollBuilder.workOf(YearMonth.from(payroll.getPeriodMonth()))
                            .getOrDefault(staff.staffId(), List.of()));
        }
    }
}
