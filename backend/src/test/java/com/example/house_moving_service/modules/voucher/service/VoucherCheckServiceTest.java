package com.example.house_moving_service.modules.voucher.service;

import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.voucher.dto.response.VoucherCheckResponse;
import com.example.house_moving_service.modules.voucher.entity.Voucher;
import com.example.house_moving_service.modules.voucher.enums.DiscountType;
import com.example.house_moving_service.modules.voucher.enums.VoucherCheckResult;
import com.example.house_moving_service.modules.voucher.repository.VoucherRepository;
import com.example.house_moving_service.modules.voucher.service.impl.VoucherCheckServiceImpl;
import com.example.house_moving_service.modules.voucher.service.impl.VoucherEligibility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class VoucherCheckServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 9, 0);
    private static final Long USER_ID = 5L;

    @Mock private VoucherRepository voucherRepository;

    private VoucherCheckServiceImpl service;
    private Voucher voucher;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        service = new VoucherCheckServiceImpl(voucherRepository, new VoucherEligibility(voucherRepository, clock));
        voucher = Voucher.builder()
                .id(7)
                .code("TET2027")
                .name("Tết 2027")
                .discountType(DiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("50000"))
                .minOrderValue(BigDecimal.ZERO)
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .startsAt(NOW.minusDays(1))
                .endsAt(NOW.plusDays(30))
                .usageLimitTotal(10)
                .usageLimitPerCustomer(2)
                .isActive(true)
                .build();
        when(voucherRepository.findByCode("TET2027")).thenReturn(Optional.of(voucher));
        used(0, 0);
    }

    private void used(long total, long byCustomer) {
        when(voucherRepository.countUsed(7)).thenReturn(total);
        when(voucherRepository.countUsedByCustomerUser(7, USER_ID)).thenReturn(byCustomer);
    }

    private VoucherCheckResult check(ServiceMode mode) {
        return service.check(" tet2027 ", mode, USER_ID).result();
    }

    @Test
    @DisplayName("Mã hợp lệ: chuẩn hóa mã, trả cách giảm và số lượt còn lại")
    void check_Valid() {
        used(3, 1);

        VoucherCheckResponse response = service.check(" tet2027 ", ServiceMode.FULL_PACKAGE, USER_ID);

        assertThat(response.valid()).isTrue();
        assertThat(response.result()).isEqualTo(VoucherCheckResult.VALID);
        assertThat(response.code()).isEqualTo("TET2027");
        assertThat(response.discountValue()).isEqualByComparingTo("50000");
        assertThat(response.remainingTotal()).isEqualTo(7);
        assertThat(response.remainingForCustomer()).isEqualTo(1);
    }

    @Test
    @DisplayName("Mã không tồn tại: valid = false, không có thông tin voucher")
    void check_NotFound() {
        VoucherCheckResponse response = service.check("KHONGCO", null, USER_ID);

        assertThat(response.valid()).isFalse();
        assertThat(response.result()).isEqualTo(VoucherCheckResult.NOT_FOUND);
        assertThat(response.message()).isNotBlank();
        assertThat(response.discountType()).isNull();
    }

    @Test
    @DisplayName("Đã tắt → INACTIVE")
    void check_Inactive() {
        voucher.setIsActive(false);
        assertThat(check(null)).isEqualTo(VoucherCheckResult.INACTIVE);
    }

    @Test
    @DisplayName("Chưa tới ngày bắt đầu → NOT_STARTED; quá ngày kết thúc → ENDED")
    void check_Period() {
        voucher.setStartsAt(NOW.plusHours(1));
        assertThat(check(null)).isEqualTo(VoucherCheckResult.NOT_STARTED);

        voucher.setStartsAt(NOW.minusDays(10));
        voucher.setEndsAt(NOW.minusMinutes(1));
        assertThat(check(null)).isEqualTo(VoucherCheckResult.ENDED);
    }

    @Test
    @DisplayName("Sai gói → WRONG_SERVICE_MODE; không truyền gói hoặc voucher áp cả hai gói thì bỏ qua")
    void check_ServiceMode() {
        assertThat(check(ServiceMode.TRUCK_ONLY)).isEqualTo(VoucherCheckResult.WRONG_SERVICE_MODE);
        assertThat(check(null)).isEqualTo(VoucherCheckResult.VALID);

        voucher.setServiceMode(null);
        assertThat(check(ServiceMode.TRUCK_ONLY)).isEqualTo(VoucherCheckResult.VALID);
    }

    @Test
    @DisplayName("Hết lượt tổng → TOTAL_LIMIT_REACHED; không giới hạn tổng thì remainingTotal = null")
    void check_TotalLimit() {
        used(10, 0);
        assertThat(check(null)).isEqualTo(VoucherCheckResult.TOTAL_LIMIT_REACHED);

        voucher.setUsageLimitTotal(null);
        VoucherCheckResponse response = service.check("TET2027", null, USER_ID);
        assertThat(response.result()).isEqualTo(VoucherCheckResult.VALID);
        assertThat(response.remainingTotal()).isNull();
    }

    @Test
    @DisplayName("Khách đã dùng đủ lượt của mình → CUSTOMER_LIMIT_REACHED")
    void check_CustomerLimit() {
        used(4, 2);
        assertThat(check(null)).isEqualTo(VoucherCheckResult.CUSTOMER_LIMIT_REACHED);
    }
}
