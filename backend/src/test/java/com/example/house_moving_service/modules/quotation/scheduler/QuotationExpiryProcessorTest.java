package com.example.house_moving_service.modules.quotation.scheduler;

import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.quotation.entity.Quotation;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.quotation.repository.QuotationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class QuotationExpiryProcessorTest {

    private static final Integer BOOKING_ID = 30;
    private static final LocalDateTime NOW = LocalDateTime.of(2030, 3, 1, 9, 0);

    @Mock private QuotationRepository quotationRepository;
    @Mock private BookingWorkflowService bookingWorkflowService;
    @InjectMocks private QuotationExpiryProcessor processor;

    private final List<Quotation> quotations = new ArrayList<>();

    @BeforeEach
    void setUp() {
        // Giả lập 2 truy vấn trên danh sách báo giá trong bộ nhớ
        when(quotationRepository.findOverdue(eq(BOOKING_ID), anyCollection(), eq(NOW))).thenAnswer(inv -> {
            Collection<?> statuses = inv.getArgument(1);
            return quotations.stream()
                    .filter(q -> statuses.contains(q.getStatus()))
                    .filter(q -> q.getValidUntil() != null && q.getValidUntil().isBefore(NOW))
                    .toList();
        });
        when(quotationRepository.existsByBookingIdAndStatusIn(eq(BOOKING_ID), anyCollection())).thenAnswer(inv -> {
            Collection<?> statuses = inv.getArgument(1);
            return quotations.stream().anyMatch(q -> statuses.contains(q.getStatus()));
        });
        when(quotationRepository.findTopByBookingIdOrderByVersionDesc(BOOKING_ID)).thenAnswer(inv ->
                quotations.stream().max((a, b) -> a.getVersion() - b.getVersion()));
        when(bookingWorkflowService.expire(eq(BOOKING_ID), any())).thenReturn(true);
    }

    private void bookingIn(BookingStatus status) {
        when(bookingWorkflowService.lockForUpdate(BOOKING_ID))
                .thenReturn(BookingSnapshot.builder().id(BOOKING_ID).status(status).build());
    }

    private Quotation quotation(int version, QuotationStatus status, LocalDateTime validUntil) {
        Quotation q = Quotation.builder().version(version).status(status).validUntil(validUntil).build();
        quotations.add(q);
        return q;
    }

    @Test
    @DisplayName("Đơn chưa cọc, bản SENT quá hạn → báo giá EXPIRED, đơn EXPIRED với lý do phiên bản")
    void pendingDeposit_SentOverdue_ExpiresBooking() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        Quotation sent = quotation(2, QuotationStatus.SENT, NOW.minusMinutes(1));

        assertThat(processor.expireBooking(BOOKING_ID, NOW)).isTrue();

        assertThat(sent.getStatus()).isEqualTo(QuotationStatus.EXPIRED);
        verify(bookingWorkflowService).expire(BOOKING_ID, "Quá hạn báo giá phiên bản 2");
    }

    @Test
    @DisplayName("Đơn chưa cọc, bản ACCEPTED quá hạn → cũng EXPIRED, đơn EXPIRED")
    void pendingDeposit_AcceptedOverdue_ExpiresBooking() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        Quotation accepted = quotation(1, QuotationStatus.ACCEPTED, NOW.minusHours(1));

        assertThat(processor.expireBooking(BOOKING_ID, NOW)).isTrue();
        assertThat(accepted.getStatus()).isEqualTo(QuotationStatus.EXPIRED);
    }

    @Test
    @DisplayName("Đơn đã cọc: bản ACCEPTED quá hạn giữ nguyên, đơn không đổi")
    void deposited_AcceptedUnchanged() {
        bookingIn(BookingStatus.QUOTED_PENDING_SCHEDULE);
        Quotation accepted = quotation(1, QuotationStatus.ACCEPTED, NOW.minusDays(3));

        assertThat(processor.expireBooking(BOOKING_ID, NOW)).isFalse();

        assertThat(accepted.getStatus()).isEqualTo(QuotationStatus.ACCEPTED);
        verify(bookingWorkflowService, never()).expire(any(), any());
    }

    @Test
    @DisplayName("Bản ACCEPTED quá hạn nhưng bản SENT mới vẫn còn hạn → chỉ hết hạn bản cũ, đơn chưa hết hạn")
    void pendingDeposit_NewerSentStillValid_BookingKept() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        Quotation accepted = quotation(1, QuotationStatus.ACCEPTED, NOW.minusHours(1));
        Quotation sent = quotation(2, QuotationStatus.SENT, NOW.plusHours(5));

        assertThat(processor.expireBooking(BOOKING_ID, NOW)).isFalse();

        assertThat(accepted.getStatus()).isEqualTo(QuotationStatus.EXPIRED);
        assertThat(sent.getStatus()).isEqualTo(QuotationStatus.SENT);
        verify(bookingWorkflowService, never()).expire(any(), any());
    }

    @Test
    @DisplayName("Bản phát sinh valid_until = null không bao giờ hết hạn")
    void nullValidUntil_NeverExpires() {
        bookingIn(BookingStatus.IN_TRANSIT);
        Quotation revision = quotation(3, QuotationStatus.SENT, null);

        assertThat(processor.expireBooking(BOOKING_ID, NOW)).isFalse();
        assertThat(revision.getStatus()).isEqualTo(QuotationStatus.SENT);
    }

    @Test
    @DisplayName("Chạy 2 lần kết quả như 1 lần: lần 2 không còn gì để hết hạn, không gọi expire lại")
    void runTwice_Idempotent() {
        // Lần 1 đơn chờ cọc và chuyển EXPIRED; lần 2 khóa lại thấy đơn đã EXPIRED
        when(bookingWorkflowService.lockForUpdate(BOOKING_ID)).thenReturn(
                BookingSnapshot.builder().id(BOOKING_ID).status(BookingStatus.SURVEYED_PENDING_CONFIRM).build(),
                BookingSnapshot.builder().id(BOOKING_ID).status(BookingStatus.EXPIRED).build());
        quotation(1, QuotationStatus.SENT, NOW.minusMinutes(5));

        assertThat(processor.expireBooking(BOOKING_ID, NOW)).isTrue();
        assertThat(processor.expireBooking(BOOKING_ID, NOW)).isFalse();

        verify(bookingWorkflowService).expire(eq(BOOKING_ID), any());
    }

    @Test
    @DisplayName("Khách từ chối, nhân viên không lập lại: bản REJECTED quá hạn → đơn EXPIRED, bản REJECTED giữ nguyên")
    void pendingDeposit_RejectedOverdue_ExpiresBooking() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        quotation(1, QuotationStatus.SUPERSEDED, NOW.minusDays(2));
        Quotation rejected = quotation(2, QuotationStatus.REJECTED, NOW.minusMinutes(1));

        assertThat(processor.expireBooking(BOOKING_ID, NOW)).isTrue();

        assertThat(rejected.getStatus()).isEqualTo(QuotationStatus.REJECTED);
        verify(bookingWorkflowService).expire(BOOKING_ID, "Quá hạn báo giá phiên bản 2");
    }

    @Test
    @DisplayName("Bản REJECTED mới nhất chưa quá hạn → đơn chưa hết hạn (nhân viên còn thời gian lập lại)")
    void pendingDeposit_RejectedNotOverdue_BookingKept() {
        bookingIn(BookingStatus.SURVEYED_PENDING_CONFIRM);
        quotation(1, QuotationStatus.REJECTED, NOW.plusHours(3));

        assertThat(processor.expireBooking(BOOKING_ID, NOW)).isFalse();
        verify(bookingWorkflowService, never()).expire(any(), any());
    }

    @Test
    @DisplayName("Đơn đã cọc có bản phát sinh bị từ chối: không đụng đơn")
    void deposited_RejectedRevision_NoChange() {
        bookingIn(BookingStatus.IN_TRANSIT);
        quotation(1, QuotationStatus.ACCEPTED, NOW.minusDays(5));
        quotation(2, QuotationStatus.REJECTED, null);

        assertThat(processor.expireBooking(BOOKING_ID, NOW)).isFalse();
        verify(bookingWorkflowService, never()).expire(any(), any());
    }
}
