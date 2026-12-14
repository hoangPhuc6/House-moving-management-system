package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.quotation.service.SurveyQuoteGateway;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.service.SurveySubmissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cài đặt contract của phần báo giá: người khảo sát của lần mới nhất và chốt lần đó khi gửi báo giá.
 * Chỉ phụ thuộc repository và bước chốt của phần khảo sát, để không tạo vòng bean với phần báo giá.
 */
@Service
@RequiredArgsConstructor
public class SurveyQuoteGatewayImpl implements SurveyQuoteGateway {

    private final BookingSurveyRepository bookingSurveyRepository;
    private final SurveySubmissionService surveySubmissionService;

    @Override
    @Transactional(readOnly = true)
    public boolean isLatestSurveyor(Integer bookingId, Long userId) {
        return userId != null && bookingSurveyRepository.findTopByBookingIdOrderByCreatedAtDesc(bookingId)
                .map(BookingSurvey::getSurveyorUserId)
                .map(userId::equals)
                .orElse(false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer submitLatestSurvey(Integer bookingId, Long actorUserId) {
        Integer surveyId = bookingSurveyRepository.findTopByBookingIdOrderByCreatedAtDesc(bookingId)
                .map(BookingSurvey::getId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_RESULT_INCOMPLETE, "đơn chưa có lần khảo sát"));
        surveySubmissionService.markSubmitted(surveyId, actorUserId);
        return surveyId;
    }
}
