package com.example.house_moving_service.modules.voucher.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.voucher.dto.request.SaveVoucherRequest;
import com.example.house_moving_service.modules.voucher.dto.response.VoucherResponse;
import com.example.house_moving_service.modules.voucher.entity.Voucher;
import com.example.house_moving_service.modules.voucher.enums.DiscountType;
import com.example.house_moving_service.modules.voucher.repository.VoucherRepository;
import com.example.house_moving_service.modules.voucher.service.impl.VoucherAdminServiceImpl;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VoucherAdminServiceTest {

    private static final LocalDateTime START = LocalDateTime.of(2027, 1, 1, 0, 0);
    private static final LocalDateTime END = LocalDateTime.of(2027, 2, 1, 0, 0);

    @Mock private VoucherRepository voucherRepository;
    @Mock private EntityManager entityManager;

    private VoucherAdminServiceImpl service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(LocalDateTime.of(2026, 12, 8, 9, 0).atZone(ZoneId.systemDefault()).toInstant(),
                ZoneId.systemDefault());
        service = new VoucherAdminServiceImpl(voucherRepository, entityManager, clock);
    }

    private static SaveVoucherRequest.SaveVoucherRequestBuilder percent() {
        return SaveVoucherRequest.builder()
                .code(" tet2027 ")
                .name(" Tết 2027 ")
                .discountType(DiscountType.PERCENTAGE)
                .discountValue(new BigDecimal("10"))
                .maxDiscountAmount(new BigDecimal("100000"))
                .minOrderValue(new BigDecimal("500000"))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .startsAt(START)
                .endsAt(END)
                .usageLimitTotal(100)
                .usageLimitPerCustomer(1);
    }

    private static Voucher existing() {
        return Voucher.builder()
                .id(7)
                .code("TET2027")
                .name("Tết 2027")
                .discountType(DiscountType.PERCENTAGE)
                .discountValue(new BigDecimal("10.00"))
                .maxDiscountAmount(new BigDecimal("100000.00"))
                .minOrderValue(new BigDecimal("500000.00"))
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .startsAt(START)
                .endsAt(END)
                .usageLimitTotal(100)
                .usageLimitPerCustomer(1)
                .isActive(true)
                .build();
    }

    private static void assertError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run)
                .isInstanceOf(AppException.class)
                .satisfies(e -> assertThat(((AppException) e).getErrorCode()).isEqualTo(code));
    }

    @Nested
    @DisplayName("Tạo voucher")
    class Create {

        @Test
        @DisplayName("Mã được chuẩn hóa in hoa, tên trim, ghi người tạo, để trống thì dùng mặc định")
        void create_NormalizesAndDefaults() {
            when(voucherRepository.existsByCode("TET2027")).thenReturn(false);
            User admin = new User();
            when(entityManager.getReference(User.class, 1L)).thenReturn(admin);
            when(voucherRepository.save(any(Voucher.class))).thenAnswer(inv -> inv.getArgument(0));

            VoucherResponse response = service.create(percent().minOrderValue(null).usageLimitPerCustomer(null)
                    .usageLimitTotal(null).build(), 1L);

            ArgumentCaptor<Voucher> saved = ArgumentCaptor.forClass(Voucher.class);
            verify(voucherRepository).save(saved.capture());
            assertThat(saved.getValue().getCode()).isEqualTo("TET2027");
            assertThat(saved.getValue().getName()).isEqualTo("Tết 2027");
            assertThat(saved.getValue().getCreatedBy()).isSameAs(admin);
            assertThat(saved.getValue().getIsActive()).isTrue();
            assertThat(response.minOrderValue()).isEqualByComparingTo("0");
            assertThat(response.usageLimitPerCustomer()).isEqualTo(1);
            assertThat(response.usageLimitTotal()).isNull();
            assertThat(response.usedCount()).isZero();
            assertThat(response.locked()).isFalse();
        }

        @Test
        @DisplayName("Mã trùng → 3021")
        void create_DuplicateCode() {
            when(voucherRepository.existsByCode("TET2027")).thenReturn(true);
            assertError(() -> service.create(percent().build(), 1L), ErrorCode.ERR_VOUCHER_CODE_DUPLICATE);
            verify(voucherRepository, never()).save(any());
        }

        @Test
        @DisplayName("Mã có ký tự lạ hoặc quá ngắn → 3022")
        void create_BadCode() {
            assertError(() -> service.create(percent().code("TẾT 27").build(), 1L), ErrorCode.ERR_VOUCHER_INVALID);
            assertError(() -> service.create(percent().code("AB").build(), 1L), ErrorCode.ERR_VOUCHER_INVALID);
        }

        @Test
        @DisplayName("Giảm phần trăm ngoài 1–100 → 3022")
        void create_PercentOutOfRange() {
            assertError(() -> service.create(percent().discountValue(new BigDecimal("101")).build(), 1L),
                    ErrorCode.ERR_VOUCHER_INVALID);
            assertError(() -> service.create(percent().discountValue(new BigDecimal("0.5")).build(), 1L),
                    ErrorCode.ERR_VOUCHER_INVALID);
        }

        @Test
        @DisplayName("Giảm số tiền cố định mà có trần giảm → 3022")
        void create_FixedWithCap() {
            assertError(() -> service.create(percent().discountType(DiscountType.FIXED_AMOUNT)
                    .discountValue(new BigDecimal("50000")).build(), 1L), ErrorCode.ERR_VOUCHER_INVALID);
        }

        @Test
        @DisplayName("Ngày kết thúc không sau ngày bắt đầu → 3022")
        void create_EndBeforeStart() {
            assertError(() -> service.create(percent().endsAt(START).build(), 1L), ErrorCode.ERR_VOUCHER_INVALID);
        }

        @Test
        @DisplayName("Giới hạn tổng nhỏ hơn giới hạn mỗi khách → 3022")
        void create_TotalBelowPerCustomer() {
            assertError(() -> service.create(percent().usageLimitTotal(1).usageLimitPerCustomer(2).build(), 1L),
                    ErrorCode.ERR_VOUCHER_INVALID);
        }
    }

    @Nested
    @DisplayName("Sửa voucher")
    class Update {

        @Test
        @DisplayName("Chưa có lượt dùng: sửa được mức giảm và mã")
        void update_Unused_AllFields() {
            Voucher voucher = existing();
            when(voucherRepository.findById(7)).thenReturn(Optional.of(voucher));
            when(voucherRepository.countUsed(7)).thenReturn(0L);
            when(voucherRepository.existsByCodeAndIdNot("TET2027B", 7)).thenReturn(false);
            when(voucherRepository.saveAndFlush(voucher)).thenReturn(voucher);

            VoucherResponse response = service.update(7, percent().code("tet2027b")
                    .discountValue(new BigDecimal("15")).build());

            assertThat(response.code()).isEqualTo("TET2027B");
            assertThat(response.discountValue()).isEqualByComparingTo("15");
        }

        @Test
        @DisplayName("Chưa có lượt dùng, đổi sang mã của voucher khác → 3021")
        void update_Unused_DuplicateCode() {
            when(voucherRepository.findById(7)).thenReturn(Optional.of(existing()));
            when(voucherRepository.countUsed(7)).thenReturn(0L);
            when(voucherRepository.existsByCodeAndIdNot("HE2027", 7)).thenReturn(true);

            assertError(() -> service.update(7, percent().code("HE2027").build()), ErrorCode.ERR_VOUCHER_CODE_DUPLICATE);
        }

        @Test
        @DisplayName("Đã có lượt dùng: sửa tên, mô tả, ngày kết thúc, giới hạn lượt được; số tiền khác scale vẫn coi là không đổi")
        void update_Used_AllowedFields() {
            Voucher voucher = existing();
            when(voucherRepository.findById(7)).thenReturn(Optional.of(voucher));
            when(voucherRepository.countUsed(7)).thenReturn(3L);
            when(voucherRepository.saveAndFlush(voucher)).thenReturn(voucher);

            VoucherResponse response = service.update(7, percent().name("Tết 2027 kéo dài").description("Gia hạn")
                    .endsAt(END.plusMonths(1)).usageLimitTotal(200).usageLimitPerCustomer(2).build());

            assertThat(response.name()).isEqualTo("Tết 2027 kéo dài");
            assertThat(response.endsAt()).isEqualTo(END.plusMonths(1));
            assertThat(response.usageLimitTotal()).isEqualTo(200);
            assertThat(response.usedCount()).isEqualTo(3);
            assertThat(response.locked()).isTrue();
        }

        @Test
        @DisplayName("Đã có lượt dùng: đổi mức giảm, gói, ngày bắt đầu → 3023 và không lưu")
        void update_Used_LockedFields() {
            Voucher voucher = existing();
            when(voucherRepository.findById(7)).thenReturn(Optional.of(voucher));
            when(voucherRepository.countUsed(7)).thenReturn(3L);

            assertThatThrownBy(() -> service.update(7, percent().discountValue(new BigDecimal("20"))
                    .serviceMode(null).startsAt(START.minusDays(1)).build()))
                    .isInstanceOf(AppException.class)
                    .satisfies(e -> {
                        AppException ex = (AppException) e;
                        assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.ERR_VOUCHER_FIELDS_LOCKED);
                        assertThat(ex.getFormattedMessage()).contains("mức giảm", "gói áp dụng", "ngày bắt đầu");
                    });
            assertThat(voucher.getDiscountValue()).isEqualByComparingTo("10");
            verify(voucherRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Đã có lượt dùng: giới hạn tổng nhỏ hơn số lượt đã dùng → 3022")
        void update_Used_TotalBelowUsed() {
            when(voucherRepository.findById(7)).thenReturn(Optional.of(existing()));
            when(voucherRepository.countUsed(7)).thenReturn(5L);

            assertError(() -> service.update(7, percent().usageLimitTotal(4).build()), ErrorCode.ERR_VOUCHER_INVALID);
        }

        @Test
        @DisplayName("Không có voucher → 3020")
        void update_NotFound() {
            when(voucherRepository.findById(99)).thenReturn(Optional.empty());
            assertError(() -> service.update(99, percent().build()), ErrorCode.ERR_VOUCHER_ID_NOT_FOUND);
        }
    }

    @Test
    @DisplayName("Tắt voucher đã có lượt dùng vẫn được")
    void setActive_Used() {
        Voucher voucher = existing();
        when(voucherRepository.findById(7)).thenReturn(Optional.of(voucher));
        when(voucherRepository.saveAndFlush(voucher)).thenReturn(voucher);
        when(voucherRepository.countUsed(7)).thenReturn(2L);

        VoucherResponse response = service.setActive(7, false);

        assertThat(response.isActive()).isFalse();
        assertThat(response.usedCount()).isEqualTo(2);
    }
}
