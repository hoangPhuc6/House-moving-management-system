package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import com.example.house_moving_service.modules.survey.service.SurveySubmissionService;
import com.example.house_moving_service.modules.survey.util.SurveyAuditAction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
public class SurveySubmissionServiceImpl implements SurveySubmissionService {

    private final BookingSurveyRepository bookingSurveyRepository;
    private final SurveyItemRepository surveyItemRepository;
    private final BookingAuditLogger bookingAuditLogger;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markSubmitted(Integer surveyId, Long actorUserId) {
        // Khóa dòng: người khảo sát có thể đang sửa đồ, Điều phối có thể đang hủy / báo thất bại cùng lúc
        BookingSurvey survey = bookingSurveyRepository.findByIdForUpdate(surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_NOT_FOUND, surveyId));
        if (survey.getStatus() == SurveyStatus.SUBMITTED) {
            return;
        }
        if (!SurveyReadiness.isReadyStatus(survey) || !isLatest(survey)) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        long itemCount = surveyItemRepository.countBySurveyId(surveyId);
        if (itemCount == 0) {
            throw new AppException(ErrorCode.ERR_SURVEY_RESULT_INCOMPLETE, "chưa có đồ đạc");
        }

        survey.setStatus(SurveyStatus.SUBMITTED);
        bookingSurveyRepository.saveAndFlush(survey);
        Integer bookingId = survey.getBooking().getId();
        bookingAuditLogger.log(bookingId, actorUserId, SurveyAuditAction.SURVEY_SUBMITTED,
                "Lịch #" + surveyId + ": " + itemCount + " món đồ");
        log.info("Survey id: {} of booking id: {} submitted ({} items) by user id: {}", surveyId, bookingId, itemCount, actorUserId);
    }

    private boolean isLatest(BookingSurvey survey) {
        return bookingSurveyRepository.findTopByBookingIdOrderByCreatedAtDesc(survey.getBooking().getId())
                .map(latest -> latest.getId().equals(survey.getId()))
                .orElse(false);
    }

    /** Trạng thái lập báo giá được: ASSIGNED; khảo sát qua ảnh thì cả PENDING (chưa phân người). */
    static final class SurveyReadiness {

        private SurveyReadiness() {
        }

        static boolean isReadyStatus(BookingSurvey survey) {
            return survey.getStatus() == SurveyStatus.ASSIGNED
                    || (survey.getStatus() == SurveyStatus.PENDING && survey.getSurveyMethod() == SurveyMethod.PHOTO);
        }
    }
}
