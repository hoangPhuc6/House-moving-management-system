package com.example.house_moving_service.modules.payment.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentCodeTest {

    @Test
    @DisplayName("fromBookingCode: bỏ dấu gạch, viết hoa")
    void fromBookingCode() {
        assertThat(PaymentCode.fromBookingCode("BK-2026-0001")).isEqualTo("BK20260001");
        assertThat(PaymentCode.fromBookingCode("BK-2026-10000")).isEqualTo("BK202610000");
        assertThat(PaymentCode.fromBookingCode(null)).isNull();
    }

    @Test
    @DisplayName("findBookingCode: tìm mã trong nội dung ngân hàng đã đổi (thêm chữ, viết thường, còn dấu gạch)")
    void findBookingCode_inContent() {
        assertThat(PaymentCode.findBookingCode("NGUYEN VAN A chuyen tien BK20260001 FT123"))
                .contains("BK-2026-0001");
        assertThat(PaymentCode.findBookingCode("bk20260042")).contains("BK-2026-0042");
        assertThat(PaymentCode.findBookingCode("coc don BK-2026-0007")).contains("BK-2026-0007");
        assertThat(PaymentCode.findBookingCode("BK202610000")).contains("BK-2026-10000");
    }

    @Test
    @DisplayName("findBookingCode: ưu tiên trường code của SePay, không thấy thì empty")
    void findBookingCode_orderAndMissing() {
        assertThat(PaymentCode.findBookingCode("BK20260002", "noi dung BK20260003")).contains("BK-2026-0002");
        assertThat(PaymentCode.findBookingCode(null, "noi dung BK20260003")).contains("BK-2026-0003");
        assertThat(PaymentCode.findBookingCode(null, "chuyen tien an trua")).isEmpty();
        assertThat(PaymentCode.findBookingCode((String) null)).isEmpty();
    }
}
