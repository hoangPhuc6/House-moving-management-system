package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.modules.survey.config.SurveyProperties;
import com.example.house_moving_service.modules.survey.dto.response.SurveySummaryResponse;
import com.example.house_moving_service.modules.survey.repository.SurveyAttachmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Điền thêm cho dòng danh sách khảo sát: số ảnh của từng lần (một truy vấn cho cả trang) và cờ "sắp tới giờ đi"
 * (khảo sát chưa nộp mà giờ đi của đơn còn trong app.survey.departure-soon-hours giờ tới, hoặc đã qua).
 */
@Component
@RequiredArgsConstructor
public class SurveySummaryEnricher {

    private final SurveyAttachmentRepository surveyAttachmentRepository;
    private final SurveyProperties surveyProperties;
    private final Clock clock;

    public List<SurveySummaryResponse> enrich(List<SurveySummaryResponse> rows) {
        if (rows.isEmpty()) {
            return rows;
        }
        List<Integer> ids = rows.stream().map(SurveySummaryResponse::getId).toList();
        Map<Integer, Long> counts = surveyAttachmentRepository.countBySurveyIds(ids).stream()
                .collect(Collectors.toMap(SurveyAttachmentRepository.SurveyCount::getSurveyId,
                        SurveyAttachmentRepository.SurveyCount::getTotal));
        LocalDateTime soonLimit = LocalDateTime.now(clock).plusHours(surveyProperties.getDepartureSoonHours());
        for (SurveySummaryResponse row : rows) {
            row.setAttachmentCount(counts.getOrDefault(row.getId(), 0L));
            row.setDepartureSoon(row.getStatus() != null && row.getStatus().isActive()
                    && row.getDesiredStartAt() != null && !row.getDesiredStartAt().isAfter(soonLimit));
        }
        return rows;
    }
}
