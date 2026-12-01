package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.modules.survey.enums.AttachmentStage;
import com.example.house_moving_service.modules.survey.dto.request.AttachmentUploadInfo;
import com.example.house_moving_service.modules.survey.dto.response.SurveyAttachmentResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Ảnh, video khảo sát (giai đoạn SURVEY). isManagement = true khi gọi từ vùng quản lý (ADMIN / Điều phối),
 * false khi gọi từ vùng người khảo sát (chỉ lịch mình được phân). Khách dùng các hàm ...ForCustomer.
 */
public interface SurveyAttachmentService {

    /**
     * Người khảo sát: lịch của mình, đang ASSIGNED. Quản lý: lịch chưa CANCELLED (kể cả đã nộp, để bổ sung ảnh khách gửi
     * qua kênh khác). Ghi source = SURVEYOR. Kiểm loại / đuôi / dung lượng / nội dung file và giới hạn số tệp; món đồ
     * gắn kèm phải thuộc lần khảo sát này.
     */
    SurveyAttachmentResponse upload(Integer surveyId, MultipartFile file, AttachmentUploadInfo info, Long userId,
                                    boolean isManagement);

    List<SurveyAttachmentResponse> list(Integer surveyId, Long userId, boolean isManagement);

    /**
     * Lần khảo sát đã nộp thì không ai xóa được (tệp là căn cứ của báo giá). Người khảo sát chỉ xóa tệp do mình tải.
     * Xóa dòng DB trong transaction, xóa file trên nơi lưu trữ sau khi commit.
     */
    void delete(Integer surveyId, Integer attachmentId, Long userId, boolean isManagement);

    /**
     * Khách tải ảnh / video cho khảo sát của đơn mình: hình thức PHOTO hoặc VIDEO_CALL, khảo sát PENDING / ASSIGNED.
     * Ghi source = CUSTOMER. Đơn của người khác → ERR_BOOKING_FORBIDDEN; khảo sát không thuộc đơn → ERR_SURVEY_NOT_FOUND.
     */
    SurveyAttachmentResponse uploadForCustomer(Integer bookingId, Integer surveyId, MultipartFile file,
                                               AttachmentUploadInfo info, Long userId);

    /** Khách xem mọi ảnh, video của khảo sát thuộc đơn mình. */
    List<SurveyAttachmentResponse> listForCustomer(Integer bookingId, Integer surveyId, Long userId);

    /** Khách xóa tệp do mình tải, khi khảo sát còn PENDING / ASSIGNED. */
    void deleteForCustomer(Integer bookingId, Integer surveyId, Integer attachmentId, Long userId);

    /**
     * Đội vận chuyển lưu ảnh lúc bốc (PICKUP) / sau khi giao (DROPOFF) vào lần khảo sát đã nộp gần nhất của đơn.
     * Ghi source = CREW; món đồ gắn kèm phải thuộc lần đó. stage SURVEY → ERR_INVALID_INPUT; đơn chưa có lần đã nộp →
     * ERR_SURVEY_INVALID_STATUS. Quyền gọi (Leader của chuyến) do phần vận chuyển kiểm.
     */
    SurveyAttachmentResponse uploadForCrew(Integer bookingId, MultipartFile file, AttachmentStage stage,
                                           AttachmentUploadInfo info, Long userId);
}
