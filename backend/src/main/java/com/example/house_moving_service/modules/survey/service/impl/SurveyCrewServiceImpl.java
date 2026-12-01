package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.survey.dto.request.AttachmentUploadInfo;
import com.example.house_moving_service.modules.survey.dto.response.SurveyAttachmentResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.modules.survey.enums.AttachmentStage;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.mapper.SurveyMapper;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import com.example.house_moving_service.modules.survey.service.SurveyAttachmentService;
import com.example.house_moving_service.modules.survey.service.SurveyCrewService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class SurveyCrewServiceImpl implements SurveyCrewService {

    private final BookingSurveyRepository bookingSurveyRepository;
    private final SurveyItemRepository surveyItemRepository;
    private final SurveyAttachmentService surveyAttachmentService;
    private final SurveyMapper surveyMapper;

    @Override
    @Transactional(readOnly = true)
    public List<SurveyItemResponse> getItemsForMoving(Integer bookingId) {
        return surveyItemRepository.findAllBySurveyIdOrderByIdAsc(latestSubmitted(bookingId).getId()).stream()
                .map(surveyMapper::toItemResponse)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyItemResponse recordCondition(Integer bookingId, Integer surveyItemId, AttachmentStage stage, String condition,
                                              Long actorUserId) {
        if (stage != AttachmentStage.PICKUP && stage != AttachmentStage.DROPOFF) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "tình trạng đồ chỉ ghi ở giai đoạn PICKUP hoặc DROPOFF");
        }
        SurveyItem item = surveyItemRepository.findByIdAndSurveyId(surveyItemId, latestSubmitted(bookingId).getId())
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_ITEM_NOT_FOUND, surveyItemId));

        String value = condition != null && !condition.isBlank() ? condition.trim() : null;
        if (stage == AttachmentStage.PICKUP) {
            item.setPickupCondition(value);
        } else {
            item.setDropoffCondition(value);
        }
        SurveyItem saved = surveyItemRepository.saveAndFlush(item);
        log.info("User id: {} recorded {} condition of item id: {} (booking id: {})", actorUserId, stage, surveyItemId, bookingId);
        return surveyMapper.toItemResponse(saved);
    }

    @Override
    public SurveyAttachmentResponse uploadPhoto(Integer bookingId, MultipartFile file, AttachmentStage stage,
                                                AttachmentUploadInfo info, Long actorUserId) {
        return surveyAttachmentService.uploadForCrew(bookingId, file, stage, info, actorUserId);
    }

    private BookingSurvey latestSubmitted(Integer bookingId) {
        return bookingSurveyRepository.findFirstByBookingIdAndStatusOrderByCreatedAtDesc(bookingId, SurveyStatus.SUBMITTED)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS));
    }
}
