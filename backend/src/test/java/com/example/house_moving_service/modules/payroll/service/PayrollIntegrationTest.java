package com.example.house_moving_service.modules.payroll.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.payroll.dto.request.AddAdjustmentRequest;
import com.example.house_moving_service.modules.payroll.dto.request.SaveSalaryConfigRequest;
import com.example.house_moving_service.modules.payroll.dto.request.UpdatePayrollTripRequest;
import com.example.house_moving_service.modules.payroll.dto.request.UpdateUnpaidDaysRequest;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollDetailResponse;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollMonthResponse;
import com.example.house_moving_service.modules.payroll.dto.response.PayrollSummaryResponse;
import com.example.house_moving_service.modules.payroll.enums.AdjustmentType;
import com.example.house_moving_service.modules.payroll.enums.PayrollStatus;
import com.example.house_moving_service.modules.survey.config.SurveyClockConfig;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lập, sửa, duyệt, trả lương trên DB thật (Flyway + seed). Chuyến chèn bằng SQL. Rollback sau mỗi test. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PayrollIntegrationTest {

    private static final YearMonth THIS_MONTH = YearMonth.now(SurveyClockConfig.BUSINESS_ZONE);
    private static final YearMonth LAST_MONTH = THIS_MONTH.minusMonths(1);

    @Autowired private PayrollService payrollService;
    @Autowired private PayslipService payslipService;
    @Autowired private SalaryConfigService salaryConfigService;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mockMvc;
    @Autowired private UserDetailsService userDetailsService;

    private Long adminId;
    private Long hung;
    private Long thinh;

    @BeforeEach
    void setUp() {
        adminId = jdbc.queryForObject("""
                SELECT ur.user_id FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                WHERE r.code = 'ADMIN' ORDER BY ur.user_id LIMIT 1""", Long.class);
        hung = staffId("NV-014");
        thinh = staffId("NV-015");
    }

    private Long staffId(String code) {
        return jdbc.queryForObject("SELECT id FROM staff WHERE staff_code = ?", Long.class, code);
    }

    private Long userOf(Long staffId) {
        return jdbc.queryForObject("SELECT user_id FROM staff WHERE id = ?", Long.class, staffId);
    }

    /** Chuyến làm xong lúc handedOver; hours = giờ chốt trên báo giá được chấp nhận. handedOver null = chưa bàn giao. */
    private Integer trip(LocalDateTime start, LocalDateTime handedOver, String hours) {
        Integer customerId = jdbc.queryForObject("SELECT MIN(id) FROM customers", Integer.class);
        Integer bookingId = jdbc.queryForObject("""
                INSERT INTO bookings (booking_code, customer_id, service_mode, status, desired_start_at, created_at)
                VALUES (?, ?, 'FULL_PACKAGE', ?, ?, now()) RETURNING id""", Integer.class,
                "BK-PR-" + System.nanoTime(), customerId, handedOver == null ? "IN_TRANSIT" : "COMPLETED", start);
        jdbc.update("""
                INSERT INTO quotations (booking_id, version, status, workers, estimated_hours, amount, discount_amount,
                                        final_amount, deposit_required, created_at)
                VALUES (?, 1, 'ACCEPTED', 3, ?, 1000000, 0, 1000000, 200000, now())""", bookingId, new BigDecimal(hours));
        return jdbc.queryForObject("""
                INSERT INTO moving_schedules (booking_id, scheduled_start_at, scheduled_end_at, actual_start_at, actual_end_at,
                                              handover_confirmed_at, field_stage, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""", Integer.class, bookingId, start, start.plusHours(4), start,
                handedOver, handedOver, handedOver == null ? "MOVING" : "HANDED_OVER", start.minusDays(1));
    }

    private Integer tripOf(YearMonth month, int day, String hours) {
        LocalDateTime start = month.atDay(day).atTime(8, 0);
        return trip(start, start.plusHours(6), hours);
    }

    private void assign(Integer scheduleId, Long staffId, String role, boolean leader, String status, LocalDateTime updatedAt) {
        jdbc.update("""
                INSERT INTO schedule_staff_assignments (moving_schedule_id, staff_id, role, is_leader, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, now(), ?)""", scheduleId, staffId, role, leader, status, updatedAt);
    }

    private void loaderTrips(Long staffId, YearMonth month, int count) {
        for (int i = 1; i <= count; i++) {
            assign(tripOf(month, i, "3.0"), staffId, "LOADER", false, "ASSIGNED", null);
        }
    }

    private PayrollSummaryResponse rowOf(PayrollMonthResponse month, Long staffId) {
        return month.items().stream().filter(i -> i.staffId().equals(staffId)).findFirst().orElseThrow();
    }

    private PayrollSummaryResponse generate(Long staffId) {
        entityManager.flush();
        entityManager.clear();
        return rowOf(payrollService.generate(LAST_MONTH, adminId), staffId);
    }

    private static AddAdjustmentRequest adjustment(AdjustmentType type, long amount) {
        return new AddAdjustmentRequest(type, BigDecimal.valueOf(amount), "Lý do thử");
    }

    private static SaveSalaryConfigRequest salary(YearMonth from, long base) {
        return new SaveSalaryConfigRequest(from, BigDecimal.valueOf(base), new BigDecimal("1000000"), new BigDecimal("50000"),
                new BigDecimal("50000"));
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(expected);
    }

    private static void assertMoney(BigDecimal actual, long expected) {
        assertThat(actual).isEqualByComparingTo(BigDecimal.valueOf(expected));
    }

    @Test
    @DisplayName("Bốc xếp 12 chuyến × 3 giờ × 50k = 1,8tr → nhận 7,8tr; tài xế 1 chuyến 6 giờ chỉ thêm tiền tài xế, không có tiền Leader")
    void generate_ComputesFromHandedOverTrips() {
        loaderTrips(thinh, LAST_MONTH, 12);
        assign(tripOf(LAST_MONTH, 20, "6.0"), hung, "DRIVER", true, "ASSIGNED", null);

        PayrollSummaryResponse loader = generate(thinh);
        assertThat(loader.tripCount()).isEqualTo(12);
        assertThat(loader.totalHours()).isEqualByComparingTo("36");
        assertMoney(loader.tripExtraPay(), 800_000);
        assertMoney(loader.driverPay(), 0);
        assertMoney(loader.netPay(), 7_800_000);

        PayrollSummaryResponse driver = rowOf(payrollService.getMonth(LAST_MONTH), hung);
        assertMoney(driver.tripPayTotal(), 300_000);
        assertMoney(driver.driverPay(), 50_000);
        assertMoney(driver.netPay(), 7_050_000);
    }

    @Test
    @DisplayName("Chỉ tính chuyến bàn giao trong tháng: biên đầu / cuối tháng, chưa bàn giao thì bỏ")
    void generate_MonthBoundary() {
        LocalDateTime first = LAST_MONTH.atDay(1).atStartOfDay();
        LocalDateTime next = THIS_MONTH.atDay(1).atStartOfDay();
        assign(trip(first.minusHours(5), first.minusSeconds(1), "3.0"), thinh, "LOADER", false, "ASSIGNED", null);
        assign(trip(first.minusHours(5), first, "3.0"), thinh, "LOADER", false, "ASSIGNED", null);
        assign(trip(next.minusHours(5), next.minusSeconds(1), "3.0"), thinh, "LOADER", false, "ASSIGNED", null);
        assign(trip(next.minusHours(5), next, "3.0"), thinh, "LOADER", false, "ASSIGNED", null);
        assign(trip(next.minusHours(9), null, "3.0"), thinh, "LOADER", false, "ASSIGNED", null);

        assertThat(generate(thinh).tripCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("Bị gỡ trước giờ đi: không tính. Bị thay giữa chuyến: chặn duyệt tới khi Admin nhập giờ, tính lại giữ số đã nhập")
    void replacedStaff() {
        LocalDateTime start = LAST_MONTH.atDay(10).atTime(8, 0);
        assign(tripOf(LAST_MONTH, 10, "3.0"), hung, "DRIVER", false, "CANCELLED", start.minusHours(2));
        assign(tripOf(LAST_MONTH, 10, "3.0"), hung, "DRIVER", false, "CANCELLED", start.plusHours(1));

        PayrollSummaryResponse row = generate(hung);
        assertThat(row.tripCount()).isEqualTo(1);
        assertThat(row.needsReview()).isTrue();
        assertError(() -> payrollService.approve(row.id(), adminId), ErrorCode.ERR_PAYROLL_NOT_READY);

        Integer tripId = payrollService.getDetail(row.id()).trips().getFirst().id();
        payrollService.updateTrip(row.id(), tripId, new UpdatePayrollTripRequest(new BigDecimal("1.5"),
                new BigDecimal("25000"), "Chạy nửa chuyến"));
        PayrollSummaryResponse again = generate(hung);
        assertThat(again.needsReview()).isFalse();
        assertMoney(again.tripPayTotal(), 75_000);
        assertMoney(again.driverPay(), 25_000);
        assertThat(payrollService.approve(row.id(), adminId).summary().status()).isEqualTo(PayrollStatus.APPROVED);
    }

    @Test
    @DisplayName("Duyệt → khóa mọi thao tác sửa, lập lại không đổi số; mở lại được; đã trả thì không mở lại")
    void lifecycle() {
        loaderTrips(thinh, LAST_MONTH, 11);
        Integer id = generate(thinh).id();
        assertError(() -> payrollService.markPaid(id, adminId), ErrorCode.ERR_PAYROLL_INVALID_STATUS);
        payrollService.approve(id, adminId);

        assertError(() -> payrollService.addAdjustment(id, adjustment(AdjustmentType.BONUS, 1), adminId),
                ErrorCode.ERR_PAYROLL_INVALID_STATUS);
        assertError(() -> payrollService.updateUnpaidDays(id, new UpdateUnpaidDaysRequest(BigDecimal.ONE)),
                ErrorCode.ERR_PAYROLL_INVALID_STATUS);
        assertError(() -> payrollService.approve(id, adminId), ErrorCode.ERR_PAYROLL_INVALID_STATUS);
        assign(tripOf(LAST_MONTH, 25, "3.0"), thinh, "LOADER", false, "ASSIGNED", null);
        assertMoney(generate(thinh).netPay(), 7_650_000);

        assertThat(payrollService.reopen(id, adminId).summary().approvedAt()).isNull();
        // Số cũ không còn khớp vì vừa có thêm chuyến: phải tính lại trước khi duyệt
        assertError(() -> payrollService.approve(id, adminId), ErrorCode.ERR_PAYROLL_NOT_READY);
        entityManager.clear();
        assertMoney(generate(thinh).netPay(), 7_800_000);
        payrollService.approve(id, adminId);
        assertThat(payrollService.markPaid(id, adminId).summary().paidAt()).isNotNull();
        assertError(() -> payrollService.reopen(id, adminId), ErrorCode.ERR_PAYROLL_INVALID_STATUS);
        assertError(() -> payrollService.markPaid(id, adminId), ErrorCode.ERR_PAYROLL_INVALID_STATUS);
        assertMoney(payrollService.getMonth(LAST_MONTH).totalPaid(), 7_800_000);
    }

    @Test
    @DisplayName("Tháng đang chạy: lập nháp được nhưng chưa duyệt được; tháng sau thì chưa lập được")
    void currentMonth_CannotApprove() {
        PayrollMonthResponse month = payrollService.generate(THIS_MONTH, adminId);
        assertThat(month.ended()).isFalse();
        assertError(() -> payrollService.approve(rowOf(month, thinh).id(), adminId), ErrorCode.ERR_PAYROLL_NOT_READY);
        assertError(() -> payrollService.generate(THIS_MONTH.plusMonths(1), adminId), ErrorCode.ERR_PAYROLL_INVALID);
    }

    @Test
    @DisplayName("Bồi thường đúng 30% thì được, hơn 1 đồng bị chặn; tổng trừ không được vượt thu nhập")
    void deductions() {
        Integer id = generate(thinh).id();
        PayrollDetailResponse detail = payrollService.addAdjustment(id, adjustment(AdjustmentType.DAMAGE, 2_100_000), adminId);
        assertMoney(detail.summary().netPay(), 4_900_000);
        payrollService.removeAdjustment(id, detail.adjustments().getFirst().id());
        entityManager.flush();
        entityManager.clear();
        assertMoney(payrollService.getDetail(id).summary().netPay(), 7_000_000);
        assertError(() -> payrollService.addAdjustment(id, adjustment(AdjustmentType.DAMAGE, 2_100_001), adminId),
                ErrorCode.ERR_PAYROLL_DAMAGE_LIMIT);
        entityManager.clear();
        assertError(() -> payrollService.addAdjustment(id, adjustment(AdjustmentType.ADVANCE, 7_000_001), adminId),
                ErrorCode.ERR_PAYROLL_INVALID);
    }

    @Test
    @DisplayName("Xóa thưởng làm bồi thường vượt 30%: lúc duyệt vẫn bị chặn")
    void approve_RechecksDamageLimit() {
        Integer id = generate(thinh).id();
        Integer bonusId = payrollService.addAdjustment(id, adjustment(AdjustmentType.BONUS, 1_000_000), adminId)
                .adjustments().getFirst().id();
        payrollService.addAdjustment(id, adjustment(AdjustmentType.DAMAGE, 2_400_000), adminId);
        payrollService.removeAdjustment(id, bonusId);
        assertError(() -> payrollService.approve(id, adminId), ErrorCode.ERR_PAYROLL_DAMAGE_LIMIT);
    }

    @Test
    @DisplayName("Tăng lương: bảng nháp tính theo mức mới, tháng cũ đã duyệt giữ số và không đổi được mức của tháng đó")
    void salaryChange_KeepsLockedMonths() {
        Integer id = generate(thinh).id();
        salaryConfigService.save(thinh, salary(LAST_MONTH, 8_000_000), adminId);
        assertMoney(payrollService.getDetail(id).summary().netPay(), 8_000_000);

        payrollService.approve(id, adminId);
        assertError(() -> salaryConfigService.save(thinh, salary(LAST_MONTH, 9_000_000), adminId),
                ErrorCode.ERR_SALARY_CONFIG_LOCKED);
        salaryConfigService.save(thinh, salary(THIS_MONTH, 9_000_000), adminId);
        assertMoney(payrollService.getDetail(id).summary().netPay(), 8_000_000);
        assertMoney(rowOf(payrollService.generate(THIS_MONTH, adminId), thinh).netPay(), 9_000_000);
    }

    @Test
    @DisplayName("Chưa có mức lương thì được báo tên; đã nghỉ việc và không có chuyến thì không lập")
    void staffWithoutConfigOrResigned() {
        jdbc.update("DELETE FROM staff_salary_configs WHERE staff_id = ?", hung);
        jdbc.update("UPDATE staff SET work_status = 'RESIGNED' WHERE id = ?", thinh);
        PayrollMonthResponse month = payrollService.generate(LAST_MONTH, adminId);
        assertThat(month.staffWithoutConfig()).extracting("staffId").contains(hung);
        assertThat(month.items()).extracting(PayrollSummaryResponse::staffId).doesNotContain(hung, thinh);
    }

    @Test
    @DisplayName("Nhân viên chỉ thấy phiếu của mình và chỉ khi đã duyệt")
    void payslip_OwnAndApprovedOnly() {
        Integer id = generate(thinh).id();
        Long thinhUser = userOf(thinh);
        assertThat(payslipService.getMine(thinhUser)).isEmpty();
        assertError(() -> payslipService.getMyDetail(id, thinhUser), ErrorCode.ERR_PAYROLL_NOT_FOUND);
        payrollService.approve(id, adminId);
        assertThat(payslipService.getMine(thinhUser)).extracting(PayrollSummaryResponse::id).containsExactly(id);
        assertError(() -> payslipService.getMyDetail(id, userOf(hung)), ErrorCode.ERR_PAYROLL_NOT_FOUND);
    }

    @Test
    @DisplayName("Điều phối không vào được API quản lý lương, chỉ xem phiếu của mình; Khách và Admin không có phiếu lương")
    void coordinator_Forbidden() throws Exception {
        mockMvc.perform(get("/api/v1/admin/payrolls").param("month", LAST_MONTH.toString())
                .with(user("dp").roles("COORDINATOR"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/salary-configs")
                .with(user("dp").roles("COORDINATOR"))).andExpect(status().isForbidden());
        for (String role : new String[]{"CUSTOMER", "ADMIN"}) {
            mockMvc.perform(get("/api/v1/payslips").with(user("x").roles(role))).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/payslips/estimate").with(user("x").roles(role))).andExpect(status().isForbidden());
        }
        CustomUserDetails chau = (CustomUserDetails) userDetailsService.loadUserByUsername("chau.lm@moveflow.vn");
        mockMvc.perform(get("/api/v1/payslips").with(user(chau))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/payslips/estimate").with(user(chau))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary.role").value("COORDINATOR"));
    }

    @Test
    @DisplayName("Điều phối: lương tháng cố định theo ngày công, có thưởng; đặt mức lương thì bỏ tiền công giờ; duyệt xong thấy phiếu")
    void coordinator_MonthlySalary() {
        Long chau = jdbc.queryForObject("SELECT s.id FROM staff s JOIN users u ON u.id = s.user_id WHERE u.email = 'chau.lm@moveflow.vn'", Long.class);
        PayrollSummaryResponse row = generate(chau);
        assertThat(row.role()).isEqualTo(RoleCode.COORDINATOR);
        assertThat(row.staffCode()).isEqualTo("NV-017");
        assertMoney(row.netPay(), 8_000_000);

        salaryConfigService.save(chau, salary(LAST_MONTH, 9_000_000), adminId);
        PayrollSummaryResponse raised = payrollService.addAdjustment(row.id(), adjustment(AdjustmentType.BONUS, 500_000), adminId).summary();
        assertMoney(raised.netPay(), 9_500_000);
        assertMoney(raised.hourlyRate(), 0);
        assertMoney(raised.includedPay(), 0);

        payrollService.approve(row.id(), adminId);
        assertThat(payslipService.getMine(userOf(chau))).extracting(PayrollSummaryResponse::id).containsExactly(row.id());
        assertError(() -> payslipService.getMyDetail(row.id(), userOf(hung)), ErrorCode.ERR_PAYROLL_NOT_FOUND);
    }

    @Test
    @DisplayName("Tạm tính tháng này: chỉ chuyến đã bàn giao của mình, không lưu, không lộ thưởng ở bảng nháp; chưa có mức lương thì rỗng")
    void estimate_CurrentMonth() {
        LocalDateTime first = THIS_MONTH.atDay(1).atTime(0, 30);
        assign(trip(first, first.plusMinutes(1), "6.0"), hung, "DRIVER", true, "ASSIGNED", null);
        assign(trip(first, null, "6.0"), hung, "DRIVER", true, "ASSIGNED", null);
        assign(tripOf(LAST_MONTH, 10, "6.0"), hung, "DRIVER", true, "ASSIGNED", null);
        entityManager.flush();
        entityManager.clear();
        Integer before = jdbc.queryForObject("SELECT COUNT(*) FROM payrolls", Integer.class);

        PayrollDetailResponse estimate = payslipService.estimateMine(userOf(hung)).orElseThrow();
        assertThat(estimate.summary().month()).isEqualTo(THIS_MONTH);
        assertThat(estimate.trips()).hasSize(1);
        assertThat(estimate.summary().totalHours()).isEqualByComparingTo("6");
        assertMoney(estimate.summary().netPay(), 7_050_000);
        entityManager.flush();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM payrolls", Integer.class)).isEqualTo(before);

        Integer draftId = rowOf(payrollService.generate(THIS_MONTH, adminId), hung).id();
        payrollService.addAdjustment(draftId, adjustment(AdjustmentType.BONUS, 1_000_000), adminId);
        entityManager.flush();
        entityManager.clear();
        assertMoney(payslipService.estimateMine(userOf(hung)).orElseThrow().summary().netPay(), 7_050_000);

        jdbc.update("DELETE FROM staff_salary_configs WHERE staff_id = ?", thinh);
        assertThat(payslipService.estimateMine(userOf(thinh))).isEmpty();
        assertThat(payslipService.estimateMine(adminId)).isEmpty();
    }

    @Test
    @DisplayName("Tháng sai định dạng hoặc thiếu → 400")
    void badMonth_Returns400() throws Exception {
        mockMvc.perform(get("/api/v1/admin/payrolls").param("month", "2026-13")
                .with(user("ad").roles("ADMIN"))).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/admin/payrolls/generate").contentType(MediaType.APPLICATION_JSON).content("{}")
                .with(user("ad").roles("ADMIN")))
                .andExpect(status().isBadRequest());
    }
}
