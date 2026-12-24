package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.modules.identity.service.AccountWorkloadGateway;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/** Khảo sát đã phân cho nhân viên mà chưa nộp. */
@Component
@RequiredArgsConstructor
public class SurveyAccountWorkload implements AccountWorkloadGateway {

    private final BookingSurveyRepository bookingSurveyRepository;

    @Override
    public List<String> findOpenWork(Long userId) {
        return bookingSurveyRepository.findBookingCodesOfSurveyor(userId, SurveyStatus.ASSIGNED).stream()
                .map(code -> "khảo sát đơn " + code)
                .toList();
    }
}
