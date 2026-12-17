package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.modules.survey.dto.request.AttachmentUploadInfo;
import com.example.house_moving_service.modules.survey.dto.request.SurveyItemRequest;
import com.example.house_moving_service.modules.survey.dto.response.SurveyAttachmentResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.modules.survey.enums.AttachmentStage;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Hàm cho phần vận chuyển: đội vận chuyển (Leader) đối chiếu danh sách đồ, ghi tình trạng đồ lúc bốc / sau khi giao và
 * lưu ảnh của mình. Luôn làm trên lần khảo sát đã nộp (SUBMITTED) gần nhất của đơn: căn cứ của báo giá khách cọc.
 * Giao diện, quyền gọi (Leader của chuyến), thời điểm gọi là của phần vận chuyển; phần khảo sát chỉ kiểm dữ liệu.
 * Đơn chưa có lần đã nộp → ERR_SURVEY_INVALID_STATUS.
 */
public interface SurveyCrewService {

    /** Danh sách đồ của lần đã nộp gần nhất, kèm tình trạng đã ghi. */
    List<SurveyItemResponse> getItemsForMoving(Integer bookingId);

    /**
     * Ghi tình trạng một món đồ: stage PICKUP → pickup_condition, DROPOFF → dropoff_condition (ghi đè lần ghi trước;
     * rỗng → xóa, coi như chưa kiểm). stage SURVEY → ERR_INVALID_INPUT; món đồ không thuộc lần đã nộp gần nhất →
     * ERR_SURVEY_ITEM_NOT_FOUND.
     */
    SurveyItemResponse recordCondition(Integer bookingId, Integer surveyItemId, AttachmentStage stage, String condition,
                                       Long actorUserId);

    /**
     * Thêm món đồ phát sinh (khách khai thiếu, đội phát hiện tại điểm đi) vào lần đã nộp gần nhất, ghi luôn tình trạng
     * lúc bốc (pickup_condition, bắt buộc: món mới đã được đội kiểm). Thuộc bản phát sinh của phần vận chuyển, nên được
     * thêm dù danh sách đồ của lần khảo sát đã khóa. Thiếu pickupCondition → ERR_INVALID_INPUT.
     */
    SurveyItemResponse addExtraItem(Integer bookingId, SurveyItemRequest item, String pickupCondition, Long actorUserId);

    /** Lưu ảnh của đội vận chuyển (xem SurveyAttachmentService#uploadForCrew). */
    SurveyAttachmentResponse uploadPhoto(Integer bookingId, MultipartFile file, AttachmentStage stage,
                                         AttachmentUploadInfo info, Long actorUserId);
}
