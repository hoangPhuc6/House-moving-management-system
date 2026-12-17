package com.example.house_moving_service.modules.feedback.service.impl;

import com.example.house_moving_service.common.dto.PageResponse;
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
import com.example.house_moving_service.modules.feedback.service.FeedbackService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumSet;

@Slf4j
@Service
@RequiredArgsConstructor
public class FeedbackServiceImpl implements FeedbackService {

    static final String AUDIT_FEEDBACK_CREATED = "FEEDBACK_CREATED";
    static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    // Khoảng thời gian "mọi lúc" cho thống kê công khai
    private static final LocalDateTime EPOCH = LocalDateTime.of(2000, 1, 1, 0, 0);
    private static final LocalDateTime FAR_FUTURE = LocalDateTime.of(3000, 1, 1, 0, 0);

    private final BookingFeedbackRepository feedbackRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final BookingAuditLogger bookingAuditLogger;
    private final FeedbackMapper feedbackMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FeedbackResponse create(Integer bookingId, CreateFeedbackRequest request, Long customerUserId) {
        BookingSnapshot booking = requireOwner(bookingId, customerUserId);
        if (booking.status() != BookingStatus.COMPLETED) {
            throw new AppException(ErrorCode.ERR_FEEDBACK_NOT_ALLOWED, booking.status());
        }
        if (feedbackRepository.existsByBookingId(bookingId)) {
            throw new AppException(ErrorCode.ERR_FEEDBACK_EXISTS);
        }
        Booking bookingRef = bookingWorkflowService.getReference(bookingId);
        String comment = request.getComment() != null && !request.getComment().isBlank() ? request.getComment().trim() : null;
        BookingFeedback saved;
        try {
            saved = feedbackRepository.saveAndFlush(BookingFeedback.builder()
                    .booking(bookingRef)
                    .customer(bookingRef.getCustomer())
                    .rating(request.getRating())
                    .comment(comment)
                    .status(FeedbackStatus.VISIBLE)
                    .build());
        } catch (DataIntegrityViolationException e) {
            // Hai lần gửi cùng lúc: booking_id unique chặn lần thứ hai
            throw new AppException(ErrorCode.ERR_FEEDBACK_EXISTS);
        }
        bookingAuditLogger.log(bookingId, customerUserId, AUDIT_FEEDBACK_CREATED,
                "Đánh giá #" + saved.getId() + ": " + request.getRating() + " sao");
        log.info("Feedback id: {} ({} star) created for booking id: {} by user id: {}",
                saved.getId(), request.getRating(), bookingId, customerUserId);
        return feedbackMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public FeedbackResponse getMine(Integer bookingId, Long customerUserId) {
        requireOwner(bookingId, customerUserId);
        return feedbackRepository.findByBookingId(bookingId)
                .map(feedbackMapper::toResponse)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_FEEDBACK_NOT_FOUND, "đơn " + bookingId));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<FeedbackResponse> listPublic(Pageable pageable) {
        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), DEFAULT_SORT);
        return PageResponse.from(feedbackRepository.findAllByStatus(FeedbackStatus.VISIBLE, sorted)
                .map(feedbackMapper::toPublic));
    }

    @Override
    @Transactional(readOnly = true)
    public FeedbackSummary publicSummary() {
        return FeedbackMapper.summarize(feedbackRepository.countByRating(EnumSet.of(FeedbackStatus.VISIBLE),
                EPOCH, FAR_FUTURE), 0);
    }

    private BookingSnapshot requireOwner(Integer bookingId, Long customerUserId) {
        BookingSnapshot booking = bookingWorkflowService.getSnapshot(bookingId);
        if (booking.customerUserId() == null || !booking.customerUserId().equals(customerUserId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN);
        }
        return booking;
    }
}
