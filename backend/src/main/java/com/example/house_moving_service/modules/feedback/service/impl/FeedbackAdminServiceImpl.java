package com.example.house_moving_service.modules.feedback.service.impl;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.feedback.dto.request.FeedbackFilterRequest;
import com.example.house_moving_service.modules.feedback.dto.response.FeedbackResponse;
import com.example.house_moving_service.modules.feedback.entity.BookingFeedback;
import com.example.house_moving_service.modules.feedback.enums.FeedbackStatus;
import com.example.house_moving_service.modules.feedback.repository.BookingFeedbackRepository;
import com.example.house_moving_service.modules.feedback.repository.specification.FeedbackSpecification;
import com.example.house_moving_service.modules.feedback.service.FeedbackAdminService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class FeedbackAdminServiceImpl implements FeedbackAdminService {

    static final String AUDIT_FEEDBACK_HIDDEN = "FEEDBACK_HIDDEN";
    static final String AUDIT_FEEDBACK_SHOWN = "FEEDBACK_SHOWN";

    private final BookingFeedbackRepository feedbackRepository;
    private final BookingAuditLogger bookingAuditLogger;
    private final FeedbackMapper feedbackMapper;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<FeedbackResponse> search(FeedbackFilterRequest filter, Pageable pageable) {
        Pageable sorted = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), FeedbackServiceImpl.DEFAULT_SORT);
        return PageResponse.from(feedbackRepository.findAll(FeedbackSpecification.filter(filter), sorted)
                .map(feedbackMapper::toResponse));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FeedbackResponse updateStatus(Integer id, FeedbackStatus status, Long adminUserId) {
        BookingFeedback feedback = feedbackRepository.findWithDetailsById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_FEEDBACK_NOT_FOUND, id));
        if (feedback.getStatus() != status) {
            feedback.setStatus(status);
            feedbackRepository.save(feedback);
            bookingAuditLogger.log(feedback.getBooking().getId(), adminUserId,
                    status == FeedbackStatus.HIDDEN ? AUDIT_FEEDBACK_HIDDEN : AUDIT_FEEDBACK_SHOWN,
                    "Đánh giá #" + id + " → " + status);
            log.info("Feedback id: {} -> {} by user id: {}", id, status, adminUserId);
        }
        return feedbackMapper.toResponse(feedback);
    }
}
