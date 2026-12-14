package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateRevisionRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.RecordItemConditionRequest;
import com.example.house_moving_service.modules.survey.dto.request.AttachmentUploadInfo;
import com.example.house_moving_service.modules.survey.dto.response.SurveyAttachmentResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.modules.survey.enums.AttachmentStage;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Leader của chuyến ở hiện trường: đối chiếu danh sách đồ, ghi tình trạng, lập bản phát sinh tại điểm đi.
 * Mọi hàm: chuyến không tồn tại → ERR_MOVING_SCHEDULE_NOT_FOUND; không phải Leader → ERR_MOVING_NOT_SUPERVISOR.
 */
public interface FieldRevisionService {

    /** Danh sách đồ của lần khảo sát đã nộp gần nhất, kèm tình trạng đã ghi. */
    List<SurveyItemResponse> getItems(Integer scheduleId, Long userId);

    /** Ghi tình trạng một món đồ lúc bốc / sau khi giao. */
    SurveyItemResponse recordCondition(Integer scheduleId, Integer itemId, RecordItemConditionRequest request, Long userId);

    /**
     * Lập bản phát sinh (version mới SENT, chờ khách chấp nhận); chỉ khi đội còn ở điểm đi, chưa bắt đầu làm
     * (field_stage NOT_STARTED / MATERIALS_PICKED), sai bước → ERR_MOVING_INVALID_STATUS. Không có thay đổi về giá →
     * ERR_INVALID_INPUT. Đồ phát sinh được thêm vào danh sách đồ trong cùng transaction.
     */
    QuotationResponse createRevision(Integer scheduleId, CreateRevisionRequest request, Long userId);

    /**
     * Ảnh lúc bốc (PICKUP) / lúc giao (DROPOFF) của đội, lưu vào lần khảo sát đã nộp gần nhất (source = CREW).
     * stage SURVEY → ERR_INVALID_INPUT; món đồ gắn kèm không thuộc lần đó → ERR_SURVEY_ITEM_NOT_FOUND.
     */
    SurveyAttachmentResponse uploadPhoto(Integer scheduleId, MultipartFile file, AttachmentStage stage,
                                         AttachmentUploadInfo info, Long userId);
}
