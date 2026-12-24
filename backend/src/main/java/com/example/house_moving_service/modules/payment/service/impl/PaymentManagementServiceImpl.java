package com.example.house_moving_service.modules.payment.service.impl;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.payment.dto.request.ConfirmPaymentRequest;
import com.example.house_moving_service.modules.payment.dto.request.CreatePaymentRequest;
import com.example.house_moving_service.modules.payment.dto.request.DepositReceipt;
import com.example.house_moving_service.modules.payment.dto.request.PaymentFilterRequest;
import com.example.house_moving_service.modules.payment.dto.response.BookingCollection;
import com.example.house_moving_service.modules.payment.dto.response.BookingCollectionResponse;
import com.example.house_moving_service.modules.payment.dto.response.FinalPaymentInfoResponse;
import com.example.house_moving_service.modules.payment.dto.response.PaymentResponse;
import com.example.house_moving_service.modules.payment.dto.response.PaymentSummaryResponse;
import com.example.house_moving_service.modules.payment.dto.response.ReceivableResponse;
import com.example.house_moving_service.modules.payment.entity.Payment;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.enums.RefundReason;
import com.example.house_moving_service.modules.payment.mapper.PaymentMapper;
import com.example.house_moving_service.modules.payment.repository.PaymentRepository;
import com.example.house_moving_service.modules.payment.repository.projection.ReceivableRow;
import com.example.house_moving_service.modules.payment.repository.specification.PaymentSpecification;
import com.example.house_moving_service.modules.payment.service.DepositConfirmationService;
import com.example.house_moving_service.modules.payment.service.FinalPaymentService;
import com.example.house_moving_service.modules.payment.service.PaymentLookupService;
import com.example.house_moving_service.modules.payment.service.PaymentManagementService;
import com.example.house_moving_service.modules.payment.service.RefundService;
import com.example.house_moving_service.modules.payment.util.PaymentAuditAction;
import com.example.house_moving_service.modules.pricing.engine.NoteFormat;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Service
@Slf4j
@RequiredArgsConstructor
public class PaymentManagementServiceImpl implements PaymentManagementService {

