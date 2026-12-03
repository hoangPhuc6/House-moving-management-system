package com.example.house_moving_service.modules.survey.repository;

import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SurveyItemRepository extends JpaRepository<SurveyItem, Integer> {

    // Theo thứ tự ghi vào danh sách
    List<SurveyItem> findAllBySurveyIdOrderByIdAsc(Integer surveyId);

    long countBySurveyId(Integer surveyId);

    // Chỉ lấy món đồ thuộc đúng lần khảo sát đó (chống truyền id món đồ của khảo sát khác)
    Optional<SurveyItem> findByIdAndSurveyId(Integer id, Integer surveyId);
}
