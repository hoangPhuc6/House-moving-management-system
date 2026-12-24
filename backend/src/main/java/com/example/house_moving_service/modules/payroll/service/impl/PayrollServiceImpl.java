package com.example.house_moving_service.modules.payroll.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.dto.response.StaffRosterEntry;
import com.example.house_moving_service.modules.identity.service.StaffRosterService;
import com.example.house_moving_service.modules.payroll.dto.request.AddAdjustmentRequest;
import com.example.house_moving_service.modules.payroll.dto.request.UpdatePayrollTripRequest;
import com.example.house_moving_service.modules.payroll.dto.request.UpdateUnpaidDaysRequest;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollDetailResponse;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollMonthResponse;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollSummaryResponse;
import com.example.house_moving_service.modules.payroll.entity.Payroll;
import com.example.house_moving_service.modules.payroll.entity.PayrollAdjustment;
import com.example.house_moving_service.modules.payroll.entity.PayrollTrip;
import com.example.house_moving_service.modules.payroll.entity.StaffSalaryConfig;
import com.example.house_moving_service.modules.payroll.enums.PayrollStatus;
import com.example.house_moving_service.modules.payroll.helper.PayrollCalculator;
import com.example.house_moving_service.modules.payroll.mapper.PayrollMapper;
import com.example.house_moving_service.modules.payroll.repository.PayrollRepository;
import com.example.house_moving_service.modules.payroll.repository.StaffSalaryConfigRepository;
import com.example.house_moving_service.modules.payroll.service.PayrollService;
import com.example.house_moving_service.modules.pricing.engine.NoteFormat;
import com.example.house_moving_service.modules.scheduling.dto.TripWork;
import com.example.house_moving_service.modules.scheduling.service.StaffWorkLookupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PayrollServiceImpl implements PayrollService {

    private final PayrollRepository payrollRepository;
    private final StaffSalaryConfigRepository salaryConfigRepository;
    private final StaffRosterService staffRosterService;
    private final StaffWorkLookupService staffWorkLookupService;
    private final PayrollBuilder payrollBuilder;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PayrollMonthResponse getMonth(YearMonth month) {
        return monthView(month);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PayrollMonthResponse generate(YearMonth month, Long actorUserId) {
        if (month.isAfter(YearMonth.now(clock))) {
            throw new AppException(ErrorCode.ERR_PAYROLL_INVALID, "chưa tới tháng " + label(month));
        }
        payrollRepository.lockPayrolls();
        Map<Long, List<TripWork>> work = payrollBuilder.workOf(month);
        Map<Long, Payroll> existing = payrollRepository.findAllByPeriodMonthOrderByStaffStaffCodeAsc(month.atDay(1))
                .stream().collect(Collectors.toMap(p -> p.getStaff().getId(), Function.identity()));
        int count = 0;
        for (StaffRosterEntry staff : staffRosterService.findAll()) {
            Payroll payroll = existing.get(staff.staffId());
            List<TripWork> staffWork = work.getOrDefault(staff.staffId(), List.of());
            if (payroll == null ? !shouldPay(staff, month, staffWork) : payroll.getStatus() != PayrollStatus.DRAFT) {
                continue;
            }
            Optional<StaffSalaryConfig> config = configOf(staff.staffId(), month);
            if (config.isEmpty()) {
                continue;
            }
            if (payroll == null) {
                payroll = Payroll.builder().staff(staffRosterService.getReference(staff.staffId()))
                        .periodMonth(month.atDay(1)).build();
            }
            payrollBuilder.rebuild(payroll, config.get(), staff.hireDate(), staffWork);
            payrollRepository.save(payroll);
            count++;
        }
        payrollRepository.flush();
        log.info("Admin user id: {} generated {} payroll drafts for {}", actorUserId, count, month);
        return monthView(month);
    }

    @Override
    @Transactional(readOnly = true)
    public PayrollDetailResponse getDetail(Integer payrollId) {
        return detail(find(payrollId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PayrollDetailResponse updateUnpaidDays(Integer payrollId, UpdateUnpaidDaysRequest request) {
        Payroll payroll = lockDraft(payrollId);
        int maxDays = payroll.getStandardDays() - payroll.getPreHireDays();
        if (request.getUnpaidDays().compareTo(BigDecimal.valueOf(maxDays)) > 0) {
            throw new AppException(ErrorCode.ERR_PAYROLL_INVALID, "tháng này chỉ có " + maxDays + " ngày công");
        }
        payroll.setUnpaidDays(request.getUnpaidDays());
        return recalculated(payroll);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PayrollDetailResponse updateTrip(Integer payrollId, Integer tripId, UpdatePayrollTripRequest request) {
        Payroll payroll = lockDraft(payrollId);
        PayrollTrip trip = payroll.getTrips().stream().filter(t -> t.getId().equals(tripId)).findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PAYROLL_INVALID, "chuyến không thuộc bảng lương này"));
        trip.setHours(request.getHours());
        trip.setDriverAllowance(request.getDriverAllowance());
        trip.setNote(request.getNote().trim());
        trip.setManual(true);
        return recalculated(payroll);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PayrollDetailResponse addAdjustment(Integer payrollId, AddAdjustmentRequest request, Long actorUserId) {
        Payroll payroll = lockDraft(payrollId);
        payroll.getAdjustments().add(PayrollAdjustment.builder()
                .payroll(payroll)
                .type(request.getType())
                .amount(request.getAmount())
                .reason(request.getReason().trim())
                .createdBy(actorUserId)
                .build());
        PayrollCalculator.total(payroll);
        if (request.getType().isDeduction()) {
            ensureDeductionsAllowed(payroll);
        }
        return recalculated(payroll);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PayrollDetailResponse removeAdjustment(Integer payrollId, Integer adjustmentId) {
        Payroll payroll = lockDraft(payrollId);
        if (!payroll.getAdjustments().removeIf(a -> a.getId().equals(adjustmentId))) {
            throw new AppException(ErrorCode.ERR_PAYROLL_INVALID, "khoản cộng / trừ không thuộc bảng lương này");
        }
        return recalculated(payroll);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PayrollDetailResponse approve(Integer payrollId, Long actorUserId) {
        Payroll payroll = lockDraft(payrollId);
        YearMonth month = YearMonth.from(payroll.getPeriodMonth());
        if (!isEnded(month)) {
            throw new AppException(ErrorCode.ERR_PAYROLL_NOT_READY, "tháng " + label(month)
                    + " chưa kết thúc, còn có thể phát sinh chuyến");
        }
        if (payroll.getTrips().stream().anyMatch(PayrollTrip::needsReview)) {
            throw new AppException(ErrorCode.ERR_PAYROLL_NOT_READY, "còn chuyến chưa nhập giờ công");
        }
        // Tính lại để so với số Admin đang xem; lệch thì báo lỗi, transaction rollback nên bảng giữ nguyên số cũ
        BigDecimal shownNet = payroll.getNetPay();
        BigDecimal shownGross = payroll.grossPay();
        rebuildOne(payroll, month);
        if (payroll.getNetPay().compareTo(shownNet) != 0 || payroll.grossPay().compareTo(shownGross) != 0
                || payroll.getTrips().stream().anyMatch(PayrollTrip::needsReview)) {
            throw new AppException(ErrorCode.ERR_PAYROLL_NOT_READY, "số liệu đã thay đổi, hãy bấm Tính lại và kiểm tra");
        }
        ensureDeductionsAllowed(payroll);
        payroll.setStatus(PayrollStatus.APPROVED);
        payroll.setApprovedBy(actorUserId);
        payroll.setApprovedAt(LocalDateTime.now(clock));
        log.info("Admin user id: {} approved payroll id: {}, net {}", actorUserId, payrollId, payroll.getNetPay());
        return saved(payroll);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PayrollDetailResponse reopen(Integer payrollId, Long actorUserId) {
        Payroll payroll = lock(payrollId, PayrollStatus.APPROVED);
        payroll.setStatus(PayrollStatus.DRAFT);
        payroll.setApprovedBy(null);
        payroll.setApprovedAt(null);
        log.info("Admin user id: {} reopened payroll id: {}", actorUserId, payrollId);
        return saved(payroll);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PayrollDetailResponse markPaid(Integer payrollId, Long actorUserId) {
        Payroll payroll = lock(payrollId, PayrollStatus.APPROVED);
        payroll.setStatus(PayrollStatus.PAID);
        payroll.setPaidBy(actorUserId);
        payroll.setPaidAt(LocalDateTime.now(clock));
        log.info("Admin user id: {} marked payroll id: {} as paid, net {}", actorUserId, payrollId, payroll.getNetPay());
        return saved(payroll);
    }

    /** Đang làm và đã vào làm trước khi hết tháng, hoặc đã nghỉ việc nhưng trong tháng còn chuyến. */
    private static boolean shouldPay(StaffRosterEntry staff, YearMonth month, List<TripWork> work) {
        return !work.isEmpty() || (staff.active() && isHiredBy(staff, month));
    }

    private static boolean isHiredBy(StaffRosterEntry staff, YearMonth month) {
        return staff.hireDate() == null || !staff.hireDate().isAfter(month.atEndOfMonth());
    }

    private void rebuildOne(Payroll payroll, YearMonth month) {
        Long staffId = payroll.getStaff().getId();
        StaffSalaryConfig config = configOf(staffId, month).orElseThrow(() ->
                new AppException(ErrorCode.ERR_PAYROLL_NOT_READY, "nhân viên chưa có mức lương"));
        payrollBuilder.rebuild(payroll, config, payroll.getStaff().getHireDate(),
                payrollBuilder.workOf(month).getOrDefault(staffId, List.of()));
    }

    private static void ensureDeductionsAllowed(Payroll payroll) {
        BigDecimal maxDamage = PayrollCalculator.maxDamage(payroll);
        if (PayrollCalculator.damageTotal(payroll).compareTo(maxDamage) > 0) {
            throw new AppException(ErrorCode.ERR_PAYROLL_DAMAGE_LIMIT, NoteFormat.money(maxDamage));
        }
        if (payroll.getNetPay().signum() < 0) {
            throw new AppException(ErrorCode.ERR_PAYROLL_INVALID, "tổng khấu trừ lớn hơn thu nhập của tháng");
        }
    }

    private PayrollMonthResponse monthView(YearMonth month) {
        List<PayrollSummaryResponse> items = payrollRepository
                .findAllByPeriodMonthOrderByStaffStaffCodeAsc(month.atDay(1)).stream().map(PayrollMapper::toSummary).toList();
        List<StaffRosterEntry> withoutConfig = staffRosterService.findAll().stream()
                .filter(s -> s.active() && isHiredBy(s, month) && configOf(s.staffId(), month).isEmpty())
                .toList();
        return new PayrollMonthResponse(month, isEnded(month),
                sum(items, PayrollSummaryResponse::grossPay), sum(items, PayrollSummaryResponse::netPay),
                sum(items.stream().filter(i -> i.status() == PayrollStatus.PAID).toList(), PayrollSummaryResponse::netPay),
                items, withoutConfig);
    }

    private static BigDecimal sum(List<PayrollSummaryResponse> items, Function<PayrollSummaryResponse, BigDecimal> field) {
        return items.stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Optional<StaffSalaryConfig> configOf(Long staffId, YearMonth month) {
        return salaryConfigRepository.findFirstByStaffIdAndEffectiveMonthLessThanEqualOrderByEffectiveMonthDesc(
                staffId, month.atDay(1));
    }

    private boolean isEnded(YearMonth month) {
        return month.isBefore(YearMonth.now(clock));
    }

    private Payroll find(Integer payrollId) {
        return payrollRepository.findById(payrollId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PAYROLL_NOT_FOUND, payrollId));
    }

    private Payroll lockDraft(Integer payrollId) {
        return lock(payrollId, PayrollStatus.DRAFT);
    }

    private Payroll lock(Integer payrollId, PayrollStatus required) {
        payrollRepository.lockPayrolls();
        Payroll payroll = find(payrollId);
        if (payroll.getStatus() != required) {
            throw new AppException(ErrorCode.ERR_PAYROLL_INVALID_STATUS, switch (payroll.getStatus()) {
                case DRAFT -> "bảng lương còn nháp, chưa duyệt";
                case APPROVED -> "bảng lương đã duyệt, hãy mở lại trước khi sửa";
                case PAID -> "bảng lương đã trả";
            });
        }
        return payroll;
    }

    private PayrollDetailResponse recalculated(Payroll payroll) {
        PayrollCalculator.total(payroll);
        return saved(payroll);
    }

    private PayrollDetailResponse saved(Payroll payroll) {
        return detail(payrollRepository.saveAndFlush(payroll));
    }

    private PayrollDetailResponse detail(Payroll payroll) {
        YearMonth month = YearMonth.from(payroll.getPeriodMonth());
        return PayrollMapper.toDetail(payroll, staffWorkLookupService.findLeaves(payroll.getStaff().getId(),
                month.atDay(1), month.atEndOfMonth()));
    }

    private static String label(YearMonth month) {
        return month.getMonthValue() + "/" + month.getYear();
    }
}
