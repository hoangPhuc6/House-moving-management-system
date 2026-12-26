package com.example.house_moving_service.modules.payment.service;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.payment.config.SePayProperties;
import com.example.house_moving_service.modules.payment.dto.request.DepositReceipt;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.payment.dto.request.FinalTransfer;
import com.example.house_moving_service.modules.payment.dto.request.SePayWebhookRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SePayWebhookServiceTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private DepositConfirmationService depositConfirmationService;
    @Mock private FinalPaymentService finalPaymentService;

    private SePayProperties properties;
    private SePayWebhookService service;

    @BeforeEach
    void setUp() {
        properties = new SePayProperties();
        properties.setWebhookApiKey("secret-key");
        properties.setAccountNumber("0123499999");
        service = new SePayWebhookService(properties, bookingRepository, depositConfirmationService,
                finalPaymentService);
        when(bookingRepository.findByBookingCode("BK-2026-0007"))
                .thenReturn(Optional.of(Booking.builder().id(7).bookingCode("BK-2026-0007").build()));
    }

    private static SePayWebhookRequest.SePayWebhookRequestBuilder incoming() {
        return SePayWebhookRequest.builder()
                .id(92704L)
                .gateway("MBBank")
                .transactionDate("2026-12-08 21:30:05")
                .accountNumber("0123499999")
                .content("NGUYEN VAN A BK20260007")
                .transferType("in")
                .transferAmount(BigDecimal.valueOf(400_000))
                .referenceCode("FT24012345678");
    }

    @Test
    @DisplayName("isAuthorized: đúng 'Apikey <key>' mới qua; chưa cấu hình key thì từ chối hết")
    void isAuthorized() {
        assertThat(service.isAuthorized("Apikey secret-key")).isTrue();
        assertThat(service.isAuthorized("Apikey wrong")).isFalse();
        assertThat(service.isAuthorized("Bearer secret-key")).isFalse();
        assertThat(service.isAuthorized(null)).isFalse();

        properties.setWebhookApiKey("");
        assertThat(service.isAuthorized("Apikey ")).isFalse();
    }

    @Test
    @DisplayName("handle: tiền vào có mã đơn → ghi cọc với mã SEPAY-<id>, giờ giao dịch, không strict")
    void handle_incoming_confirmsDeposit() {
        service.handle(incoming().build());

        ArgumentCaptor<DepositReceipt> captor = ArgumentCaptor.forClass(DepositReceipt.class);
        verify(depositConfirmationService).confirmDeposit(captor.capture());
        DepositReceipt receipt = captor.getValue();
        assertThat(receipt.bookingId()).isEqualTo(7);
        assertThat(receipt.transactionCode()).isEqualTo("SEPAY-92704");
        assertThat(receipt.paidAt()).isEqualTo(LocalDateTime.of(2026, 12, 8, 21, 30, 5));
        assertThat(receipt.confirmedBy()).isNull();
        assertThat(receipt.strict()).isFalse();
        assertThat(receipt.note()).contains("FT24012345678");
    }

    @Test
    @DisplayName("handle: đơn đã bàn giao (PENDING_PAYMENT_OR_CLAIM) → phiếu thanh toán cuối chờ Admin, không ghi cọc")
    void handle_afterHandover_recordsFinalTransfer() {
        when(bookingRepository.findByBookingCode("BK-2026-0007")).thenReturn(Optional.of(Booking.builder().id(7)
                .bookingCode("BK-2026-0007").status(BookingStatus.PENDING_PAYMENT_OR_CLAIM).build()));

        service.handle(incoming().build());

        ArgumentCaptor<FinalTransfer> captor = ArgumentCaptor.forClass(FinalTransfer.class);
        verify(finalPaymentService).recordTransfer(captor.capture());
        assertThat(captor.getValue().bookingId()).isEqualTo(7);
        assertThat(captor.getValue().transactionCode()).isEqualTo("SEPAY-92704");
        assertThat(captor.getValue().paidAt()).isEqualTo(LocalDateTime.of(2026, 12, 8, 21, 30, 5));
        verify(depositConfirmationService, never()).confirmDeposit(any());
    }

    @Test
    @DisplayName("handle: cấu hình số tài khoản ảo → nhận theo subAccount, tài khoản ảo khác thì bỏ qua")
    void handle_virtualAccount() {
        properties.setAccountNumber("96247ABC01");

        service.handle(incoming().subAccount("96247ABC99").build());
        verify(depositConfirmationService, never()).confirmDeposit(any());

        service.handle(incoming().subAccount("96247ABC01").build());
        verify(depositConfirmationService).confirmDeposit(any());
    }

    @Test
    @DisplayName("handle: tiền ra, không có mã, mã lạ, sai tài khoản → bỏ qua")
    void handle_ignored() {
        service.handle(incoming().transferType("out").build());
        service.handle(incoming().content("chuyen tien an trua").build());
        service.handle(incoming().content("BK20269999").build());
        service.handle(incoming().accountNumber("999").build());

        verify(depositConfirmationService, never()).confirmDeposit(any());
        verify(finalPaymentService, never()).recordTransfer(any());
    }
}
