package com.example.house_moving_service.modules.feedback.service.impl;

import com.example.house_moving_service.modules.feedback.dto.response.FeedbackSummary;
import com.example.house_moving_service.modules.feedback.enums.FeedbackStatus;
import com.example.house_moving_service.modules.feedback.repository.BookingFeedbackRepository;
import com.example.house_moving_service.modules.feedback.service.FeedbackLookupService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumSet;

@Service
@RequiredArgsConstructor
public class FeedbackLookupServiceImpl implements FeedbackLookupService {

    private final BookingFeedbackRepository feedbackRepository;

    @Override
    @Transactional(readOnly = true)
    public FeedbackSummary summarize(LocalDateTime from, LocalDateTime to) {
        return FeedbackMapper.summarize(
                feedbackRepository.countByRating(EnumSet.allOf(FeedbackStatus.class), from, to),
                feedbackRepository.countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(FeedbackStatus.HIDDEN, from, to));
    }
}
