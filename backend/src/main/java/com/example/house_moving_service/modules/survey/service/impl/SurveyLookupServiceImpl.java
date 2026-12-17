package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.survey.dto.response.SurveyAttachmentResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveySnapshot;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.mapper.SurveyMapper;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import com.example.house_moving_service.modules.survey.service.SurveyAttachmentService;
import com.example.house_moving_service.modules.survey.service.SurveyLookupService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class SurveyLookupServiceImpl implements SurveyLookupService {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final BookingSurveyRepository bookingSurveyRepository;
    private final SurveyItemRepository surveyItemRepository;
    private final SurveyAttachmentService surveyAttachmentService;
    private final SurveyMapper surveyMapper;

    @Override
    @Transactional(readOnly = true)
    public Optional<SurveySnapshot> findLatestSurvey(Integer bookingId) {
        return bookingSurveyRepository.findTopByBookingIdOrderByCreatedAtDesc(bookingId).map(this::toSnapshot);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SurveySnapshot> findLatestSubmittedSurvey(Integer bookingId) {
        return bookingSurveyRepository.findAllByBookingIdOrderByCreatedAtDesc(bookingId).stream()
                .filter(survey -> survey.getStatus() == SurveyStatus.SUBMITTED)
                .findFirst()
                .map(this::toSnapshot);
    }

    @Override
    @Transactional(readOnly = true)
    public SurveySnapshot getSurvey(Integer surveyId) {
        return toSnapshot(load(surveyId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<SurveyItemResponse> getItems(Integer surveyId) {
        load(surveyId);
        return surveyItemRepository.findAllBySurveyIdOrderByIdAsc(surveyId).stream()
                .map(surveyMapper::toItemResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SurveyAttachmentResponse> getAttachments(Integer surveyId) {
        // Đọc như phía quản lý: mọi tệp của lần khảo sát, không xét người gọi
        return surveyAttachmentService.list(surveyId, null, true);
    }

    private BookingSurvey load(Integer surveyId) {
        return bookingSurveyRepository.findById(surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_NOT_FOUND, surveyId));
    }

    private SurveySnapshot toSnapshot(BookingSurvey survey) {
        SurveyTimeSlot slot = survey.getTimeSlot();
        return SurveySnapshot.builder()
                .id(survey.getId())
                .bookingId(survey.getBooking().getId())
                .surveyMethod(survey.getSurveyMethod())
                .status(survey.getStatus())
                .surveyDate(survey.getSurveyDate())
                .timeSlotLabel(slot == null ? null
                        : slot.getLabel() + " (" + slot.getStartTime().format(TIME_FORMAT) + " - " + slot.getEndTime().format(TIME_FORMAT) + ")")
                .surveyorUserId(survey.getSurveyorUserId())
                .surveyorName(survey.getSurveyorName())
                .itemCount(surveyItemRepository.countBySurveyId(survey.getId()))
                .createdAt(survey.getCreatedAt())
                .build();
    }
}
