package com.example.house_moving_service.modules.voucher.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.voucher.entity.Voucher;
import com.example.house_moving_service.modules.voucher.enums.DiscountType;
import com.example.house_moving_service.modules.voucher.repository.VoucherRepository;
import com.example.house_moving_service.modules.voucher.service.impl.VoucherEligibility;
import com.example.house_moving_service.modules.voucher.service.impl.VoucherServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VoucherServiceTest {

    @Mock
    private VoucherRepository voucherRepository;

    private VoucherServiceImpl voucherService;

    @BeforeEach
    void setUp() {
        voucherService = new VoucherServiceImpl(voucherRepository,
                new VoucherEligibility(voucherRepository, Clock.systemDefaultZone()));
    }

    private Voucher voucher(String code, boolean active, LocalDateTime start, LocalDateTime end) {
        return Voucher.builder()
                .id(10)
                .code(code)
                .discountType(DiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("50000"))
                .isActive(active)
                .startsAt(start)
                .endsAt(end)
                .build();
    }

    private Voucher validVoucher(String code) {
        return voucher(code, true, LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(1));
    }

    @Nested
    @DisplayName("getValidVoucher")
    class GetValidVoucherTests {

        @Test
        @DisplayName("Mã không tồn tại -> ERR_VOUCHER_NOT_FOUND")
        void getValidVoucher_notFound_throws() {
            when(voucherRepository.findByCode("KHONGTONTAI")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> voucherService.getValidVoucher("KHONGTONTAI"))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_VOUCHER_NOT_FOUND);
        }

        @Test
        @DisplayName("Voucher bị tắt -> ERR_VOUCHER_EXPIRED")
        void getValidVoucher_inactive_throws() {
            Voucher v = voucher("BITHUY", false, LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(1));
            when(voucherRepository.findByCode("BITHUY")).thenReturn(Optional.of(v));

            assertThatThrownBy(() -> voucherService.getValidVoucher("BITHUY"))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_VOUCHER_EXPIRED);
        }

        @Test
        @DisplayName("Chưa tới ngày bắt đầu -> ERR_VOUCHER_EXPIRED")
        void getValidVoucher_notStarted_throws() {
            Voucher v = voucher("CHUAMOBAN", true, LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(5));
            when(voucherRepository.findByCode("CHUAMOBAN")).thenReturn(Optional.of(v));

            assertThatThrownBy(() -> voucherService.getValidVoucher("CHUAMOBAN"))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_VOUCHER_EXPIRED);
        }

        @Test
        @DisplayName("Đã qua ngày kết thúc -> ERR_VOUCHER_EXPIRED")
        void getValidVoucher_ended_throws() {
            Voucher v = voucher("HETHAN", true, LocalDateTime.now().minusDays(5), LocalDateTime.now().minusDays(1));
            when(voucherRepository.findByCode("HETHAN")).thenReturn(Optional.of(v));

            assertThatThrownBy(() -> voucherService.getValidVoucher("HETHAN"))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_VOUCHER_EXPIRED);
        }

        @Test
        @DisplayName("Voucher hợp lệ -> trả về voucher")
        void getValidVoucher_valid_returnsVoucher() {
            Voucher v = validVoucher("SALE50");
            when(voucherRepository.findByCode("SALE50")).thenReturn(Optional.of(v));

            assertThat(voucherService.getValidVoucher("SALE50")).isSameAs(v);
        }

        @Test
        @DisplayName("Mã được chuẩn hóa: trim + upper-case trước khi tìm")
        void getValidVoucher_normalizesCode() {
            Voucher v = validVoucher("SALE50");
            when(voucherRepository.findByCode("SALE50")).thenReturn(Optional.of(v));

            assertThat(voucherService.getValidVoucher("  sale50 ")).isSameAs(v);
        }
    }

    @Nested
    @DisplayName("lockForBooking")
    class LockForBookingTests {

        @Test
        @DisplayName("Dùng findByCodeWithLock, không dùng findByCode; còn lượt thì trả voucher")
        void lockForBooking_usesLockQuery() {
            Voucher v = validVoucher("SALE50");
            when(voucherRepository.findByCodeWithLock("SALE50")).thenReturn(Optional.of(v));

            assertThat(voucherService.lockForBooking(" sale50", ServiceMode.FULL_PACKAGE, 5L)).isSameAs(v);
            verify(voucherRepository, never()).findByCode(anyString());
        }

        @Test
        @DisplayName("Mã không tồn tại -> ERR_VOUCHER_NOT_FOUND")
        void lockForBooking_notFound_throws() {
            when(voucherRepository.findByCodeWithLock("KHONGTONTAI")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> voucherService.lockForBooking("KHONGTONTAI", null, 5L))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_VOUCHER_NOT_FOUND);
        }

        @Test
        @DisplayName("Voucher bị tắt hoặc hết hạn -> ERR_VOUCHER_EXPIRED")
        void lockForBooking_expired_throws() {
            Voucher v = voucher("HETHAN", true, LocalDateTime.now().minusDays(5), LocalDateTime.now().minusDays(1));
            when(voucherRepository.findByCodeWithLock("HETHAN")).thenReturn(Optional.of(v));
            Voucher off = voucher("BITAT", false, LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(1));
            when(voucherRepository.findByCodeWithLock("BITAT")).thenReturn(Optional.of(off));

            assertThatThrownBy(() -> voucherService.lockForBooking("HETHAN", null, 5L))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_VOUCHER_EXPIRED);
            assertThatThrownBy(() -> voucherService.lockForBooking("BITAT", null, 5L))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_VOUCHER_EXPIRED);
        }

        @Test
        @DisplayName("Sai gói -> ERR_VOUCHER_WRONG_SERVICE_MODE")
        void lockForBooking_wrongServiceMode_throws() {
            Voucher v = validVoucher("TRONGOI");
            v.setServiceMode(ServiceMode.FULL_PACKAGE);
            when(voucherRepository.findByCodeWithLock("TRONGOI")).thenReturn(Optional.of(v));

            assertThatThrownBy(() -> voucherService.lockForBooking("TRONGOI", ServiceMode.TRUCK_ONLY, 5L))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_VOUCHER_WRONG_SERVICE_MODE);
        }

        @Test
        @DisplayName("Hết lượt tổng -> ERR_VOUCHER_LIMIT_REACHED; hết lượt của khách -> ERR_VOUCHER_CUSTOMER_LIMIT_REACHED")
        void lockForBooking_limits_throw() {
            Voucher v = validVoucher("SALE50");
            v.setUsageLimitTotal(3);
            v.setUsageLimitPerCustomer(1);
            when(voucherRepository.findByCodeWithLock("SALE50")).thenReturn(Optional.of(v));

            when(voucherRepository.countUsed(10)).thenReturn(3L);
            assertThatThrownBy(() -> voucherService.lockForBooking("SALE50", null, 5L))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_VOUCHER_LIMIT_REACHED);

            when(voucherRepository.countUsed(10)).thenReturn(1L);
            when(voucherRepository.countUsedByCustomerUser(10, 5L)).thenReturn(1L);
            assertThatThrownBy(() -> voucherService.lockForBooking("SALE50", null, 5L))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_VOUCHER_CUSTOMER_LIMIT_REACHED);
        }

        @Test
        @DisplayName("Bắt buộc chạy trong transaction đang mở (Propagation.MANDATORY)")
        void lockForBooking_requiresExistingTransaction() throws NoSuchMethodException {
            Transactional tx = VoucherServiceImpl.class
                    .getMethod("lockForBooking", String.class, ServiceMode.class, Long.class)
                    .getAnnotation(Transactional.class);

            assertThat(tx).isNotNull();
            assertThat(tx.propagation()).isEqualTo(Propagation.MANDATORY);
        }
    }

    @Nested
    @DisplayName("getReference")
    class ReferenceTests {

        @Test
        @DisplayName("getReference ủy quyền cho getReferenceById")
        void getReference_delegates() {
            Voucher ref = validVoucher("SALE50");
            when(voucherRepository.getReferenceById(10)).thenReturn(ref);

            assertThat(voucherService.getReference(10)).isSameAs(ref);
        }
    }
}
