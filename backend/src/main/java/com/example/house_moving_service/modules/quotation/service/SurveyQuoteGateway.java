package com.example.house_moving_service.modules.quotation.service;

/**
 * Phần báo giá hỏi và chốt lần khảo sát khi gửi báo giá trọn gói. Module quotation định nghĩa, module survey cài
 * đặt (quotation không import survey), giống {@link SurveyCompletionChecker}.
 */
public interface SurveyQuoteGateway {

    /**
     * true nếu {@code userId} là người khảo sát được phân cho lần khảo sát mới nhất của đơn. Lần mới nhất chưa phân
     * người (khảo sát qua ảnh còn PENDING) hoặc đơn chưa có lần nào → false.
     */
    boolean isLatestSurveyor(Integer bookingId, Long userId);

    /**
     * Chốt lần khảo sát mới nhất của đơn (SUBMITTED, khóa danh sách đồ và ảnh) và trả id để ghi quotations.survey_id.
     * Đã SUBMITTED thì giữ nguyên (báo giá lại vẫn gọi được). Gọi trong transaction gửi báo giá: lỗi ở đây làm cả
     * thao tác gửi rollback.
     *
     * @param actorUserId người gửi báo giá
     * @throws com.example.house_moving_service.common.exception.AppException
     *         ERR_SURVEY_RESULT_INCOMPLETE nếu đơn chưa có lần khảo sát; lỗi của bước chốt nếu chưa đủ căn cứ
     */
    Integer submitLatestSurvey(Integer bookingId, Long actorUserId);
}
