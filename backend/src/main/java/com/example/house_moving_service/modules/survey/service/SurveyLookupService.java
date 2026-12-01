package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.modules.survey.dto.response.SurveyAttachmentResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveySnapshot;

import java.util.List;
import java.util.Optional;

/**
 * Đọc kết quả khảo sát cho module khác (báo giá lập báo giá từ đây), không phải đụng bảng của phần khảo sát.
 * Chốt kết quả khi gửi báo giá: {@link SurveySubmissionService#markSubmitted}. Hỏi "đủ căn cứ lập báo giá chưa":
 * SurveyCompletionChecker của phần báo giá (phần khảo sát cài đặt).
 */
public interface SurveyLookupService {

    /** Lần khảo sát mới nhất của đơn (mọi trạng thái); đơn chưa có lần nào → rỗng. */
    Optional<SurveySnapshot> findLatestSurvey(Integer bookingId);

    /** Lần đã nộp (SUBMITTED) gần nhất của đơn: căn cứ của báo giá đã gửi; chưa có → rỗng. */
    Optional<SurveySnapshot> findLatestSubmittedSurvey(Integer bookingId);

    /** Một lần khảo sát theo id. Không tồn tại → ERR_SURVEY_NOT_FOUND. */
    SurveySnapshot getSurvey(Integer surveyId);

    /** Danh sách đồ của lần khảo sát, theo thứ tự ghi. Không tồn tại → ERR_SURVEY_NOT_FOUND. */
    List<SurveyItemResponse> getItems(Integer surveyId);

    /**
     * Ảnh, video của lần khảo sát (khách gửi và người khảo sát chụp), kèm URL xem có hạn.
     * Không tồn tại → ERR_SURVEY_NOT_FOUND.
     */
    List<SurveyAttachmentResponse> getAttachments(Integer surveyId);
}
