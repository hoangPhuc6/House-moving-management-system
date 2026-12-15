package com.example.house_moving_service.modules.feedback.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.feedback.dto.request.CreateFeedbackRequest;
import com.example.house_moving_service.modules.feedback.dto.response.FeedbackResponse;
import com.example.house_moving_service.modules.feedback.dto.response.FeedbackSummary;
import com.example.house_moving_service.modules.feedback.entity.BookingFeedback;
import com.example.house_moving_service.modules.feedback.enums.FeedbackStatus;
import com.example.house_moving_service.modules.feedback.repository.BookingFeedbackRepository;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.identity.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FeedbackServiceImplTest {

    private static final int BOOKING_ID = 7;
    private static final long CUSTOMER_USER = 20L;

    @Mock
    private BookingFeedbackRepository feedbackRepository;
    @Mock
    private BookingWorkflowService bookingWorkflowService;
    @Mock
    private BookingAuditLogger bookingAuditLogger;

    private FeedbackServiceImpl service;
    private Booking booking;

    @BeforeEach
    void setUp() {
        service = new FeedbackServiceImpl(feedbackRepository, bookingWorkflowService, bookingAuditLogger, new FeedbackMapper());
        Customer customer = Customer.builder().id(5L).userId(CUSTOMER_USER)
                .user(User.builder().id(CUSTOMER_USER).fullName("Nguyễn Văn An").build()).build();
        booking = Booking.builder().id(BOOKING_ID).bookingCode("BK-0007").customer(customer).build();
        snapshot(BookingStatus.COMPLETED, CUSTOMER_USER);
        when(bookingWorkflowService.getReference(BOOKING_ID)).thenReturn(booking);
        when(feedbackRepository.saveAndFlush(any(BookingFeedback.class))).thenAnswer(inv -> {
            BookingFeedback f = inv.getArgument(0);
            f.setId(1);
            return f;
        });
    }

    private void snapshot(BookingStatus status, Long owner) {
        when(bookingWorkflowService.getSnapshot(BOOKING_ID)).thenReturn(BookingSnapshot.builder().id(BOOKING_ID)
                .status(status).customerUserId(owner).build());
    }

    @Test
    @DisplayName("create: lưu VISIBLE, gắn khách của đơn, bỏ nhận xét rỗng")
    void create_success() {
        FeedbackResponse res = service.create(BOOKING_ID, CreateFeedbackRequest.builder().rating(5).comment("  ").build(),
                CUSTOMER_USER);

        ArgumentCaptor<BookingFeedback> captor = ArgumentCaptor.forClass(BookingFeedback.class);
        verify(feedbackRepository).saveAndFlush(captor.capture());
        assertEquals(FeedbackStatus.VISIBLE, captor.getValue().getStatus());
        assertEquals(5L, captor.getValue().getCustomer().getId());
        assertNull(captor.getValue().getComment());
        assertEquals(5, res.rating());
        assertEquals("An N.", res.customerDisplayName());
    }

    @Test
    @DisplayName("create: đơn chưa COMPLETED → ERR_FEEDBACK_NOT_ALLOWED")
    void create_notCompleted() {
        snapshot(BookingStatus.PENDING_PAYMENT_OR_CLAIM, CUSTOMER_USER);

        AppException ex = assertThrows(AppException.class, () -> service.create(BOOKING_ID,
                CreateFeedbackRequest.builder().rating(4).build(), CUSTOMER_USER));

        assertEquals(ErrorCode.ERR_FEEDBACK_NOT_ALLOWED, ex.getErrorCode());
    }

    @Test
    @DisplayName("create: đơn của người khác → ERR_BOOKING_FORBIDDEN")
    void create_notOwner() {
        snapshot(BookingStatus.COMPLETED, 99L);

        AppException ex = assertThrows(AppException.class, () -> service.create(BOOKING_ID,
                CreateFeedbackRequest.builder().rating(4).build(), CUSTOMER_USER));

        assertEquals(ErrorCode.ERR_BOOKING_FORBIDDEN, ex.getErrorCode());
    }

    @Test
    @DisplayName("create: đã đánh giá (hoặc gửi trùng cùng lúc) → ERR_FEEDBACK_EXISTS")
    void create_duplicate() {
        when(feedbackRepository.existsByBookingId(BOOKING_ID)).thenReturn(true);
        assertEquals(ErrorCode.ERR_FEEDBACK_EXISTS, assertThrows(AppException.class, () -> service.create(BOOKING_ID,
                CreateFeedbackRequest.builder().rating(4).build(), CUSTOMER_USER)).getErrorCode());
        verify(feedbackRepository, never()).saveAndFlush(any());

        when(feedbackRepository.existsByBookingId(BOOKING_ID)).thenReturn(false);
        when(feedbackRepository.saveAndFlush(any(BookingFeedback.class))).thenThrow(new DataIntegrityViolationException("dup"));
        assertEquals(ErrorCode.ERR_FEEDBACK_EXISTS, assertThrows(AppException.class, () -> service.create(BOOKING_ID,
                CreateFeedbackRequest.builder().rating(4).build(), CUSTOMER_USER)).getErrorCode());
    }

    @Test
    @DisplayName("summarize: trung bình 2 chữ số, đủ 5 mức điểm")
    void summarize() {
        FeedbackSummary summary = FeedbackMapper.summarize(List.of(row(5, 3), row(4, 1)), 0);

        assertEquals(4, summary.total());
        assertEquals(new BigDecimal("4.75"), summary.averageRating());
        assertEquals(0L, summary.byRating().get(1));
        assertEquals(3L, summary.byRating().get(5));
        assertNull(FeedbackMapper.summarize(List.of(), 0).averageRating());
    }

    @Test
    @DisplayName("displayName: rút gọn tên")
    void displayName() {
        assertEquals("An N.", FeedbackMapper.displayName("Nguyễn Văn An"));
        assertEquals("Lan", FeedbackMapper.displayName("Lan"));
        assertEquals("Khách hàng", FeedbackMapper.displayName(null));
    }

    private static BookingFeedbackRepository.RatingCount row(int rating, long total) {
        return new BookingFeedbackRepository.RatingCount() {
            @Override
            public Integer getRating() {
                return rating;
            }

            @Override
            public Long getTotal() {
                return total;
            }
        };
    }
}
