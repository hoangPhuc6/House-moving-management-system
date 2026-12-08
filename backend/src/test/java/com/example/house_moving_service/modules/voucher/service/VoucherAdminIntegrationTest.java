package com.example.house_moving_service.modules.voucher.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.voucher.dto.request.SaveVoucherRequest;
import com.example.house_moving_service.modules.voucher.dto.request.VoucherFilterRequest;
import com.example.house_moving_service.modules.voucher.dto.response.VoucherCheckResponse;
import com.example.house_moving_service.modules.voucher.dto.response.VoucherResponse;
import com.example.house_moving_service.modules.voucher.enums.DiscountType;
import com.example.house_moving_service.modules.voucher.enums.VoucherCheckResult;
import com.example.house_moving_service.modules.voucher.enums.VoucherPeriod;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Quản lý voucher và kiểm mã trên DB thật (Flyway + seed): lượt đã dùng đếm từ bookings, bỏ đơn CANCELLED / EXPIRED.
 * Đơn giữ voucher chèn bằng SQL. Rollback sau mỗi test.
 */
@SpringBootTest
@Transactional
class VoucherAdminIntegrationTest {

    @Autowired private VoucherAdminService voucherAdminService;
    @Autowired private VoucherCheckService voucherCheckService;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    private Long adminUserId;
    private Long customerUserId;
    private Integer customerId;

    @BeforeEach
    void setUp() {
        customerUserId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'lan.nguyen@gmail.com'", Long.class);
        customerId = jdbc.queryForObject("SELECT id FROM customers WHERE user_id = ?", Integer.class, customerUserId);
        adminUserId = jdbc.queryForObject("""
                SELECT ur.user_id FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                WHERE r.code = 'ADMIN' ORDER BY ur.user_id LIMIT 1""", Long.class);
    }

    private static SaveVoucherRequest.SaveVoucherRequestBuilder request(String code) {
        return SaveVoucherRequest.builder()
                .code(code)
                .name("Voucher thử")
                .discountType(DiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("50000"))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .startsAt(LocalDateTime.now().minusDays(1))
                .endsAt(LocalDateTime.now().plusDays(30))
                .usageLimitTotal(3)
                .usageLimitPerCustomer(2);
    }

    private void holdBooking(Integer voucherId, String status) {
        jdbc.update("""
                INSERT INTO bookings (booking_code, customer_id, service_mode, status, desired_start_at, voucher_id, created_at)
                VALUES (?, ?, 'FULL_PACKAGE', ?, now() + interval '10 day', ?, now())""",
                "BK-VC-" + System.nanoTime(), customerId, status, voucherId);
    }

    @Test
    @DisplayName("Lượt đã dùng không tính đơn CANCELLED / EXPIRED; danh sách và chi tiết trả cùng số")
    void usedCount_ExcludesCancelledAndExpired() {
        VoucherResponse created = voucherAdminService.create(request("vc-used").build(), adminUserId);
        holdBooking(created.id(), "NEW_PENDING_SURVEY");
        holdBooking(created.id(), "COMPLETED");
        holdBooking(created.id(), "CANCELLED");
        holdBooking(created.id(), "EXPIRED");

        assertThat(voucherAdminService.getById(created.id()).usedCount()).isEqualTo(2);
        PageResponse<VoucherResponse> page = voucherAdminService.search(
                VoucherFilterRequest.builder().keyword("vc-used").build(), PageRequest.of(0, 10));
        assertThat(page.getItems()).singleElement()
                .satisfies(v -> {
                    assertThat(v.usedCount()).isEqualTo(2);
                    assertThat(v.locked()).isTrue();
                    assertThat(v.createdById()).isEqualTo(adminUserId);
                });
    }

    @Test
    @DisplayName("Đã có lượt dùng: đổi mức giảm bị chặn, gia hạn thì được")
    void update_LockAfterUse() {
        VoucherResponse created = voucherAdminService.create(request("VC-LOCK").build(), adminUserId);
        holdBooking(created.id(), "SURVEYED_PENDING_CONFIRM");

        assertThatThrownBy(() -> voucherAdminService.update(created.id(),
                request("VC-LOCK").discountValue(new BigDecimal("80000")).build()))
                .isInstanceOf(AppException.class)
                .satisfies(e -> assertThat(((AppException) e).getErrorCode())
                        .isEqualTo(ErrorCode.ERR_VOUCHER_FIELDS_LOCKED));

        LocalDateTime newEnd = created.endsAt().plusDays(15);
        VoucherResponse updated = voucherAdminService.update(created.id(), request("VC-LOCK")
                .startsAt(created.startsAt()).endsAt(newEnd).name("Gia hạn").build());
        assertThat(updated.endsAt()).isEqualTo(newEnd);
        assertThat(jdbc.queryForObject("SELECT name FROM vouchers WHERE id = ?", String.class, created.id()))
                .isEqualTo("Gia hạn");
    }

    @Test
    @DisplayName("Lọc theo thời gian hiệu lực: sắp diễn ra, đang chạy, đã kết thúc")
    void search_ByPeriod() {
        voucherAdminService.create(request("VC-RUN").build(), adminUserId);
        voucherAdminService.create(request("VC-SOON").startsAt(LocalDateTime.now().plusDays(5))
                .endsAt(LocalDateTime.now().plusDays(10)).build(), adminUserId);
        voucherAdminService.create(request("VC-OLD").startsAt(LocalDateTime.now().minusDays(10))
                .endsAt(LocalDateTime.now().minusDays(5)).build(), adminUserId);

        assertThat(codes(VoucherPeriod.RUNNING)).contains("VC-RUN").doesNotContain("VC-SOON", "VC-OLD");
        assertThat(codes(VoucherPeriod.UPCOMING)).contains("VC-SOON").doesNotContain("VC-RUN", "VC-OLD");
        assertThat(codes(VoucherPeriod.ENDED)).contains("VC-OLD").doesNotContain("VC-RUN", "VC-SOON");
    }

    private java.util.List<String> codes(VoucherPeriod period) {
        return voucherAdminService.search(VoucherFilterRequest.builder().keyword("VC-").period(period).build(),
                        PageRequest.of(0, 50))
                .getItems().stream().map(VoucherResponse::code).toList();
    }

    @Test
    @DisplayName("Khách kiểm mã: đếm lượt theo khách đang đăng nhập, hết lượt của khách thì báo CUSTOMER_LIMIT_REACHED")
    void check_CountsPerCustomer() {
        VoucherResponse created = voucherAdminService.create(request("VC-CHECK").build(), adminUserId);
        holdBooking(created.id(), "ASSIGNED");

        VoucherCheckResponse first = voucherCheckService.check("vc-check", ServiceMode.FULL_PACKAGE, customerUserId);
        assertThat(first.valid()).isTrue();
        assertThat(first.remainingForCustomer()).isEqualTo(1);
        assertThat(first.remainingTotal()).isEqualTo(2);

        holdBooking(created.id(), "ASSIGNED");
        VoucherCheckResponse second = voucherCheckService.check("VC-CHECK", null, customerUserId);
        assertThat(second.result()).isEqualTo(VoucherCheckResult.CUSTOMER_LIMIT_REACHED);

        // Người khác chưa dùng lượt nào, còn 1 lượt tổng
        VoucherCheckResponse other = voucherCheckService.check("VC-CHECK", null, adminUserId);
        assertThat(other.valid()).isTrue();
        assertThat(other.remainingForCustomer()).isEqualTo(2);
        assertThat(other.remainingTotal()).isEqualTo(1);
        entityManager.clear();
    }
}
