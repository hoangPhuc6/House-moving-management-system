package com.example.house_moving_service.modules.survey.repository;

import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Dựa trên 3 khung giờ seed V2: Sáng 08:30-11:30, Chiều 13:30-16:30, Tối 17:30-19:30
@SpringBootTest
@Transactional
class SurveyTimeSlotRepositoryTest {

    @Autowired
    private SurveyTimeSlotRepository surveyTimeSlotRepository;
    @Autowired
    private EntityManager entityManager;

    private SurveyTimeSlot slot(String start) {
        return surveyTimeSlotRepository.findAllByOrderByStartTimeAsc().stream()
                .filter(s -> s.getStartTime().equals(LocalTime.parse(start)))
                .findFirst().orElseThrow();
    }

    @Test
    @DisplayName("Seed: 3 khung giờ Sáng / Chiều / Tối sắp theo giờ bắt đầu, đều đang dùng")
    void testSeedSlots() {
        List<SurveyTimeSlot> active = surveyTimeSlotRepository.findAllByIsActiveTrueOrderByStartTimeAsc();

        assertThat(active).extracting(SurveyTimeSlot::getLabel).containsSubsequence("Sáng", "Chiều", "Tối");
        assertThat(active).extracting(SurveyTimeSlot::getStartTime)
                .containsSubsequence(LocalTime.of(8, 30), LocalTime.of(13, 30), LocalTime.of(17, 30));
        assertThat(surveyTimeSlotRepository.existsByStartTimeAndEndTime(LocalTime.of(8, 30), LocalTime.of(11, 30))).isTrue();
    }

    @Test
    @DisplayName("Lưu khung giờ mới kèm tên rồi đọc lại đủ")
    void testSaveAndReload_WithLabel() {
        SurveyTimeSlot saved = surveyTimeSlotRepository.saveAndFlush(SurveyTimeSlot.builder()
                .label("Trưa").startTime(LocalTime.of(11, 30)).endTime(LocalTime.of(12, 30)).build());
        entityManager.clear();

        SurveyTimeSlot found = surveyTimeSlotRepository.findById(saved.getId()).orElseThrow();
        assertThat(found.getLabel()).isEqualTo("Trưa");
        assertThat(found.getStartTime()).isEqualTo(LocalTime.of(11, 30));
        assertThat(found.getEndTime()).isEqualTo(LocalTime.of(12, 30));
        assertThat(found.getIsActive()).isTrue();
    }

    @Test
    @DisplayName("Thiếu tên khung giờ vi phạm NOT NULL của cột label")
    void testMissingLabel_Violates() {
        assertThatThrownBy(() -> surveyTimeSlotRepository.saveAndFlush(SurveyTimeSlot.builder()
                .startTime(LocalTime.of(20, 0)).endTime(LocalTime.of(21, 0)).build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("existsOverlapping: chồng giữa 2 khung giờ → true; chạm biên hoặc nằm giữa 2 khung → false")
    void testExistsOverlapping() {
        assertThat(surveyTimeSlotRepository.existsOverlapping(LocalTime.of(10, 0), LocalTime.of(12, 0), null)).isTrue();
        assertThat(surveyTimeSlotRepository.existsOverlapping(LocalTime.of(11, 30), LocalTime.of(13, 30), null)).isFalse();
        assertThat(surveyTimeSlotRepository.existsOverlapping(LocalTime.of(16, 30), LocalTime.of(17, 30), null)).isFalse();
    }

    @Test
    @DisplayName("existsOverlapping: khi sửa khung giờ thì bỏ qua chính nó (excludeId)")
    void testExistsOverlapping_ExcludeSelf() {
        SurveyTimeSlot morning = slot("08:30");

        // Thu hẹp 08:30-11:30 thành 08:30-10:30: chỉ chồng với chính nó
        assertThat(surveyTimeSlotRepository.existsOverlapping(LocalTime.of(8, 30), LocalTime.of(10, 30), morning.getId())).isFalse();
        assertThat(surveyTimeSlotRepository.existsOverlapping(LocalTime.of(8, 30), LocalTime.of(10, 30), null)).isTrue();
    }

    @Test
    @DisplayName("existsOverlapping: khung giờ đã tắt không tính")
    void testExistsOverlapping_IgnoresInactive() {
        SurveyTimeSlot morning = slot("08:30");
        morning.setIsActive(false);
        surveyTimeSlotRepository.saveAndFlush(morning);

        assertThat(surveyTimeSlotRepository.existsOverlapping(LocalTime.of(9, 0), LocalTime.of(10, 0), null)).isFalse();
    }
}
