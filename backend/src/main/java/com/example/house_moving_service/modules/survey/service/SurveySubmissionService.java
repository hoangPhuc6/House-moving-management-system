package com.example.house_moving_service.modules.survey.service;

/**
 * Chốt kết quả khảo sát (SUBMITTED), dành cho phần báo giá gọi trong cùng transaction "Gửi báo giá".
 * Phần khảo sát không có API "nộp kết quả" riêng: kết quả được chốt khi báo giá đầu tiên lập từ nó được gửi khách.
 * Sau SUBMITTED, danh sách đồ và ảnh khảo sát bị khóa; muốn sửa thì khảo sát lại.
 */
public interface SurveySubmissionService {

    /**
     * Đổi lần khảo sát sang SUBMITTED và ghi nhật ký đơn SURVEY_SUBMITTED.
     * Điều kiện: lần khảo sát mới nhất của đơn; đang ASSIGNED (qua ảnh: cả PENDING); có ít nhất 1 món đồ.
     * Đã SUBMITTED thì không làm gì (gửi báo giá phiên bản sau vẫn gọi được).
     * Không tồn tại → ERR_SURVEY_NOT_FOUND; không phải lần mới nhất / trạng thái khác → ERR_SURVEY_INVALID_STATUS;
     * chưa có đồ → ERR_SURVEY_RESULT_INCOMPLETE. Không đổi trạng thái đơn (phần báo giá đổi).
     *
     * @param actorUserId người gửi báo giá (null = hệ thống)
     */
    void markSubmitted(Integer surveyId, Long actorUserId);
}
