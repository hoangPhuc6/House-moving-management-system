package com.example.house_moving_service.modules.voucher.service;

import com.example.house_moving_service.modules.voucher.dto.VoucherDiscountRule;
import com.example.house_moving_service.modules.voucher.entity.Voucher;
import com.example.house_moving_service.modules.voucher.enums.DiscountType;
import com.example.house_moving_service.modules.voucher.repository.VoucherRepository;
import com.example.house_moving_service.modules.voucher.service.impl.VoucherLookupServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VoucherLookupServiceTest {

    @Mock
    private VoucherRepository voucherRepository;

    private VoucherLookupServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new VoucherLookupServiceImpl(voucherRepository);
    }

    private static VoucherDiscountRule rule(DiscountType type, String value, String max, String minOrder) {
        return VoucherDiscountRule.builder()
                .code("TET2027")
                .discountType(type)
                .discountValue(new BigDecimal(value))
                .maxDiscountAmount(max == null ? null : new BigDecimal(max))
                .minOrderValue(new BigDecimal(minOrder))
                .build();
    }

    private BigDecimal discount(VoucherDiscountRule rule, String amount) {
        return service.discountFor(rule, new BigDecimal(amount));
    }

    @Nested
    @DisplayName("discountFor")
    class DiscountForTests {

        @Test
        @DisplayName("PERCENTAGE không trần: 10% của 2.188.000 = 218.800")
        void percent_noCap() {
            assertThat(discount(rule(DiscountType.PERCENTAGE, "10", null, "0"), "2188000")).isEqualByComparingTo("218800");
        }

        @Test
        @DisplayName("PERCENTAGE có trần: 10% của 2.188.000 = 218.800 > trần 150.000 → 150.000")
        void percent_capped() {
            assertThat(discount(rule(DiscountType.PERCENTAGE, "10", "150000", "0"), "2188000")).isEqualByComparingTo("150000");
        }

        @Test
        @DisplayName("PERCENTAGE dưới trần → giữ số theo %")
        void percent_underCap() {
            assertThat(discount(rule(DiscountType.PERCENTAGE, "5", "150000", "0"), "2000000")).isEqualByComparingTo("100000");
        }

        @Test
        @DisplayName("PERCENTAGE 100% → bằng tổng, không vượt")
        void percent_full() {
            assertThat(discount(rule(DiscountType.PERCENTAGE, "100", null, "0"), "500000")).isEqualByComparingTo("500000");
        }

        @Test
        @DisplayName("Làm tròn theo đồng: 7,5% của 1.234.567 = 92.592,525 → 92.593")
        void percent_roundsToDong() {
            BigDecimal d = discount(rule(DiscountType.PERCENTAGE, "7.5", null, "0"), "1234567");
            assertThat(d).isEqualByComparingTo("92593");
            assertThat(d.scale()).isZero();
        }

        @Test
        @DisplayName("FIXED_AMOUNT nhỏ hơn tổng → đúng số giảm")
        void fixed_lessThanAmount() {
            assertThat(discount(rule(DiscountType.FIXED_AMOUNT, "100000", null, "0"), "2000000")).isEqualByComparingTo("100000");
        }

        @Test
        @DisplayName("FIXED_AMOUNT lớn hơn tổng → giảm bằng tổng")
        void fixed_greaterThanAmount() {
            assertThat(discount(rule(DiscountType.FIXED_AMOUNT, "500000", null, "0"), "300000")).isEqualByComparingTo("300000");
        }

        @Test
        @DisplayName("FIXED_AMOUNT có lẻ xu → làm tròn theo đồng")
        void fixed_rounds() {
            assertThat(discount(rule(DiscountType.FIXED_AMOUNT, "100000.50", null, "0"), "2000000")).isEqualByComparingTo("100001");
        }

        @Test
        @DisplayName("Không đạt min_order_value → 0, không lỗi")
        void belowMinOrder_zero() {
            assertThat(discount(rule(DiscountType.PERCENTAGE, "10", null, "2000000"), "1999999")).isZero();
            assertThat(discount(rule(DiscountType.FIXED_AMOUNT, "100000", null, "2000000"), "1999999")).isZero();
        }

        @Test
        @DisplayName("Đúng bằng min_order_value → được giảm")
        void equalMinOrder_applies() {
            assertThat(discount(rule(DiscountType.FIXED_AMOUNT, "100000", null, "2000000"), "2000000")).isEqualByComparingTo("100000");
        }

        @Test
        @DisplayName("Tổng 0 hoặc null, rule null → 0")
        void edgeCases_zero() {
            VoucherDiscountRule r = rule(DiscountType.FIXED_AMOUNT, "100000", null, "0");
            assertThat(discount(r, "0")).isZero();
            assertThat(service.discountFor(r, null)).isZero();
            assertThat(service.discountFor(null, new BigDecimal("1000000"))).isZero();
        }
    }

    @Nested
    @DisplayName("findRule")
    class FindRuleTests {

        @Test
        @DisplayName("Chép đủ cách tính từ voucher")
        void mapsVoucher() {
            when(voucherRepository.findById(7)).thenReturn(Optional.of(Voucher.builder()
                    .id(7).code("TET2027").discountType(DiscountType.PERCENTAGE)
                    .discountValue(new BigDecimal("10")).maxDiscountAmount(new BigDecimal("150000"))
                    .minOrderValue(new BigDecimal("1000000")).build()));

            VoucherDiscountRule r = service.findRule(7).orElseThrow();

            assertThat(r.code()).isEqualTo("TET2027");
            assertThat(r.discountType()).isEqualTo(DiscountType.PERCENTAGE);
            assertThat(r.discountValue()).isEqualByComparingTo("10");
            assertThat(r.maxDiscountAmount()).isEqualByComparingTo("150000");
            assertThat(r.minOrderValue()).isEqualByComparingTo("1000000");
        }

        @Test
        @DisplayName("Không có voucher → rỗng; id null → rỗng, không đọc DB")
        void missing_empty() {
            when(voucherRepository.findById(8)).thenReturn(Optional.empty());

            assertThat(service.findRule(8)).isEmpty();
        }

        @Test
        @DisplayName("id null → rỗng, không đọc DB")
        void nullId_empty() {
            assertThat(service.findRule(null)).isEmpty();
            verifyNoInteractions(voucherRepository);
        }
    }
}
