package com.example.house_moving_service.modules.payment.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.payment.dto.request.ConfirmPaymentRequest;
import com.example.house_moving_service.modules.payment.dto.request.CreatePaymentRequest;
import com.example.house_moving_service.modules.payment.dto.request.DepositReceipt;
import com.example.house_moving_service.modules.payment.dto.request.PaymentFilterRequest;
import com.example.house_moving_service.modules.payment.dto.response.BookingCollection;
import com.example.house_moving_service.modules.payment.dto.response.BookingCollectionResponse;
import com.example.house_moving_service.modules.payment.dto.response.ReceivableResponse;
import com.example.house_moving_service.modules.payment.repository.projection.ReceivableRow;
import com.example.house_moving_service.modules.payment.dto.response.PaymentResponse;
import com.example.house_moving_service.modules.payment.dto.response.PaymentSummaryResponse;
import com.example.house_moving_service.modules.payment.entity.Payment;
import com.example.house_moving_service.modules.payment.enums.PaymentMethod;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.mapper.PaymentMapper;
import com.example.house_moving_service.modules.payment.repository.PaymentRepository;
import com.example.house_moving_service.modules.payment.service.DepositConfirmationService;
import com.example.house_moving_service.modules.payment.service.impl.PaymentManagementServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentManagementServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private PaymentMapper paymentMapper;

    @Mock
    private DepositConfirmationService depositConfirmationService;

    @Mock
    private FinalPaymentService finalPaymentService;

    @Mock
    private PaymentLookupService paymentLookupService;

    @Mock
    private RefundService refundService;

    @Mock
    private BookingAuditLogger bookingAuditLogger;

    @InjectMocks
    private PaymentManagementServiceImpl paymentManagementService;

    private Long staffUserId;
    private Booking booking;
    private Payment pendingPayment;

    @BeforeEach
    void setUp() {
        staffUserId = 99L;

        Customer customer = Customer.builder()
                .id(1L)
                .userId(1L)
                .build();

        booking = Booking.builder()
                .id(200)
                .bookingCode("BK-20261103-200")
                .customer(customer)
                .status(BookingStatus.SURVEYED_PENDING_CONFIRM)
                .finalAmount(BigDecimal.valueOf(3_500_000))
                .build();

        pendingPayment = Payment.builder()
                .id(10)
                .booking(booking)
                .paymentMethod(PaymentMethod.BANK_TRANSFER)
                .paymentType(PaymentType.DEPOSIT)
                .amount(BigDecimal.valueOf(1_000_000))
                .status(PaymentStatus.PENDING)
                .transactionCode("DEP-BK200-999")
                .createdAt(LocalDateTime.now())
                .build();
    }

    // =========================================================================
    // searchPayments
    // =========================================================================
    @Nested
    @DisplayName("Tests for searchPayments")
    class SearchPaymentsTests {

        @Test
        @DisplayName("searchPayments: Success returns paginated summary response")
        void searchPayments_Success() {
            PaymentFilterRequest filter = PaymentFilterRequest.builder()
                    .status(PaymentStatus.PENDING)
                    .build();
            Pageable pageable = PageRequest.of(0, 10);

            PaymentSummaryResponse summaryDto = PaymentSummaryResponse.builder()
                    .id(10)
                    .bookingId(200)
                    .status(PaymentStatus.PENDING)
                    .build();

            Page<Payment> mockPage = new PageImpl<>(List.of(pendingPayment), pageable, 1);

            when(paymentRepository.findAll(any(Specification.class), eq(pageable))).thenReturn(mockPage);
            when(paymentMapper.toSummaryResponse(pendingPayment)).thenReturn(summaryDto);

            PageResponse<PaymentSummaryResponse> response = paymentManagementService.searchPayments(filter, pageable);

            assertThat(response).isNotNull();
            assertThat(response.getTotalElements()).isEqualTo(1);
            assertThat(response.getItems()).hasSize(1);
            assertThat(response.getItems().get(0).getId()).isEqualTo(10);
        }
    }

    // =========================================================================
    // getPaymentDetail
    // =========================================================================
    @Nested
    @DisplayName("Tests for getPaymentDetail")
    class GetPaymentDetailTests {

        @Test
        @DisplayName("getPaymentDetail: Success returns full payment detail without IDOR checks")
        void getPaymentDetail_Success() {
            PaymentResponse responseDto = PaymentResponse.builder()
                    .id(10)
                    .bookingId(200)
                    .status(PaymentStatus.PENDING)
                    .build();

            when(paymentRepository.findById(10)).thenReturn(Optional.of(pendingPayment));
            when(paymentMapper.toResponse(pendingPayment)).thenReturn(responseDto);

            PaymentResponse actual = paymentManagementService.getPaymentDetail(10);

            assertThat(actual).isNotNull();
            assertThat(actual.getId()).isEqualTo(10);
            assertThat(actual.getBookingId()).isEqualTo(200);
        }

        @Test
        @DisplayName("getPaymentDetail: Throws ERR_PAYMENT_NOT_FOUND when payment does not exist")
        void getPaymentDetail_NotFound() {
            when(paymentRepository.findById(999)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> paymentManagementService.getPaymentDetail(999))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_PAYMENT_NOT_FOUND);
        }
    }

    // =========================================================================
    // getPaymentsByBookingId
    // =========================================================================
    @Nested
    @DisplayName("Tests for getPaymentsByBookingId")
    class GetPaymentsByBookingIdTests {

        @Test
        @DisplayName("getPaymentsByBookingId: Success returns list of payments for booking")
        void getPaymentsByBookingId_Success() {
            PaymentResponse responseDto = PaymentResponse.builder().id(10).build();

            when(bookingRepository.existsById(200)).thenReturn(true);
            when(paymentRepository.findAllByBookingIdOrderByCreatedAtDesc(200)).thenReturn(List.of(pendingPayment));
            when(paymentMapper.toResponse(pendingPayment)).thenReturn(responseDto);

            List<PaymentResponse> result = paymentManagementService.getPaymentsByBookingId(200);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getId()).isEqualTo(10);
        }

        @Test
        @DisplayName("getPaymentsByBookingId: Throws ERR_BOOKING_NOT_FOUND when booking does not exist")
        void getPaymentsByBookingId_BookingNotFound() {
            when(bookingRepository.existsById(999)).thenReturn(false);

            assertThatThrownBy(() -> paymentManagementService.getPaymentsByBookingId(999))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_NOT_FOUND);
        }
    }

    // =========================================================================
    // confirmPayment
    // =========================================================================
    @Nested
    @DisplayName("Tests for confirmPayment")
    class ConfirmPaymentTests {

        @Test
        @DisplayName("confirmPayment: cọc đang chờ thì ghi mã giao dịch, ghi chú rồi giao cho DepositConfirmationService")
        void confirmPayment_Deposit_DelegatesToDepositConfirmation() {
            ConfirmPaymentRequest request = ConfirmPaymentRequest.builder()
                    .transactionCode("FT24012345678")
                    .note("Xac nhan da nhan tien")
                    .build();
            PaymentResponse responseDto = PaymentResponse.builder().id(10).status(PaymentStatus.SUCCESS).build();

            when(paymentRepository.findById(10)).thenReturn(Optional.of(pendingPayment));
            when(depositConfirmationService.approvePendingDeposit(pendingPayment, staffUserId)).thenReturn(responseDto);

            PaymentResponse result = paymentManagementService.confirmPayment(10, request, staffUserId);

            assertThat(result.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
            assertThat(pendingPayment.getTransactionCode()).isEqualTo("FT24012345678");
            assertThat(pendingPayment.getNote()).contains("Xac nhan da nhan tien");
            verify(depositConfirmationService).approvePendingDeposit(pendingPayment, staffUserId);
            verify(paymentRepository, never()).save(any());
        }

        @Test
        @DisplayName("confirmPayment: FINAL payment delegates to FinalPaymentService (P-07)")
        void confirmPayment_FinalPayment_DelegatesToFinalPayment() {
            pendingPayment.setPaymentType(PaymentType.FINAL);

            when(paymentRepository.findById(10)).thenReturn(Optional.of(pendingPayment));
            when(finalPaymentService.approvePendingFinal(pendingPayment, staffUserId))
                    .thenReturn(PaymentResponse.builder().id(10).build());

            PaymentResponse result = paymentManagementService.confirmPayment(10, null, staffUserId);

            assertThat(result.getId()).isEqualTo(10);
            verify(finalPaymentService).approvePendingFinal(pendingPayment, staffUserId);
            verify(depositConfirmationService, never()).approvePendingDeposit(any(), any());
            verify(paymentRepository, never()).save(any());
        }

        @Test
        @DisplayName("confirmPayment: Throws ERR_PAYMENT_INVALID_STATUS when payment is not PENDING")
        void confirmPayment_NotPending_ThrowsException() {
            pendingPayment.setStatus(PaymentStatus.SUCCESS);

            when(paymentRepository.findById(10)).thenReturn(Optional.of(pendingPayment));

            assertThatThrownBy(() -> paymentManagementService.confirmPayment(10, null, staffUserId))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_PAYMENT_INVALID_STATUS);

            verify(paymentRepository, never()).save(any());
        }
    }

    // =========================================================================
    // rejectPayment
    // =========================================================================
    @Nested
    @DisplayName("Tests for rejectPayment")
    class RejectPaymentTests {

        @Test
        @DisplayName("rejectPayment: Success updates status to FAILED and adds rejection note")
        void rejectPayment_Success() {
            PaymentResponse responseDto = PaymentResponse.builder()
                    .id(10)
                    .status(PaymentStatus.FAILED)
                    .build();

            when(paymentRepository.findById(10)).thenReturn(Optional.of(pendingPayment));
            when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));
            when(paymentMapper.toResponse(any(Payment.class))).thenReturn(responseDto);

            PaymentResponse result = paymentManagementService.rejectPayment(10, "Bill gia mao", staffUserId);

            assertThat(result.getStatus()).isEqualTo(PaymentStatus.FAILED);
            assertThat(pendingPayment.getStatus()).isEqualTo(PaymentStatus.FAILED);
            assertThat(pendingPayment.getNote()).contains("Bill gia mao");
            verify(paymentRepository).save(pendingPayment);
        }

        @Test
        @DisplayName("rejectPayment: Throws ERR_PAYMENT_INVALID_STATUS when payment is already processed")
        void rejectPayment_AlreadyProcessed_ThrowsException() {
            pendingPayment.setStatus(PaymentStatus.FAILED);

            when(paymentRepository.findById(10)).thenReturn(Optional.of(pendingPayment));

            assertThatThrownBy(() -> paymentManagementService.rejectPayment(10, "Ly do", staffUserId))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_PAYMENT_INVALID_STATUS);
        }
    }

    // =========================================================================
    // recordManualPayment
    // =========================================================================
    @Nested
    @DisplayName("Tests for recordManualPayment")
    class RecordManualPaymentTests {

        @Test
        @DisplayName("recordManualPayment: cọc ghi tay đi qua DepositConfirmationService ở chế độ strict, người xác nhận là Admin")
        void recordManualPayment_Deposit_DelegatesStrict() {
            CreatePaymentRequest request = CreatePaymentRequest.builder()
                    .bookingId(200)
                    .paymentMethod(PaymentMethod.CASH)
                    .paymentType(PaymentType.DEPOSIT)
                    .amount(BigDecimal.valueOf(1_000_000))
                    .note("Thu tien mat tai van phong")
                    .build();

            when(bookingRepository.findById(200)).thenReturn(Optional.of(booking));
            when(depositConfirmationService.confirmDeposit(any(DepositReceipt.class)))
                    .thenReturn(PaymentResponse.builder().id(15).status(PaymentStatus.SUCCESS).build());

            PaymentResponse response = paymentManagementService.recordManualPayment(request, staffUserId);

            assertThat(response.getId()).isEqualTo(15);
            verify(depositConfirmationService).confirmDeposit(argThat(r -> r.strict()
                    && r.bookingId().equals(200)
                    && r.confirmedBy().equals(staffUserId)
                    && r.method() == PaymentMethod.CASH
                    && r.amount().compareTo(BigDecimal.valueOf(1_000_000)) == 0));
            verify(paymentRepository, never()).save(any());
        }

        @Test
        @DisplayName("recordManualPayment: FINAL delegates to FinalPaymentService.recordFinal")
        void recordManualPayment_Final_Delegates() {
            CreatePaymentRequest request = CreatePaymentRequest.builder()
                    .bookingId(200)
                    .paymentMethod(PaymentMethod.CASH)
                    .paymentType(PaymentType.FINAL)
                    .amount(BigDecimal.valueOf(1_500_000))
                    .note("Thu tien mat")
                    .build();

            when(bookingRepository.findById(200)).thenReturn(Optional.of(booking));
            when(finalPaymentService.recordFinal(200, BigDecimal.valueOf(1_500_000), PaymentMethod.CASH,
                    "Thu tien mat", staffUserId)).thenReturn(PaymentResponse.builder().id(11).build());

            PaymentResponse result = paymentManagementService.recordManualPayment(request, staffUserId);

            assertThat(result.getId()).isEqualTo(11);
            verify(paymentRepository, never()).save(any());
        }

        @Test
        @DisplayName("recordManualPayment: Throws ERR_BOOKING_NOT_FOUND when booking does not exist")
        void recordManualPayment_BookingNotFound() {
            CreatePaymentRequest request = CreatePaymentRequest.builder()
                    .bookingId(999)
                    .paymentMethod(PaymentMethod.CASH)
                    .paymentType(PaymentType.DEPOSIT)
                    .amount(BigDecimal.valueOf(1_000_000))
                    .build();

            when(bookingRepository.findById(999)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> paymentManagementService.recordManualPayment(request, staffUserId))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_BOOKING_NOT_FOUND);
        }
    }

    // =========================================================================
    // createRefund
    // =========================================================================
    @Nested
    @DisplayName("Tests for createRefund")
    class CreateRefundTests {

        @Test
        @DisplayName("createRefund: Success creates REFUND payment in SUCCESS status")
        void createRefund_Success() {
            CreatePaymentRequest request = CreatePaymentRequest.builder()
                    .bookingId(200)
                    .paymentMethod(PaymentMethod.BANK_TRANSFER)
                    .paymentType(PaymentType.REFUND)
                    .amount(BigDecimal.valueOf(500_000))
                    .note("Hoan tra tien dat coc")
                    .build();

            when(bookingRepository.findByIdForUpdate(200)).thenReturn(Optional.of(booking));
            when(refundService.refundable(200)).thenReturn(BigDecimal.valueOf(500_000));
            when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> {
                Payment p = i.getArgument(0);
                p.setId(20);
                return p;
            });
            when(paymentMapper.toResponse(any(Payment.class))).thenReturn(PaymentResponse.builder().id(20).paymentType(PaymentType.REFUND).status(PaymentStatus.SUCCESS).build());

            PaymentResponse response = paymentManagementService.createRefund(request, staffUserId);

            assertThat(response).isNotNull();
            assertThat(response.getId()).isEqualTo(20);
            assertThat(response.getPaymentType()).isEqualTo(PaymentType.REFUND);
            verify(paymentRepository).save(any(Payment.class));
        }

        @Test
        @DisplayName("Hoàn quá số đã thu → 7011, kể cả gọi qua ghi thu tay")
        void createRefund_overCap() {
            CreatePaymentRequest request = CreatePaymentRequest.builder().bookingId(200)
                    .paymentMethod(PaymentMethod.BANK_TRANSFER).paymentType(PaymentType.REFUND)
                    .amount(BigDecimal.valueOf(500_001)).build();
            when(bookingRepository.findById(200)).thenReturn(Optional.of(booking));
            when(bookingRepository.findByIdForUpdate(200)).thenReturn(Optional.of(booking));
            when(refundService.refundable(200)).thenReturn(BigDecimal.valueOf(500_000));

            assertThatThrownBy(() -> paymentManagementService.createRefund(request, staffUserId))
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_REFUND_EXCEEDED);
            assertThatThrownBy(() -> paymentManagementService.recordManualPayment(request, staffUserId))
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_REFUND_EXCEEDED);
        }
    }

    // =========================================================================
    // P-09 công nợ
    // =========================================================================
    @Nested
    @DisplayName("Tests for receivables and collected amount")
    class ReceivableTests {

        @Test
        @DisplayName("Từ khóa viết thường bọc %, bỏ sort; tính amountDue và remaining")
        void searchReceivables_mapsRow() {
            LocalDateTime confirmedAt = LocalDateTime.of(2030, 3, 1, 9, 0);
            ReceivableRow row = new ReceivableRow() {
                public Integer getBookingId() { return 200; }
                public String getBookingCode() { return "BK-20261103-200"; }
                public String getContactName() { return "Chị Lan"; }
                public String getContactPhone() { return "0901234567"; }
                public BigDecimal getFinalAmount() { return new BigDecimal("10000000"); }
                public BigDecimal getWaitFee() { return new BigDecimal("200000"); }
                public BigDecimal getDepositPaid() { return new BigDecimal("3000000"); }
                public BigDecimal getFinalPaid() { return new BigDecimal("2000000"); }
                public LocalDateTime getHandoverConfirmedAt() { return confirmedAt; }
            };
            Pageable requested = PageRequest.of(1, 5, org.springframework.data.domain.Sort.by("createdAt"));
            when(paymentRepository.findReceivables(eq(BookingStatus.PENDING_PAYMENT_OR_CLAIM), eq("%bk-2026%"),
                    eq(PageRequest.of(1, 5)))).thenReturn(new PageImpl<>(List.of(row), PageRequest.of(1, 5), 6));

            PageResponse<ReceivableResponse> result = paymentManagementService.searchReceivables("  BK-2026 ", requested);

            assertThat(result.getPageNo()).isEqualTo(2);
            assertThat(result.getTotalElements()).isEqualTo(6);
            ReceivableResponse item = result.getItems().get(0);
            assertThat(item.getAmountDue()).isEqualByComparingTo("7200000");
            assertThat(item.getRemaining()).isEqualByComparingTo("5200000");
            assertThat(item.isHandoverConfirmed()).isTrue();
            assertThat(item.getHandoverConfirmedAt()).isEqualTo(confirmedAt);
        }

        @Test
        @DisplayName("Không có từ khóa thì mẫu là %")
        void searchReceivables_noKeyword() {
            when(paymentRepository.findReceivables(eq(BookingStatus.PENDING_PAYMENT_OR_CLAIM), eq("%"), any()))
                    .thenReturn(Page.empty());

            assertThat(paymentManagementService.searchReceivables(" ", PageRequest.of(0, 10)).getItems()).isEmpty();
        }

        @Test
        @DisplayName("Tổng đã thu của đơn; đơn không tồn tại báo lỗi")
        void getCollection() {
            when(bookingRepository.findById(200)).thenReturn(Optional.of(booking));
            when(paymentLookupService.getCollection(200)).thenReturn(new BookingCollection(200,
                    new BigDecimal("1000000"), new BigDecimal("2500000"), new BigDecimal("400000"), new BigDecimal("100000")));

            BookingCollectionResponse response = paymentManagementService.getCollection(200);

            assertThat(response.getBookingCode()).isEqualTo("BK-20261103-200");
            assertThat(response.getTotalPaid()).isEqualByComparingTo("3500000");
            assertThat(response.getNetCollected()).isEqualByComparingTo("3000000");

            when(bookingRepository.findById(999)).thenReturn(Optional.empty());
            assertThatThrownBy(() -> paymentManagementService.getCollection(999))
                    .isInstanceOf(AppException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.ERR_BOOKING_NOT_FOUND);
        }
    }

    @Test
    @DisplayName("Duyệt phiếu SePay kèm mã bút toán: giữ mã SEPAY (chống ghi trùng), mã Admin nhập vào ghi chú")
    void confirm_KeepsSePayCode() {
        pendingPayment.setTransactionCode("SEPAY-777");
        when(paymentRepository.findById(10)).thenReturn(Optional.of(pendingPayment));

        paymentManagementService.confirmPayment(10,
                ConfirmPaymentRequest.builder().transactionCode("FT123").build(), staffUserId);

        assertThat(pendingPayment.getTransactionCode()).isEqualTo("SEPAY-777");
        assertThat(pendingPayment.getNote()).contains("FT123");
    }

    @Test
    @DisplayName("Duyệt / từ chối: khóa đơn trước rồi mới đọc phiếu, hai thao tác cùng lúc chạy lần lượt")
    void confirmAndReject_LockBookingFirst() {
        when(paymentRepository.findBookingIdById(10)).thenReturn(Optional.of(200));
        when(paymentRepository.findById(10)).thenReturn(Optional.of(pendingPayment));

        paymentManagementService.rejectPayment(10, "sai số tiền", staffUserId);

        InOrder order = inOrder(bookingRepository, paymentRepository);
        order.verify(bookingRepository).findByIdForUpdate(200);
        order.verify(paymentRepository).findById(10);
    }

    @Test
    @DisplayName("Ghi thu số nợ lẻ dưới 1.000 đ: được khi đúng bằng số còn nợ, còn lại vẫn tối thiểu 1.000 đ")
    void recordFinal_SmallRemainder() {
        when(bookingRepository.findById(200)).thenReturn(Optional.of(booking));
        when(finalPaymentService.getInfo(200)).thenReturn(com.example.house_moving_service.modules.payment.dto.response
                .FinalPaymentInfoResponse.builder().remaining(BigDecimal.valueOf(500)).build());

        paymentManagementService.recordManualPayment(finalOf(500), staffUserId);
        verify(finalPaymentService).recordFinal(200, BigDecimal.valueOf(500), PaymentMethod.CASH, null, staffUserId);

        assertThatThrownBy(() -> paymentManagementService.recordManualPayment(finalOf(400), staffUserId))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_INVALID_INPUT);
    }

    private static CreatePaymentRequest finalOf(long amount) {
        return CreatePaymentRequest.builder().bookingId(200).paymentMethod(PaymentMethod.CASH)
                .paymentType(PaymentType.FINAL).amount(BigDecimal.valueOf(amount)).build();
    }
}
