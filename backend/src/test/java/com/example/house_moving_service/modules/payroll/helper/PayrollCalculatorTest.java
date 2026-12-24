package com.example.house_moving_service.modules.payroll.helper;

import com.example.house_moving_service.modules.payroll.entity.Payroll;
import com.example.house_moving_service.modules.payroll.entity.PayrollAdjustment;
import com.example.house_moving_service.modules.payroll.entity.PayrollTrip;
import com.example.house_moving_service.modules.payroll.entity.StaffSalaryConfig;
import com.example.house_moving_service.modules.payroll.enums.AdjustmentType;
import com.example.house_moving_service.modules.scheduling.enums.StaffAssignmentRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

/** Công thức lương: 7tr đã gồm 1tr công, công = giờ × 50k. */
class PayrollCalculatorTest {

    private static BigDecimal vnd(long amount) {
        return BigDecimal.valueOf(amount);
    }

    private static Payroll payroll() {
        return Payroll.builder().baseSalary(vnd(7_000_000)).includedTripPay(vnd(1_000_000))
                .hourlyRate(vnd(50_000)).standardDays(26).build();
    }

    private static void trip(Payroll p, String hours, long driverAllowance) {
        p.getTrips().add(PayrollTrip.builder().payroll(p).hours(hours == null ? null : new BigDecimal(hours))
                .driverAllowance(vnd(driverAllowance)).build());
    }

    private static void adjust(Payroll p, AdjustmentType type, long amount) {
        p.getAdjustments().add(PayrollAdjustment.builder().payroll(p).type(type).amount(vnd(amount)).build());
    }

    @ParameterizedTest(name = "{0} giờ → nhận {1}")
    @CsvSource({"0,7000000", "12,7000000", "20,7000000", "20.5,7025000", "50,8500000"})
    @DisplayName("Dưới 20 giờ (1tr) vẫn đủ 7tr; vượt bao nhiêu giờ cộng bấy nhiêu")
    void work_OnlyExcessIsAdded(String hours, long expected) {
        Payroll p = payroll();
        trip(p, hours, 0);
        PayrollCalculator.total(p);
        assertThat(p.getNetPay()).isEqualByComparingTo(vnd(expected));
    }

    @Test
    @DisplayName("Tiền tài xế cộng từ chuyến đầu, không bị gộp vào mức 1tr")
    void driverAllowance_NotAbsorbed() {
        Payroll p = payroll();
        trip(p, "3", 50_000);
        PayrollCalculator.total(p);
        assertThat(p.getTripPayTotal()).isEqualByComparingTo(vnd(150_000));
        assertThat(p.getTripExtraPay()).isZero();
        assertThat(p.getNetPay()).isEqualByComparingTo(vnd(7_050_000));
    }

    @Test
    @DisplayName("Làm nửa tháng: lương cơ bản còn 3,5tr và mức đã gồm còn 500k")
    void halfMonth_ProratesBoth() {
        Payroll p = payroll();
        p.setPreHireDays(10);
        p.setUnpaidDays(new BigDecimal("3"));
        trip(p, "14", 0);
        PayrollCalculator.total(p);
        assertThat(p.getBasePay()).isEqualByComparingTo(vnd(3_500_000));
        assertThat(p.getIncludedPay()).isEqualByComparingTo(vnd(500_000));
        assertThat(p.getNetPay()).isEqualByComparingTo(vnd(3_700_000));
    }

    @Test
    @DisplayName("Thưởng cộng, bốn loại còn lại trừ")
    void adjustments() {
        Payroll p = payroll();
        adjust(p, AdjustmentType.BONUS, 500_000);
        adjust(p, AdjustmentType.ADVANCE, 1_000_000);
        adjust(p, AdjustmentType.DAMAGE, 200_000);
        adjust(p, AdjustmentType.INSURANCE, 735_000);
        adjust(p, AdjustmentType.TAX, 65_000);
        PayrollCalculator.total(p);
        assertThat(p.getDeductionTotal()).isEqualByComparingTo(vnd(2_000_000));
        assertThat(p.getNetPay()).isEqualByComparingTo(vnd(5_500_000));
    }

    @Test
    @DisplayName("Trần bồi thường = 30% sau bảo hiểm và thuế, không bị tạm ứng làm giảm")
    void maxDamage() {
        Payroll p = payroll();
        adjust(p, AdjustmentType.INSURANCE, 735_000);
        adjust(p, AdjustmentType.ADVANCE, 2_000_000);
        PayrollCalculator.total(p);
        assertThat(PayrollCalculator.maxDamage(p)).isEqualByComparingTo(vnd(1_879_500));
    }

    @Test
    @DisplayName("Chỉ người lái xe có phụ cấp; bị thay giữa chuyến thì chờ Admin nhập; chưa có giờ thì công = 0")
    void driverAllowance_ByRole() {
        StaffSalaryConfig config = StaffSalaryConfig.builder().driverTripAllowance(vnd(50_000)).build();
        PayrollTrip.PayrollTripBuilder driver = PayrollTrip.builder().role(StaffAssignmentRole.DRIVER);
        assertThat(PayrollCalculator.driverAllowance(driver.build(), config)).isEqualByComparingTo(vnd(50_000));
        assertThat(PayrollCalculator.driverAllowance(driver.replacedMidTrip(true).build(), config)).isZero();
        assertThat(PayrollCalculator.driverAllowance(
                PayrollTrip.builder().role(StaffAssignmentRole.LOADER).build(), config)).isZero();

        Payroll p = payroll();
        trip(p, null, 0);
        PayrollCalculator.total(p);
        assertThat(p.getTripPayTotal()).isZero();
        assertThat(p.getTrips().getFirst().needsReview()).isTrue();
    }

    @Test
    @DisplayName("Ngày công chuẩn bỏ Chủ nhật; vào làm giữa tháng chỉ mất ngày công trước đó")
    void workingDays() {
        YearMonth dec = YearMonth.of(2026, 12); // Chủ nhật: 6, 13, 20, 27
        assertThat(WorkingDays.inMonth(dec)).isEqualTo(27);
        assertThat(WorkingDays.beforeHire(dec, null)).isZero();
        assertThat(WorkingDays.beforeHire(dec, LocalDate.of(2026, 12, 1))).isZero();
        assertThat(WorkingDays.beforeHire(dec, LocalDate.of(2026, 12, 16))).isEqualTo(13);
        assertThat(WorkingDays.beforeHire(dec, LocalDate.of(2027, 1, 5))).isEqualTo(27);
    }
}