    /** Mã giao dịch của phiếu do webhook SePay ghi. */
    private static final String SEPAY_PREFIX = "SEPAY-";

    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final PaymentMapper paymentMapper;
    private final DepositConfirmationService depositConfirmationService;
    private final FinalPaymentService finalPaymentService;
    private final PaymentLookupService paymentLookupService;
    private final RefundService refundService;
    private final BookingAuditLogger bookingAuditLogger;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PaymentSummaryResponse> searchPayments(PaymentFilterRequest filter, Pageable pageable) {
        log.info("Management searching payments with filter: {}, pageable: {}", filter, pageable);

        Specification<Payment> spec = PaymentSpecification.filterPayments(filter);
        Page<Payment> paymentPage = paymentRepository.findAll(spec, pageable);

        List<PaymentSummaryResponse> summaryList = paymentPage.getContent().stream()
                .map(paymentMapper::toSummaryResponse)
                .toList();

        return PageResponse.<PaymentSummaryResponse>builder()
                .pageNo(paymentPage.getNumber() + 1)
                .pageSize(paymentPage.getSize())
                .totalPages(paymentPage.getTotalPages())
                .totalElements(paymentPage.getTotalElements())
                .last(paymentPage.isLast())
                .items(summaryList)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse getPaymentDetail(Integer id) {
        log.info("Management fetching payment detail for id: {}", id);
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PAYMENT_NOT_FOUND, id));
        return paymentMapper.toResponse(payment);
    }

    @Override
    @Transactional(readOnly = true)
    public FinalPaymentInfoResponse getFinalPaymentInfo(Integer bookingId) {
        return finalPaymentService.getInfo(bookingId);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ReceivableResponse> searchReceivables(String keyword, Pageable pageable) {
        String pattern = keyword == null || keyword.isBlank()
                ? "%"
                : "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
        // Thứ tự cố định trong truy vấn (nợ lâu nhất trước), bỏ sort client gửi lên
        Pageable unsorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        Page<ReceivableResponse> page = paymentRepository
                .findReceivables(BookingStatus.PENDING_PAYMENT_OR_CLAIM, pattern, unsorted)
                .map(PaymentManagementServiceImpl::toReceivable);
        return PageResponse.from(page);
    }

    @Override
    @Transactional(readOnly = true)
    public BookingCollectionResponse getCollection(Integer bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, bookingId));
        BookingCollection collection = paymentLookupService.getCollection(bookingId);
        return BookingCollectionResponse.builder()
                .bookingId(booking.getId())
                .bookingCode(booking.getBookingCode())
                .bookingStatus(booking.getStatus())
                .depositPaid(collection.depositPaid())
                .finalPaid(collection.finalPaid())
                .totalPaid(collection.totalPaid())
                .refunded(collection.refunded())
                .compensated(collection.compensated())
                .netCollected(collection.netCollected())
                .build();
    }

    private static ReceivableResponse toReceivable(ReceivableRow row) {
        BigDecimal amountDue = row.getFinalAmount().add(orZero(row.getWaitFee())).subtract(orZero(row.getDepositPaid()));
        return ReceivableResponse.builder()
                .bookingId(row.getBookingId())
                .bookingCode(row.getBookingCode())
                .contactName(row.getContactName())
                .contactPhone(row.getContactPhone())
                .finalAmount(row.getFinalAmount())
                .waitFee(orZero(row.getWaitFee()))
                .depositPaid(orZero(row.getDepositPaid()))
                .amountDue(amountDue)
                .finalPaid(orZero(row.getFinalPaid()))
                .remaining(amountDue.subtract(orZero(row.getFinalPaid())))
                .handoverConfirmed(row.getHandoverConfirmedAt() != null)
                .handoverConfirmedAt(row.getHandoverConfirmedAt())
                .build();
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PaymentResponse> getPaymentsByBookingId(Integer bookingId) {
        log.info("Management fetching payment history for booking id: {}", bookingId);

        if (!bookingRepository.existsById(bookingId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, bookingId);
        }

        List<Payment> payments = paymentRepository.findAllByBookingIdOrderByCreatedAtDesc(bookingId);
        return payments.stream()
                .map(paymentMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public PaymentResponse confirmPayment(Integer id, ConfirmPaymentRequest request, Long staffId) {
        log.info("Staff user {} confirming payment id: {}", staffId, id);

        lockBookingOf(id);
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PAYMENT_NOT_FOUND, id));

        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new AppException(ErrorCode.ERR_PAYMENT_INVALID_STATUS, payment.getStatus());
        }

        if (request != null) {
            if (request.getTransactionCode() != null && !request.getTransactionCode().trim().isEmpty()) {
                applyBankReference(payment, request.getTransactionCode().trim());
            }
            if (request.getNote() != null && !request.getNote().trim().isEmpty()) {
                String updatedNote = (payment.getNote() != null && !payment.getNote().isEmpty())
                        ? payment.getNote() + " | " + request.getNote().trim()
                        : request.getNote().trim();
                payment.setNote(updatedNote);
            }
        }

        // Cọc: Admin quyết định nhận phiếu đang chờ (ví dụ khách chuyển thiếu), báo giá ACCEPTED và đơn
        // QUOTED_PENDING_SCHEDULE trong cùng transaction; đơn không còn chờ cọc thì báo lỗi (Admin từ chối rồi hoàn tiền)
        if (payment.getPaymentType() == PaymentType.DEPOSIT) {
            return depositConfirmationService.approvePendingDeposit(payment, staffId);
        }
        // Thanh toán cuối: chỉ khi đã mở (khách xác nhận quyết toán) và chưa thu đủ; thu đủ thì xét đơn COMPLETED
        if (payment.getPaymentType() == PaymentType.FINAL) {
            return finalPaymentService.approvePendingFinal(payment, staffId);
        }

        // Còn lại là phiếu hoàn: Admin đã chuyển tiền cho khách
        payment.setStatus(PaymentStatus.SUCCESS);
        bookingAuditLogger.log(payment.getBooking().getId(), staffId, PaymentAuditAction.REFUND_PAID,
                "Đã chuyển " + NoteFormat.money(payment.getAmount()) + " đ cho khách");
        markConfirmed(payment, staffId);
        Payment savedPayment = paymentRepository.save(payment);
        return paymentMapper.toResponse(savedPayment);
    }

    @Override
    @Transactional
    public PaymentResponse rejectPayment(Integer id, String reason, Long staffId) {
        log.info("Staff user {} rejecting payment id: {} with reason: {}", staffId, id, reason);

        lockBookingOf(id);
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_PAYMENT_NOT_FOUND, id));

        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new AppException(ErrorCode.ERR_PAYMENT_INVALID_STATUS, payment.getStatus());
        }

        payment.setStatus(PaymentStatus.FAILED);
        markConfirmed(payment, staffId);
        if (reason != null && !reason.trim().isEmpty()) {
            String updatedNote = (payment.getNote() != null && !payment.getNote().isEmpty())
                    ? payment.getNote() + " | Lý do từ chối: " + reason.trim()
                    : "Lý do từ chối: " + reason.trim();
            payment.setNote(updatedNote);
        }

        Payment savedPayment = paymentRepository.save(payment);
        settleRejected(payment, reason, staffId);
        return paymentMapper.toResponse(savedPayment);
    }

    private void settleRejected(Payment payment, String reason, Long staffId) {
        Integer bookingId = payment.getBooking().getId();
        String why = reason != null && !reason.isBlank() ? ". Lý do: " + reason.trim() : "";
        if (payment.getPaymentType() == PaymentType.REFUND) {
            bookingAuditLogger.log(bookingId, staffId, PaymentAuditAction.REFUND_REJECTED,
                    "Hủy phiếu trả khách " + NoteFormat.money(payment.getAmount()) + " đ" + why);
        } else if (payment.getTransactionCode() != null && payment.getTransactionCode().startsWith(SEPAY_PREFIX)) {
            // SePay đã báo tiền vào tài khoản công ty: không nhận thì phải chuyển trả
            refundService.createPending(bookingId, payment.getAmount(), RefundReason.TRANSFER_RETURNED,
                    "Trả lại tiền khách đã chuyển mà công ty không nhận" + why, staffId);
        }
    }

    @Override
    @Transactional
    public PaymentResponse recordManualPayment(CreatePaymentRequest request, Long staffId) {
        log.info("Staff user {} recording manual payment for booking: {}", staffId, request.getBookingId());

        Booking booking = bookingRepository.findById(request.getBookingId())
                .orElseThrow(() -> new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, request.getBookingId()));

        // Cọc ghi tay (Admin thấy tiền vào mà SePay chưa báo, hoặc thu tiền mặt): cùng luồng với webhook; đơn không nhận
        // cọc được thì báo lỗi thay vì lưu phiếu chờ
        if (request.getPaymentType() == PaymentType.DEPOSIT) {
            requireMinAmount(request);
            return depositConfirmationService.confirmDeposit(new DepositReceipt(
                    booking.getId(), request.getAmount(), request.getPaymentMethod(), null, null, staffId,
                    request.getNote(), true));
        }
        if (request.getPaymentType() == PaymentType.FINAL) {
            // Số nợ lẻ dưới 1.000 đ (khách chuyển thiếu vài trăm đồng) vẫn thu được để đóng đơn
            if (request.getAmount().compareTo(CreatePaymentRequest.MIN_AMOUNT) < 0
                    && request.getAmount().compareTo(finalPaymentService.getInfo(booking.getId()).getRemaining()) != 0) {
                requireMinAmount(request);
            }
            return finalPaymentService.recordFinal(booking.getId(), request.getAmount(), request.getPaymentMethod(),
                    request.getNote(), staffId);
        }

        return createRefund(request, staffId);
    }

    @Override
    @Transactional
    public PaymentResponse createRefund(CreatePaymentRequest request, Long staffId) {
        log.info("Staff user {} creating refund for booking: {}", staffId, request.getBookingId());

        // Khóa đơn để hai người lập phiếu hoàn cùng lúc không vượt số đã thu
        Booking booking = bookingRepository.findByIdForUpdate(request.getBookingId())
                .orElseThrow(() -> new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, request.getBookingId()));

        requireMinAmount(request);
        BigDecimal refundable = refundService.refundable(booking.getId());
        if (request.getAmount().compareTo(refundable) > 0) {
            throw new AppException(ErrorCode.ERR_REFUND_EXCEEDED, NoteFormat.money(refundable));
        }
        Payment refundPayment = Payment.builder()
                .booking(booking)
                .paymentMethod(request.getPaymentMethod())
                .paymentType(PaymentType.REFUND)
                .amount(request.getAmount())
                .status(PaymentStatus.SUCCESS)
                .refundReason(RefundReason.OTHER)
                .note(request.getNote() != null ? request.getNote() : "Hoàn tiền cho khách hàng")
                .build();
        markConfirmed(refundPayment, staffId);

        Payment savedPayment = paymentRepository.save(refundPayment);
        bookingAuditLogger.log(booking.getId(), staffId, PaymentAuditAction.REFUND_PAID,
                "Đã chuyển " + NoteFormat.money(savedPayment.getAmount()) + " đ cho khách");
        return paymentMapper.toResponse(savedPayment);
    }

    private static void requireMinAmount(CreatePaymentRequest request) {
        if (request.getAmount().compareTo(CreatePaymentRequest.MIN_AMOUNT) < 0) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "số tiền tối thiểu là 1.000 đ");
        }
    }

    /**
     * Khóa đơn trước khi đọc phiếu: duyệt, từ chối, khách hủy phiếu và hủy đơn chạy lần lượt, người sau thấy trạng thái
     * mới nhất của phiếu.
     */
    private void lockBookingOf(Integer paymentId) {
        paymentRepository.findBookingIdById(paymentId).ifPresent(bookingRepository::findByIdForUpdate);
    }

    /** Mã SEPAY-... là khóa chống ghi trùng webhook nên giữ nguyên; mã Admin nhập khi đó ghi vào ghi chú. */
    private static void applyBankReference(Payment payment, String reference) {
        String current = payment.getTransactionCode();
        if (current == null || !current.startsWith(SEPAY_PREFIX) || current.equals(reference)) {
            payment.setTransactionCode(reference);
            return;
        }
        String extra = "Mã bút toán: " + reference;
        payment.setNote(payment.getNote() != null && !payment.getNote().isEmpty()
                ? payment.getNote() + " | " + extra : extra);
    }

    /** Ghi người xử lý và thời điểm xử lý (cột confirmed_by / confirmed_at của payments). */
    private void markConfirmed(Payment payment, Long staffId) {
        payment.setConfirmedBy(staffId != null ? Math.toIntExact(staffId) : null);
        payment.setConfirmedAt(LocalDateTime.now());
    }
}

