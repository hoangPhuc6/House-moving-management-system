package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.modules.quotation.service.SurveyCompletionChecker;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cài đặt contract của phần báo giá: lập / gửi báo giá được khi lần khảo sát mới nhất của đơn đã đủ căn cứ.
 * Đủ khi: đã SUBMITTED (báo giá phiên bản sau), hoặc đang ASSIGNED (qua ảnh: cả PENDING) và có ít nhất 1 món đồ.
 * Chỉ phụ thuộc repository của phần khảo sát (phần báo giá inject bean này, giữ nhỏ để không tạo vòng bean).
 */
@Service
@RequiredArgsConstructor
public class SurveyCompletionCheckerImpl implements SurveyCompletionChecker {

    private final BookingSurveyRepository bookingSurveyRepository;
    private final SurveyItemRepository surveyItemRepository;

    @Override
    @Transactional(readOnly = true)
    public boolean isLatestSurveyCompleted(Integer bookingId) {
        // Đang khảo sát lại thì xét lần mới, không xét lần cũ đã nộp
        return bookingSurveyRepository.findTopByBookingIdOrderByCreatedAtDesc(bookingId)
                .map(survey -> survey.getStatus() == SurveyStatus.SUBMITTED
                        || (SurveySubmissionServiceImpl.SurveyReadiness.isReadyStatus(survey)
                        && surveyItemRepository.countBySurveyId(survey.getId()) > 0))
                .orElse(false);
    }
}
