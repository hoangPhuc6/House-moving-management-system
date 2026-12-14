package com.example.house_moving_service.modules.survey.entity;

import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BookingSurveyTest {

    @Test
    @DisplayName("prePersist: chưa có trạng thái thì mặc định PENDING")
    void testPrePersist_DefaultPending() {
        BookingSurvey survey = BookingSurvey.builder().build();

        survey.prePersist();

        assertThat(survey.getStatus()).isEqualTo(SurveyStatus.PENDING);
    }

    @Test
    @DisplayName("prePersist: đã có trạng thái thì giữ nguyên")
    void testPrePersist_KeepStatus() {
        BookingSurvey survey = BookingSurvey.builder().status(SurveyStatus.ASSIGNED).build();

        survey.prePersist();

        assertThat(survey.getStatus()).isEqualTo(SurveyStatus.ASSIGNED);
    }
}
