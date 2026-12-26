package com.example.house_moving_service.modules.payment.service;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.payment.config.SePayProperties;
import com.example.house_moving_service.modules.payment.dto.request.DepositReceipt;
import com.example.house_moving_service.modules.payment.dto.request.FinalTransfer;
import com.example.house_moving_service.modules.payment.dto.request.SePayWebhookRequest;
import com.example.house_moving_service.modules.payment.enums.PaymentMethod;
import com.example.house_moving_service.modules.payment.util.PaymentCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/**
 * Nhận webhook SePay: tiền vào có mã BK... trong nội dung thì ghi cọc qua DepositConfirmationService; đơn đã bàn giao
 * (PENDING_PAYMENT_OR_CLAIM, COMPLETED) thì là thanh toán cuối, lưu phiếu FINAL chờ Admin xác nhận.
 * Giao dịch không liên quan (tiền ra, không có mã, mã không khớp đơn nào) chỉ ghi log và vẫn trả thành công, để
 * SePay không gửi lại.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class SePayWebhookService {

    private static final DateTimeFormatter SEPAY_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int MAX_NOTE_CONTENT = 300;

    private final SePayProperties properties;
    private final BookingRepository bookingRepository;
    private final DepositConfirmationService depositConfirmationService;
    private final FinalPaymentService finalPaymentService;

    /** Header phải đúng "Apikey &lt;key&gt;" như cấu hình webhook trên SePay; chưa cấu hình key thì từ chối hết. */
    public boolean isAuthorized(String authorizationHeader) {
        String key = properties.getWebhookApiKey();
        if (key == null || key.isBlank()) {
            log.warn("SePay webhook rejected: app.payment.sepay.webhook-api-key is not configured");
            return false;
        }
        if (authorizationHeader == null) {
            return false;
        }
        byte[] expected = ("Apikey " + key.trim()).getBytes(StandardCharsets.UTF_8);
        byte[] actual = authorizationHeader.trim().getBytes(StandardCharsets.UTF_8);
        // So sánh thời gian cố định để không lộ key qua thời gian phản hồi
        return MessageDigest.isEqual(expected, actual);
    }

    public void handle(SePayWebhookRequest tx) {
        log.info("SePay webhook id: {}, type: {}, amount: {}, code: {}, content: {}", tx.getId(),
                tx.getTransferType(), tx.getTransferAmount(), tx.getCode(), tx.getContent());

        if (!"in".equalsIgnoreCase(tx.getTransferType())) {
            return;
        }
        if (tx.getId() == null || tx.getTransferAmount() == null || tx.getTransferAmount().signum() <= 0) {
            log.warn("SePay webhook missing id or amount, skip: {}", tx);
            return;
        }
        if (!isOwnAccount(tx)) {
            log.warn("SePay webhook id: {} for account {}, sub account {} is not the configured account, skip",
                    tx.getId(), tx.getAccountNumber(), tx.getSubAccount());
            return;
        }

        Optional<String> bookingCode = PaymentCode.findBookingCode(tx.getCode(), tx.getContent());
        if (bookingCode.isEmpty()) {
            log.info("SePay webhook id: {} has no booking code, skip", tx.getId());
            return;
        }
        Optional<Booking> booking = bookingRepository.findByBookingCode(bookingCode.get());
        if (booking.isEmpty()) {
            log.warn("SePay webhook id: {} refers to unknown booking {}, skip", tx.getId(), bookingCode.get());
            return;
        }

        String transactionCode = "SEPAY-" + tx.getId();
        BookingStatus status = booking.get().getStatus();
        if (status == BookingStatus.PENDING_PAYMENT_OR_CLAIM || status == BookingStatus.COMPLETED) {
            finalPaymentService.recordTransfer(new FinalTransfer(
                    booking.get().getId(),
                    tx.getTransferAmount(),
                    transactionCode,
                    parseTime(tx.getTransactionDate()),
                    buildNote(tx)));
            return;
        }

        depositConfirmationService.confirmDeposit(new DepositReceipt(
                booking.get().getId(),
                tx.getTransferAmount(),
                PaymentMethod.BANK_TRANSFER,
                transactionCode,
                parseTime(tx.getTransactionDate()),
                null,
                buildNote(tx),
                false));
    }

    /**
     * Tiền vào đúng tài khoản đã cấu hình. Tài khoản cấu hình có thể là tài khoản ảo (BIDV cá nhân chỉ báo tiền vào qua
     * tài khoản ảo): khi đó SePay gửi số chính ở accountNumber, số ảo ở subAccount.
     */
    private boolean isOwnAccount(SePayWebhookRequest tx) {
        String own = properties.getAccountNumber();
        if (own == null || own.isBlank() || tx.getAccountNumber() == null) {
            return true;
        }
        return own.trim().equalsIgnoreCase(tx.getAccountNumber().trim())
                || (tx.getSubAccount() != null && own.trim().equalsIgnoreCase(tx.getSubAccount().trim()));
    }

    private static LocalDateTime parseTime(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(value.trim(), SEPAY_TIME);
        } catch (DateTimeParseException ex) {
            log.warn("Cannot parse SePay transactionDate '{}', use current time", value);
            return null;
        }
    }

    private static String buildNote(SePayWebhookRequest tx) {
        StringBuilder note = new StringBuilder("SePay");
        if (tx.getGateway() != null) {
            note.append(' ').append(tx.getGateway());
        }
        if (tx.getReferenceCode() != null) {
            note.append(", mã ngân hàng ").append(tx.getReferenceCode());
        }
        if (tx.getContent() != null) {
            String content = tx.getContent().length() > MAX_NOTE_CONTENT
                    ? tx.getContent().substring(0, MAX_NOTE_CONTENT) : tx.getContent();
            note.append(", nội dung: ").append(content);
        }
        return note.toString();
    }
}
