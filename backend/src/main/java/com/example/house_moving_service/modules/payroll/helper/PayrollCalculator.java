package com.example.house_moving_service.modules.payroll.helper;

import com.example.house_moving_service.modules.payroll.entity.Payroll;
import com.example.house_moving_service.modules.payroll.entity.PayrollAdjustment;
import com.example.house_moving_service.modules.payroll.entity.PayrollTrip;
import com.example.house_moving_service.modules.payroll.entity.StaffSalaryConfig;
import com.example.house_moving_service.modules.payroll.enums.AdjustmentType;
import com.example.house_moving_service.modules.scheduling.enums.StaffAssignmentRole;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Set;
import java.util.function.Function;

/**
 * Công thức lương. Hàm thuần: không đọc DB, chỉ ghi vào entity truyền vào.
 *
 * <ul>
 *   <li>Lương cơ bản và mức công đã gồm cùng giảm theo ngày công (vào làm giữa tháng, nghỉ không lương).</li>
 *   <li>Công = giờ làm × đơn giá giờ: chỉ phần vượt mức đã gồm được cộng; chưa đủ mức vẫn nhận đủ lương cơ bản.</li>
 *   <li>Phụ cấp lái xe tính riêng, không gộp vào mức đã gồm.</li>
 *   <li>Mọi khoản làm tròn tới đồng.</li>
 * </ul>
 */
public final class PayrollCalculator {

    /** Trần khấu trừ bồi thường mỗi tháng (Bộ luật Lao động 2019, Điều 102 khoản 3). */
    private static final BigDecimal DAMAGE_RATE = new BigDecimal("0.30");

    private PayrollCalculator() {
    }

    /** Phụ cấp lái xe của một chuyến. Người bị thay giữa chuyến: 0 đồng, Admin nhập cùng lúc với giờ. */
    public static BigDecimal driverAllowance(PayrollTrip trip, StaffSalaryConfig config) {
        return trip.getRole() == StaffAssignmentRole.DRIVER && !trip.isReplacedMidTrip()
                ? round(config.getDriverTripAllowance()) : BigDecimal.ZERO;
    }

    /** Tính lại mọi tổng của bảng lương từ các chuyến, khoản cộng / trừ và ngày công đang có. */
    public static void total(Payroll payroll) {
        payroll.setBasePay(byDays(payroll.getBaseSalary(), payroll));
        payroll.setIncludedPay(byDays(payroll.getIncludedTripPay(), payroll));
        payroll.getTrips().forEach(t -> t.setTripPay(t.getHours() == null ? BigDecimal.ZERO
                : round(t.getHours().multiply(payroll.getHourlyRate()))));
        payroll.setTripPayTotal(sumTrips(payroll, PayrollTrip::getTripPay));
        payroll.setTripExtraPay(payroll.getTripPayTotal().subtract(payroll.getIncludedPay()).max(BigDecimal.ZERO));
        payroll.setDriverPay(sumTrips(payroll, PayrollTrip::getDriverAllowance));
        payroll.setBonusTotal(sumOf(payroll, Set.of(AdjustmentType.BONUS)));
        payroll.setDeductionTotal(sumOf(payroll, Set.of(AdjustmentType.ADVANCE, AdjustmentType.DAMAGE,
                AdjustmentType.INSURANCE, AdjustmentType.TAX)));
        payroll.setNetPay(payroll.grossPay().subtract(payroll.getDeductionTotal()));
    }

    /** Số tiền bồi thường tối đa được trừ trong tháng: 30% thu nhập sau bảo hiểm và thuế, làm tròn xuống. */
    public static BigDecimal maxDamage(Payroll payroll) {
        BigDecimal afterMandatory = payroll.grossPay()
                .subtract(sumOf(payroll, Set.of(AdjustmentType.INSURANCE, AdjustmentType.TAX)));
        return afterMandatory.max(BigDecimal.ZERO).multiply(DAMAGE_RATE).setScale(0, RoundingMode.DOWN);
    }

    public static BigDecimal damageTotal(Payroll payroll) {
        return sumOf(payroll, Set.of(AdjustmentType.DAMAGE));
    }

    private static BigDecimal byDays(BigDecimal amount, Payroll payroll) {
        BigDecimal standard = BigDecimal.valueOf(payroll.getStandardDays());
        BigDecimal payable = standard.subtract(BigDecimal.valueOf(payroll.getPreHireDays()))
                .subtract(payroll.getUnpaidDays()).max(BigDecimal.ZERO);
        return amount.multiply(payable).divide(standard, 0, RoundingMode.HALF_UP);
    }

    private static BigDecimal sumTrips(Payroll payroll, Function<PayrollTrip, BigDecimal> field) {
        return payroll.getTrips().stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal sumOf(Payroll payroll, Set<AdjustmentType> types) {
        return payroll.getAdjustments().stream().filter(a -> types.contains(a.getType()))
                .map(PayrollAdjustment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal round(BigDecimal amount) {
        return amount.setScale(0, RoundingMode.HALF_UP);
    }
}
